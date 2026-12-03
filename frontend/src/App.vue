<template>
  <el-config-provider :locale="elementLocale">
    <div class="app-shell">
      <router-view v-slot="{ Component }">
        <transition name="page-fade" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
      <MagicTrail />
      <TutorialCoach />
    </div>
  </el-config-provider>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import en from 'element-plus/es/locale/lang/en'
import { lang } from '@/i18n'
import { acceptRoomInvite, extractRoomId, getPendingRoomInvites, getRoomDetail, getCurrentRoom, getCurrentMatch, leaveRoom as leaveRoomApi, rejectRoomInvite } from '@/api'
import { useRoomStore } from '@/store/room'
import { useUserStore } from '@/store/user'
import { connectRoomSocket, disconnectRoomSocket, subscribeRoomEvent } from '@/utils/roomSocket'
import { ACTIVE_MATCH_KEY, clearMatchCache, isClosedRoom } from '@/utils/matchCache'
import { formatPlayerName } from '@/utils/playerName'
import MagicTrail from '@/components/MagicTrail.vue'
import TutorialCoach from '@/components/TutorialCoach.vue'

const elementLocale = computed(() => (lang.value === 'en' ? en : zhCn))
const route = useRoute()
const router = useRouter()
const room = useRoomStore()
const user = useUserStore()
const unsubscribeFns: Array<() => void> = []
let friendsRefreshTimer: ReturnType<typeof setInterval> | null = null
let pendingInviteTimer: ReturnType<typeof setInterval> | null = null
const sessionReady = ref(false)
const shownInviteIds = new Set<string>()
let inviteDialogOpen = false

const isInBattlePage = computed(() => String(route.name || '') === 'BattlePage')
const isPreGameRoute = computed(() => Boolean(route.meta.noAuth))

function canShowInvite() {
  // 开场 CG / 登录页尚未进入游戏，不弹邀请
  if (!user.isLoggedIn || isPreGameRoute.value || isInBattlePage.value) return false
  if (room.roomId && room.players.length >= 2) return false
  return true
}

function getInviteId(data: any) {
  return String(
    data?.inviteId
    ?? data?.id
    ?? data?.data?.inviteId
    ?? data?.data?.id
    ?? ''
  )
}

function getInviterName(data: any) {
  return formatPlayerName(
    data?.fromUsername
    ?? data?.inviterUsername
    ?? data?.data?.fromUsername
    ?? data?.data?.inviterUsername
    ?? '好友',
  )
}

async function sleep(ms: number) {
  await new Promise((resolve) => setTimeout(resolve, ms))
}

async function syncRoom(roomId: string, options: { retries?: number; clearOnMissing?: boolean } = {}) {
  const retries = Math.max(1, options.retries ?? 1)
  const clearOnMissing = options.clearOnMissing ?? false
  if (!roomId) return

  let lastError: any = null
  for (let attempt = 0; attempt < retries; attempt++) {
    try {
      const detail = await getRoomDetail(roomId)
      console.log('[syncRoom] detail =', detail)
      const status = Number(detail.status)
      if (isClosedRoom(detail)) {
        clearMatchCache()
        room.resetMatchMaking()
        return
      }
      // 仅确认房间仍开放后再落本地 roomId
      room.roomId = roomId
      sessionStorage.setItem('activeRoomId', roomId)
      const friendNames = new Map(user.friends.map(f => [f.id, f.displayName || f.username]))
      room.syncRoomDetail(detail, String(user.userId), user.username, friendNames)
      const matchId = String(detail.matchId ?? '')
      if (matchId && status === 2) {
        room.setMatchId(matchId)
        sessionStorage.setItem(ACTIVE_MATCH_KEY, matchId)
        if (String(route.name || '') !== 'BattlePage') {
          await router.replace(`/battle/${matchId}`)
        }
      } else if (!detail.roomId && !detail.id) {
        sessionStorage.removeItem(ACTIVE_MATCH_KEY)
        room.resetMatchMaking()
      }
      return
    } catch (error: any) {
      lastError = error
      const message = String(error?.message || '')
      const missing = message.includes('房间不存在')
      if (missing && attempt < retries - 1) {
        await sleep(250 * (attempt + 1))
        continue
      }
      if (missing) {
        if (clearOnMissing) {
          clearMatchCache()
          room.resetMatchMaking()
        }
        return
      }
      throw error
    }
  }
  if (lastError) throw lastError
}

async function handleInviteCreated(data: any) {
  if (!canShowInvite()) return
  const inviteId = getInviteId(data)
  if (!inviteId || shownInviteIds.has(inviteId) || inviteDialogOpen) return
  shownInviteIds.add(inviteId)
  inviteDialogOpen = true
  const inviterName = getInviterName(data)

  try {
    ElMessage.closeAll()
    await ElMessageBox.confirm(`${inviterName} 邀请你组队，是否接受？`, '组队邀请', {
      confirmButtonText: '接受',
      cancelButtonText: '拒绝',
      distinguishCancelAndClose: true,
      closeOnClickModal: false,
      closeOnPressEscape: false,
      type: 'info',
    })
    const result = await acceptRoomInvite(inviteId)
    const friendNames = new Map(user.friends.map(f => [String(f.id), f.displayName || f.username]))
    if (result && (result.members?.length || result.players?.length || result.id || result.roomId)) {
      room.syncRoomDetail(result, String(user.userId), user.username, friendNames)
    }
    const roomId = extractRoomId(result)
    if (roomId) await syncRoom(roomId, { retries: 5, clearOnMissing: false })
    if (!room.matchId && !sessionStorage.getItem(ACTIVE_MATCH_KEY)) {
      await router.push('/matchmaking')
    }
  } catch (action) {
    if (action === 'cancel') await rejectRoomInvite(inviteId).catch(() => {})
  } finally {
    inviteDialogOpen = false
  }
}

async function pollPendingInvites() {
  if (!user.isLoggedIn || !canShowInvite() || inviteDialogOpen) return
  try {
    const pending = await getPendingRoomInvites()
    const next = pending.find((item) => {
      const id = String(item.inviteId ?? '')
      return id && !shownInviteIds.has(id)
    })
    if (!next) return
    await handleInviteCreated({
      inviteId: next.inviteId,
      fromUsername: next.fromUsername,
      fromUserId: next.fromUserId,
    })
  } catch {
    // ignore poll errors
  }
}

function startPendingInvitePoll() {
  if (pendingInviteTimer || !user.isLoggedIn) return
  void pollPendingInvites()
  pendingInviteTimer = setInterval(() => { void pollPendingInvites() }, 12_000)
}

function stopPendingInvitePoll() {
  if (pendingInviteTimer) clearInterval(pendingInviteTimer)
  pendingInviteTimer = null
}

function getEventMatchId(data: any) {
  return String(data?.matchId ?? data?.data?.matchId ?? '')
}

function handlePresenceChanged(data: any) {
  const userId = String(data?.userId ?? data?.data?.userId ?? '')
  const presenceStatus = data?.presenceStatus ?? data?.data?.presenceStatus
  const invitable = Boolean(data?.invitable ?? data?.data?.invitable)
  if (!userId || !presenceStatus) {
    user.loadFriends()
    return
  }
  user.updateFriendPresence(userId, presenceStatus, invitable)
}

async function handleWsConnected() {
  room.isConnected = true
  refreshFriends()
  startPendingInvitePoll()
  const current = await getCurrentRoom().catch(() => null)
  const fromRoom = current?.matchId != null && current.matchId !== '' ? String(current.matchId) : ''
  let matchId = fromRoom
  if (!matchId) {
    const live = await getCurrentMatch().catch(() => null)
    matchId = live?.matchId != null && live.matchId !== '' ? String(live.matchId) : ''
  }
  if (matchId) {
    sessionStorage.setItem(ACTIVE_MATCH_KEY, matchId)
    room.setMatchId(matchId)
    if (current && Number(current.status) !== 3 && !current.closedAt) {
      room.syncRoomDetail(current, String(user.userId), user.username, new Map(user.friends.map(f => [String(f.id), f.displayName || f.username])))
    }
    const routeName = String(route.name || '')
    if (routeName !== 'BattlePage' && routeName !== 'ResultPage' && !isPreGameRoute.value) {
      if (String(route.params.matchId || '') !== matchId) {
        await router.replace(`/battle/${matchId}`)
      }
    }
    return
  }
  if (String(route.name || '') === 'BattlePage') return
  const status = Number(current?.status)
  if (current && status !== 3 && !current.closedAt && (current.members?.length || current.players?.length)) {
    room.syncRoomDetail(current, String(user.userId), user.username, new Map(user.friends.map(f => [String(f.id), f.displayName || f.username])))
    return
  }
  const persistedRoomId = sessionStorage.getItem('activeRoomId') || room.roomId
  if (persistedRoomId) {
    await syncRoom(persistedRoomId, { retries: 2, clearOnMissing: true }).catch(() => {
      room.resetMatchMaking()
    })
  }
}

function handleHeartbeatAck() {
  room.isConnected = true
}

async function refreshFriends() {
  if (user.isLoggedIn) await user.loadFriends().catch(() => {})
}

function startFriendsFallbackRefresh() {
  if (friendsRefreshTimer || !user.isLoggedIn) return
  friendsRefreshTimer = setInterval(() => {
    if (String(route.name || '') === 'BattlePage') return
    void refreshFriends()
  }, 30_000)
}

function stopFriendsFallbackRefresh() {
  if (friendsRefreshTimer) clearInterval(friendsRefreshTimer)
  friendsRefreshTimer = null
}

async function handleRoomAcceptedOrCreated(data: any) {
  const roomId = extractRoomId(data)
  if (!roomId) return
  room.setMatchId('')
  sessionStorage.removeItem(ACTIVE_MATCH_KEY)
  sessionStorage.setItem('activeRoomId', roomId)
  room.roomId = roomId
  await syncRoom(roomId, { retries: 8, clearOnMissing: false })
  await user.loadFriends().catch(() => {})
  if (room.matchId || sessionStorage.getItem(ACTIVE_MATCH_KEY)) return
  if (String(route.name || '') !== 'MatchMaking') {
    await router.push('/matchmaking')
  }
}

async function handleRoomClosed(data: any) {
  const closedId = String(data?.roomId ?? data?.data?.roomId ?? '')
  const currentId = String(room.roomId || sessionStorage.getItem('activeRoomId') || '')
  if (closedId && currentId && closedId !== currentId) {
    await refreshFriends()
    return
  }
  ElMessage.closeAll()
  const inBattle = String(route.name || '') === 'BattlePage'
  sessionStorage.removeItem('activeRoomId')
  if (!inBattle) {
    clearMatchCache()
    room.resetMatchMaking()
  }
  await refreshFriends()
}

async function handleMatchStarted(data: any) {
  const matchId = getEventMatchId(data) || room.matchId || sessionStorage.getItem(ACTIVE_MATCH_KEY) || ''
  console.log('[ws match.started]', data)
  console.log('[ws match.started] resolved matchId =', matchId)
  if (!matchId) return
  room.setMatchId(matchId)
  sessionStorage.setItem(ACTIVE_MATCH_KEY, matchId)
  await refreshFriends()
  if (String(route.name || '') !== 'BattlePage' || String(route.params.matchId || '') !== matchId) {
    await router.replace(`/battle/${matchId}`)
  }
}

async function handleMatchEnded() {
  const currentRoomId = room.roomId || sessionStorage.getItem('activeRoomId') || ''
  clearMatchCache()
  room.resetMatchMaking()
  if (currentRoomId) {
    await leaveRoomApi(currentRoomId).catch(() => {})
  }
  room.resetMatchMaking()
  await refreshFriends()
}


function ensureRoomSocket() {
  if (!sessionReady.value) return
  const accessToken = user.token || localStorage.getItem('token')
  if (!accessToken || isPreGameRoute.value) {
    disconnectRoomSocket()
    stopFriendsFallbackRefresh()
    stopPendingInvitePoll()
    return
  }
  if (user.userId) room.setCurrentUser(user.userId)
  connectRoomSocket(accessToken)
  startFriendsFallbackRefresh()
}

function handleTokenRefreshed(event: Event) {
  const detail = (event as CustomEvent<{ token?: string; user?: { id?: number | string } }>).detail
  if (!detail?.token) return
  user.token = detail.token
  if (detail.user?.id != null) {
    user.userId = String(detail.user.id)
    room.setCurrentUser(user.userId)
  }
  connectRoomSocket(detail.token)
}

function handleAuthExpired() {
  user.logout()
  disconnectRoomSocket()
  stopFriendsFallbackRefresh()
  sessionStorage.removeItem('activeMatchId')
  clearMatchCache()
  ElMessage.warning('登录已过期，请重新登录')
  router.push('/login')
}

function handleSessionReplaced() {
  if (!user.token && !localStorage.getItem('token')) return
  user.logout()
  disconnectRoomSocket()
  stopFriendsFallbackRefresh()
  sessionStorage.removeItem('activeMatchId')
  clearMatchCache()
  ElMessage.warning('账号已在其他端登录')
  router.push('/login')
}

onMounted(() => {
  window.addEventListener('auth:token-refreshed', handleTokenRefreshed)
  window.addEventListener('auth:expired', handleAuthExpired)
  // 清掉旧版写在 localStorage 里的对局缓存，不影响当前 sessionStorage
  localStorage.removeItem('activeMatchId')
  localStorage.removeItem('activeRoomId')
  unsubscribeFns.push(
    subscribeRoomEvent('room.invite.created', handleInviteCreated),
    subscribeRoomEvent('room.invite.accepted', handleRoomAcceptedOrCreated),
    subscribeRoomEvent('room.created', handleRoomAcceptedOrCreated),
    subscribeRoomEvent('friend.presence.changed', handlePresenceChanged),
    subscribeRoomEvent('ws.heartbeat.ack', handleHeartbeatAck),
    subscribeRoomEvent('ws.connected', handleWsConnected),
    subscribeRoomEvent('room.closed', handleRoomClosed),
    subscribeRoomEvent('match.started', handleMatchStarted),
    subscribeRoomEvent('match.ended', handleMatchEnded),
    subscribeRoomEvent('auth.session.replaced', handleSessionReplaced),
  )
})

// 有登录态且已进入游戏后再建立房间 WS（开场 CG / 登录页不连，避免未进游戏就弹邀请）
watch(() => user.token, (newToken) => {
  sessionReady.value = !!newToken
  ensureRoomSocket()
  if (newToken && !isPreGameRoute.value) startPendingInvitePoll()
  else stopPendingInvitePoll()
}, { immediate: true })

watch(() => route.fullPath, () => {
  ensureRoomSocket()
  if (user.token && !isPreGameRoute.value) startPendingInvitePoll()
  else stopPendingInvitePoll()
})

onUnmounted(() => {
  window.removeEventListener('auth:token-refreshed', handleTokenRefreshed)
  window.removeEventListener('auth:expired', handleAuthExpired)
  stopFriendsFallbackRefresh()
  stopPendingInvitePoll()
  unsubscribeFns.splice(0).forEach((unsubscribe) => unsubscribe())
})
</script>

<style lang="scss">
.app-shell {
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: var(--color-bg-base);
  color: var(--color-text-primary);
}
</style>
