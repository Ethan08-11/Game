<template>
  <div class="quests-page" :style="{ '--quests-bg': bgUrl ? `url(${bgUrl})` : '' }">
    <BackButton to="/game-hall" :text="t('返回大厅')" />

    <div class="quest-panel" :style="{ '--panel-bg': `url(${panelBg})`, '--list-bg': `url(${listBg})` }">
      <div v-if="loading" class="state-msg">{{ t('加载中...') }}</div>
      <div v-else-if="error" class="state-msg state-error">{{ error }}</div>
      <div v-else-if="taskGroups.length === 0" class="state-msg">{{ t('暂无任务') }}</div>

      <div v-else class="task-list-area">
        <div class="quest-summary" :data-tutorial="firstClaimId == null ? 'quest-claim' : undefined">
          <span v-if="restDay">{{ lang === 'en' ? `Work days full ${workDaysUsed}/${workDaysQuota}. Rest days pay no gold` : `本月工作日已满 ${workDaysUsed}/${workDaysQuota}，休息日不发金币` }}</span>
          <span v-else>{{ lang === 'en' ? `${remainingMoney} gold left today · work days ${workDaysUsed}/${workDaysQuota}` : `今日还可领 ${remainingMoney} 金币 · 本月工作日 ${workDaysUsed}/${workDaysQuota}` }}</span>
          <span>{{ lang === 'en' ? `Weekly ${weeklyClaims}/${weeklyClaimLimit}` : `周任务 ${weeklyClaims}/${weeklyClaimLimit}` }}</span>
          <span class="quest-reset">{{ lang === 'en' ? `Refresh in ${resetLabel}` : `刷新倒计时 ${resetLabel}` }}</span>
        </div>
        <p v-if="makeupText" class="makeup-line">{{ makeupText }}</p>
        <template v-for="(entry, idx) in flatTaskList" :key="entry.task.id">
          <div v-if="entry.sectionStart" class="type-section">
            <div class="type-header">
              <span
                class="type-tag"
                :class="'tag-' + entry.type"
                :style="tagBgStyle(entry.type)"
              >{{ t(typeLabel(entry.type)) }}</span>
              <span class="type-count">{{ groupTaskCount(entry.type) }} {{ t('个任务') }}</span>
            </div>
          </div>
          <div
            class="card"
            :class="{ 'card-hero': entry.task.taskType === 'weekly' }"
            :style="{ animationDelay: `${idx * 0.08}s` }"
          >
            <QuestTaskIcon class="task-medal" :code="entry.task.taskCode" />
            <div class="card-info">
              <div class="task-name">{{ shownTask(entry.task).name }}</div>
              <div class="task-desc">{{ shownTask(entry.task).description }}</div>
              <div class="task-progress">
                <div class="progress-track">
                  <div class="progress-fill" :style="{ width: progressPercent(entry.task) + '%' }"></div>
                </div>
                <span class="progress-text">{{ progressText(entry.task) }}</span>
              </div>
              <div v-if="showWeeklyHints(entry.task)" class="weekly-hints">
                {{ hintNames(weeklySuggestions) }}
              </div>
            </div>
            <div class="card-side">
              <div class="card-reward">
                <span class="reward-icon">{{ rewardIcon(entry.task.rewardType) }}</span>
                <span class="reward-text">{{ rewardText(entry.task) }}</span>
              </div>
              <button
                v-if="canClaim(entry.task)"
                class="quest-action claim"
                :data-tutorial="entry.task.id === firstClaimId ? 'quest-claim' : undefined"
                :disabled="claimingId === entry.task.id"
                @click="onClaim(entry.task)"
              >{{ claimingId === entry.task.id ? t('领取中') : t('领取') }}</button>
              <button
                v-else-if="restDayBlocked(entry.task)"
                class="quest-action done"
                disabled
              >{{ t('休息日') }}</button>
              <button
                v-else-if="weeklyBlocked(entry.task)"
                class="quest-action done"
                disabled
              >{{ t('本月已满') }}</button>
              <button
                v-else-if="entry.task.status >= 3"
                class="quest-action done"
                disabled
              >{{ t('已领取') }}</button>
              <button
                v-else-if="canGoStart(entry.task)"
                class="quest-action go"
                @click="goStartMatch"
              >{{ t('去开局') }}</button>
            </div>
          </div>
        </template>
      </div>
    </div>

    <!-- 成长标签调节器 -->
    <Teleport to="body">
      <div v-if="showGrowthAdjuster" class="tag-adjuster-panel" style="right: 12px; bottom: 108px;">
        <div class="tag-adjuster-header">
          <span>成长标签调节</span>
          <button class="tag-adjuster-close" @click="showGrowthAdjuster = false">✕</button>
        </div>
        <div class="tag-adjuster-body">
          <label>大小 <span>{{ growthSize }}px</span></label>
          <input type="range" v-model.number="growthSize" min="20" max="200" />
          <label>水平偏移 <span>{{ growthX }}px</span></label>
          <input type="range" v-model.number="growthX" min="-200" max="200" />
          <label>垂直偏移 <span>{{ growthY }}px</span></label>
          <input type="range" v-model.number="growthY" min="-100" max="100" />
        </div>
      </div>
      <button class="tag-adjuster-toggle" style="right: 12px; bottom: 56px;" @click="showGrowthAdjuster = !showGrowthAdjuster">⚙G</button>

      <!-- 事件标签调节器 -->
      <div v-if="showEventAdjuster" class="tag-adjuster-panel" style="right: 56px; bottom: 108px;">
        <div class="tag-adjuster-header">
          <span>事件标签调节</span>
          <button class="tag-adjuster-close" @click="showEventAdjuster = false">✕</button>
        </div>
        <div class="tag-adjuster-body">
          <label>大小 <span>{{ eventSize }}px</span></label>
          <input type="range" v-model.number="eventSize" min="20" max="200" />
          <label>水平偏移 <span>{{ eventX }}px</span></label>
          <input type="range" v-model.number="eventX" min="-200" max="200" />
          <label>垂直偏移 <span>{{ eventY }}px</span></label>
          <input type="range" v-model.number="eventY" min="-100" max="100" />
        </div>
      </div>
      <button class="tag-adjuster-toggle" style="right: 56px; bottom: 56px;" @click="showEventAdjuster = !showEventAdjuster">⚙E</button>
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchMyTaskBoard, claimTask, claimMakeup, type MakeupOffer, type WeeklyPlayerHint } from '@/api'
import { formatOwedDay, makeupLine } from '@/utils/makeupText'
import { formatPlayerName } from '@/utils/playerName'
import type { UserTask } from '@/api'
import { useUserStore } from '@/store/user'
import { useTutorialStore } from '@/store/tutorial'
import BackButton from '@/components/BackButton.vue'
import QuestTaskIcon from '@/components/QuestTaskIcon.vue'
import { lang, t } from '@/i18n'
import { localizeTask } from '@/i18n/catalog'
import hallBgDay from '@/assets/hall-bg2.webp'
import hallBgNight from '@/assets/hall-bg.webp'
import panelBg from '@/assets/quest-panel-bg.webp'
import listBg from '@/assets/quest-list-bg.webp'
import dailyTagBg from '@/assets/tag-daily-bg.webp'
import growthTagBg from '@/assets/tag-growth-bg.webp'
import eventTagBg from '@/assets/tag-event-bg.webp'

interface TaskGroup {
  type: string
  tasks: UserTask[]
}

const router = useRouter()
const user = useUserStore()
const tutorial = useTutorialStore()
const tasks = ref<UserTask[]>([])
const remainingMoney = ref(0)
const workDaysUsed = ref(0)
const workDaysQuota = ref(0)
const restDay = ref(false)
const weeklyClaims = ref(0)
const weeklyClaimLimit = ref(4)
const weeklySuggestions = ref<WeeklyPlayerHint[]>([])
const makeup = ref<MakeupOffer | null>(null)
const resetInSeconds = ref(0)
const loading = ref(true)
const error = ref('')
const bgUrl = ref('')
const claimingId = ref<number | null>(null)
let resetTimer: ReturnType<typeof setInterval> | null = null

const typeOrder = ['daily', 'weekly', 'growth', 'event']

const taskGroups = computed<TaskGroup[]>(() => {
  const map = new Map<string, UserTask[]>()
  for (const t of tasks.value) {
    const list = map.get(t.taskType) || []
    list.push(t)
    map.set(t.taskType, list)
  }
  const makeupCards = makeupQuestCards()
  if (makeupCards.length) {
    map.set('daily', [...(map.get('daily') || []), ...makeupCards])
  }
  return typeOrder
    .filter(t => map.has(t))
    .map(type => ({ type, tasks: map.get(type)! }))
})

function makeupQuestCards(): UserTask[] {
  const offer = makeup.value
  if (!offer?.questSlot) return []
  const day = formatOwedDay(offer.questDay, false)
  const canStart = offer.dailyReady !== false && !offer.usedToday && !offer.finishReady
  const wait = canStart ? 'MATCH_COUNT' : 'MAKEUP_WAIT'
  const finishGold = offer.questFinishGold ?? 0
  const winGold = offer.questWinGold ?? 10
  const claimed = offer.questClaimed === true
  const finishStatus = offer.finishReady ? 2 : (claimed || offer.winReady ? 3 : 0)
  const winStatus = offer.winReady ? 2 : (claimed || offer.finishReady ? 3 : 0)
  const cards: UserTask[] = [
    {
      id: -1,
      taskId: -1,
      taskCode: 'T-MAKEUP-FINISH',
      taskName: `补打第 ${offer.questSlot} 局`,
      taskType: 'daily',
      description: offer.finishReady
        ? `补${day}第 ${offer.questSlot} 局已打完，完成金币可领取。`
        : claimed
          ? `补${day}第 ${offer.questSlot} 局，完成金币已领取。`
          : `补${day}第 ${offer.questSlot} 局。今天打满 3 局后勾选补打，打完在这里领取。`,
      rewardType: 'money',
      rewardValue: JSON.stringify({ amount: finishGold }),
      targetCount: 1,
      progressValue: finishStatus > 0 ? 1 : 0,
      status: finishStatus,
      progressType: wait,
    },
  ]
  if (winGold > 0) {
    cards.push({
      id: -2,
      taskId: -2,
      taskCode: 'T-MAKEUP-WIN',
      taskName: '补打获胜',
      taskType: 'daily',
      description: offer.winReady
        ? `这局补打赢了，胜利金币可领取。`
        : `这局补打赢了，再领 ${winGold} 金币。`,
      rewardType: 'money',
      rewardValue: JSON.stringify({ amount: winGold }),
      targetCount: 1,
      progressValue: winStatus > 0 ? 1 : 0,
      status: winStatus,
      progressType: winStatus === 2 ? 'MAKEUP_WAIT' : wait,
    })
  }
  return cards
}

interface FlatTaskEntry {
  task: UserTask
  type: string
  sectionStart: boolean
}

const flatTaskList = computed<FlatTaskEntry[]>(() => {
  const result: FlatTaskEntry[] = []
  for (const group of taskGroups.value) {
    for (let i = 0; i < group.tasks.length; i++) {
      result.push({
        task: group.tasks[i],
        type: group.type,
        sectionStart: i === 0,
      })
    }
  }
  return result
})

function groupTaskCount(type: string): number {
  return taskGroups.value.find(g => g.type === type)?.tasks.length ?? 0
}

const resetLabel = computed(() => {
  const total = Math.max(0, resetInSeconds.value)
  const h = Math.floor(total / 3600)
  const m = Math.floor((total % 3600) / 60)
  const s = total % 60
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
})

function progressText(task: UserTask): string {
  const current = Math.min(task.progressValue || 0, task.targetCount || 0)
  return `${current}/${task.targetCount || 0}`
}

function progressPercent(task: UserTask): number {
  const target = task.targetCount || 1
  return Math.min(100, Math.round(((task.progressValue || 0) / target) * 100))
}

function canGoStart(task: UserTask): boolean {
  const type = (task.progressType || '').toUpperCase()
  return type !== 'LOGIN_COUNT' && type !== 'LOGIN_STREAK' && type !== 'MAKEUP_WAIT'
}

function canClaim(task: UserTask): boolean {
  return task.status === 2 && !restDayBlocked(task) && !weeklyBlocked(task)
}

const firstClaimId = computed(() => flatTaskList.value.find(entry => canClaim(entry.task))?.task.id ?? null)

watch(firstClaimId, (id) => {
  if (!tutorial.is('quest-claim')) return
  tutorial.hint = id == null ? 'no-claim' : ''
}, { immediate: true })

function weeklyBlocked(task: UserTask): boolean {
  return task.taskType === 'weekly' && task.status === 2 && weeklyClaims.value >= weeklyClaimLimit.value
}

function showWeeklyHints(task: UserTask): boolean {
  return task.taskType === 'weekly' && task.status < 3 && weeklySuggestions.value.length > 0
}

function hintNames(list: WeeklyPlayerHint[]): string {
  return list.map(item => formatPlayerName(item.name)).filter(Boolean).join('、')
}

const makeupText = computed(() => makeupLine(makeup.value, lang.value === 'en'))

function restDayBlocked(task: UserTask): boolean {
  if (task.taskCode === 'T-MAKEUP-FINISH' || task.taskCode === 'T-MAKEUP-WIN') return false
  return restDay.value && task.status === 2 && task.rewardType === 'money'
}

function goStartMatch() {
  const matchId = sessionStorage.getItem('activeMatchId')
  if (matchId) {
    router.push(`/battle/${matchId}`)
    return
  }
  router.push('/customer-current')
}

async function loadBoard() {
  const board = await fetchMyTaskBoard()
  tasks.value = board.tasks || []
  remainingMoney.value = board.remainingMoney || 0
  workDaysUsed.value = board.workDaysUsed || 0
  workDaysQuota.value = board.workDaysQuota || 0
  restDay.value = Boolean(board.restDay)
  weeklyClaims.value = board.weeklyClaims || 0
  weeklyClaimLimit.value = board.weeklyClaimLimit || 4
  weeklySuggestions.value = (board.weeklySuggestions || []).slice(0, 3)
  makeup.value = board.makeup || null
  resetInSeconds.value = board.resetInSeconds || 0
}

async function onClaim(task: UserTask) {
  if (claimingId.value != null) return
  claimingId.value = task.id
  try {
    const result = task.taskCode === 'T-MAKEUP-WIN'
      ? await claimMakeup('win')
      : task.taskCode === 'T-MAKEUP-FINISH'
        ? await claimMakeup('finish')
        : await claimTask(task.id)
    ElMessage.success(result.message || '领取成功')
    if (tutorial.is('quest-claim')) tutorial.setStep('done')
    await loadBoard()
    user.loadMe().catch(() => {})
    user.loadPoints().catch(() => {})
  } catch (e) {
    ElMessage.error((e as Error).message || '领取失败')
  } finally {
    claimingId.value = null
  }
}

onMounted(() => {
  const hour = new Date().getHours()
  bgUrl.value = hour >= 6 && hour < 18 ? hallBgDay : hallBgNight
  loadBoard()
    .catch(e => { error.value = e.message || '加载任务失败' })
    .finally(() => { loading.value = false })
  resetTimer = setInterval(() => {
    if (resetInSeconds.value > 0) resetInSeconds.value -= 1
  }, 1000)
})

onUnmounted(() => {
  if (resetTimer) clearInterval(resetTimer)
})

// 成长标签调节器
const showGrowthAdjuster = ref(false)
const growthSize = ref(80)
const growthX = ref(0)
const growthY = ref(0)
// 事件标签调节器
const showEventAdjuster = ref(false)
const eventSize = ref(80)
const eventX = ref(0)
const eventY = ref(0)

const tagBgMap: Record<string, string> = {
  daily: dailyTagBg,
  weekly: eventTagBg,
  growth: growthTagBg,
  event: eventTagBg,
}
function tagBgStyle(type: string) {
  const bg = tagBgMap[type]
  if (!bg) return {}
  const style: Record<string, string> = {
    background: `url(${bg}) center/contain no-repeat`,
    color: '#4a3520',
  }
  if (type === 'growth') {
    style.width = growthSize.value + 'px'
    style.height = growthSize.value + 'px'
    style.transform = `translate(${growthX.value}px, ${growthY.value}px)`
  } else if (type === 'event') {
    style.width = eventSize.value + 'px'
    style.height = eventSize.value + 'px'
    style.transform = `translate(${eventX.value}px, ${eventY.value}px)`
  }
  return style
}

function typeLabel(type: string): string {
  const labels: Record<string, string> = {
    daily: '每日',
    weekly: '每周',
    growth: '成长',
    event: '事件',
  }
  return t(labels[type] || type)
}

function parseReward(rewardValue: string): Record<string, any> {
  try { return JSON.parse(rewardValue) } catch { return {} }
}

function rewardIcon(rewardType: string): string {
  const icons: Record<string, string> = {
    money: '$',
    exp: '★',
    item: '◇',
  }
  return icons[rewardType] || '?'
}

function shownTask(task: UserTask) {
  if (lang.value === 'en' && task.taskCode === 'T-MAKEUP-FINISH') {
    const slot = makeup.value?.questSlot || 0
    const when = formatOwedDay(makeup.value?.questDay, true)
    return {
      name: `Makeup match ${slot}`,
      description: makeup.value?.finishReady
        ? `Make up ${when}, match ${slot}. The finish gold can be claimed.`
        : `Make up ${when}, match ${slot}. Finish today's 3 matches, check makeup, then claim this.`,
    }
  }
  if (lang.value === 'en' && task.taskCode === 'T-MAKEUP-WIN') {
    return {
      name: 'Makeup win',
      description: makeup.value?.winReady
        ? 'The makeup win gold can be claimed.'
        : 'Win that makeup match to claim the extra gold.',
    }
  }
  return localizeTask(task.taskCode, task.taskName, task.description)
}

function rewardText(task: UserTask): string {
  const val = parseReward(task.rewardValue)
  switch (task.rewardType) {
    case 'money':
      return lang.value === 'en' ? `+${val.amount || 0} gold` : `+${val.amount || 0} 金币`
    case 'exp':
      return lang.value === 'en' ? `+${val.amount || 0} EXP` : `+${val.amount || 0} 经验`
    case 'item':
      return `${val.itemCode || ''} x${val.count || 0}`
    default:
      return task.rewardValue
  }
}
</script>

<style scoped>
.quests-page {
  position: relative;
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  isolation: isolate;
}
.quests-page::before {
  content: '';
  position: absolute;
  inset: -20px;
  z-index: -1;
  background: var(--quests-bg) center/cover no-repeat;
  filter: blur(8px);
}

.quest-panel {
  position: relative;
  width: 100%;
  height: 100%;
  background: var(--panel-bg) center/contain no-repeat;
  padding: var(--space-10) var(--space-12);
  display: flex;
  flex-direction: column;
  align-items: center;
  color: #4a3520;
}

.state-msg {
  text-align: center;
  padding: var(--space-16) 0;
  font-size: var(--text-lg);
  color: #4a3520;
}
.state-error { color: #4a3520; }

.task-list-area {
  width: 100%;
  max-width: 640px;
  max-height: 65vh;
  margin-top: 7em;
  overflow-y: auto;
  min-height: 0;
}

.type-section {
  width: 100%;
  margin-bottom: var(--space-3);
}
.type-header {
  display: flex; align-items: center; gap: var(--space-2);
  margin-bottom: var(--space-6);
}
.type-tag {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-2) var(--space-3); border-radius: var(--radius-sm);
  font-size: var(--text-sm); font-weight: var(--weight-semibold);
  min-width: 80px;
  min-height: 40px;
}
.tag-daily { color: #4a3520; }
.tag-weekly { color: #4a3520; }
.tag-growth { color: #4a3520; }
.tag-event { color: #4a3520; }
.type-count {
  font-size: var(--text-xs); color: #4a3520;
  margin-left: auto;
}

.card {
  position: relative;
  display: flex; align-items: center; gap: var(--space-4);
  padding: 32px var(--space-5); margin-bottom: var(--space-1);
  background: var(--list-bg) center/100% 100% no-repeat;
  border-radius: 0;
  border: none;
  zoom: 0.75;
  overflow: visible;
  transition: filter var(--transition-fast);
  animation: bounceIn 0.45s cubic-bezier(0.34, 1.56, 0.64, 1) both;
}
.task-medal {
  position: absolute;
  left: 18px;
  top: 50%;
  width: 86px;
  height: 86px;
  transform: translateY(-50%);
  pointer-events: none;
  z-index: 1;
}
.card:hover { filter: brightness(1.1); }

@keyframes bounceIn {
  0% { opacity: 0; transform: translateY(24px) scale(0.92); }
  100% { opacity: 1; transform: translateY(0) scale(1); }
}

.card-info { flex: 1; min-width: 0; margin-left: 8em; }
.task-name { font-weight: var(--weight-semibold); }
.task-desc { font-size: var(--text-sm); color: #4a3520; }
.weekly-hints {
  margin-top: 4px;
  font-size: var(--text-xs);
  color: #4a3520;
  line-height: 1.45;
}
.task-target { font-size: var(--text-xs); color: #4a3520; margin-top: 2px; }
.task-progress {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
}
.progress-track {
  flex: 1;
  height: 8px;
  border-radius: 99px;
  background: rgba(74, 53, 32, 0.18);
  overflow: hidden;
}
.progress-fill {
  height: 100%;
  border-radius: 99px;
  background: #c4a962;
}
.progress-text {
  font-size: var(--text-xs);
  color: #4a3520;
  min-width: 2.6em;
  text-align: right;
}
.quest-summary {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 0 8px 12px;
  font-size: var(--text-sm);
  font-weight: var(--weight-semibold);
  color: #4a3520;
}
.quest-reset { font-weight: var(--weight-regular); opacity: 0.85; }
.makeup-line {
  margin: 0 8px 12px;
  color: #4a3520;
  font-size: var(--text-xl);
  line-height: 1.5;
}
.card-hero {
  filter: brightness(1.06);
  box-shadow: inset 0 0 0 2px rgba(196, 169, 98, 0.55);
}
.card-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  flex-shrink: 0;
  margin-right: 3em;
}
.quest-action {
  min-width: 76px;
  height: 28px;
  border: 1px solid #8a6a3a;
  border-radius: 4px;
  background: #f3e2b8;
  color: #4a3520;
  font-size: 12px;
  cursor: pointer;
}
.quest-action.claim { background: #d4b56a; font-weight: 700; }
.quest-action.go { background: #efe0c0; }
.quest-action.done {
  background: transparent;
  border-color: transparent;
  color: #7a6850;
  cursor: default;
}

.card-reward {
  display: flex; align-items: center; gap: var(--space-1);
  color: #4a3520; flex-shrink: 0;
}
.reward-icon { font-size: var(--text-lg); font-weight: var(--weight-bold); }
.reward-text { font-size: var(--text-sm); }
</style>

<style>
.tag-adjuster-toggle {
  position: fixed;
  z-index: 9998;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.2);
  background: rgba(0, 0, 0, 0.5);
  color: #fff;
  font-size: 11px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}
.tag-adjuster-panel {
  position: fixed;
  z-index: 9998;
  width: 220px;
  background: rgba(20, 20, 20, 0.9);
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 8px;
  padding: 12px;
  color: #ccc;
  font-size: 13px;
}
.tag-adjuster-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
  font-weight: bold;
  color: #fff;
}
.tag-adjuster-close {
  background: none;
  border: none;
  color: #999;
  cursor: pointer;
  font-size: 14px;
}
.tag-adjuster-body label {
  display: flex;
  justify-content: space-between;
  margin: 6px 0 2px;
}
.tag-adjuster-body label span {
  color: var(--color-accent, #c4a962);
}
.tag-adjuster-body input[type="range"] {
  width: 100%;
  accent-color: var(--color-accent, #c4a962);
}
</style>
