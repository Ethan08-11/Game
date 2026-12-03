<template>
  <Teleport to="body">
    <div v-if="visible" class="tutorial-coach" :style="{ zIndex: layerZ }">
      <template v-if="hole">
        <div class="shade" :style="shadeTop"></div>
        <div class="shade" :style="shadeLeft"></div>
        <div class="shade" :style="shadeRight"></div>
        <div class="shade" :style="shadeBottom"></div>
        <div class="ring" :style="ringStyle"></div>
      </template>
      <div v-else class="shade shade-full"></div>
      <div class="card" :style="cardStyle">
        <p>{{ message }}</p>
        <div class="actions">
          <button v-if="showAck" type="button" class="ack" @click="tutorial.ack()">{{ word('ack') }}</button>
          <button type="button" @click="tutorial.skip()">{{ word('skip') }}</button>
          <button type="button" @click="tutorial.hide()">{{ word('close') }}</button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { lang } from '@/i18n'
import { tutorialCopy } from '@/tutorial/copy'
import { useTutorialStore, type TutorialStep } from '@/store/tutorial'
import { useUserStore } from '@/store/user'

const PAGE: Partial<Record<TutorialStep, string>> = {
  'hall-gold': '/game-hall',
  'hall-start': '/game-hall',
  'hall-quest': '/game-hall',
  'pick-portrait': '/customer-current',
  'pick-confirm': '/customer-current',
  'room-invite': '/matchmaking',
  'room-dept': '/matchmaking',
  'room-ready': '/matchmaking',
  'battle-goal': '/battle',
  'battle-play': '/battle',
  'battle-end': '/battle',
  'battle-bully': '/battle',
  'quest-claim': '/quests',
}

const ACK: TutorialStep[] = ['hall-gold', 'battle-goal', 'battle-bully']

const route = useRoute()
const tutorial = useTutorialStore()
const user = useUserStore()
const box = ref<{ top: number; left: number; width: number; height: number } | null>(null)
const liveHint = ref('')
const layerZ = ref(2600)
const paused = ref(false)
let timer = 0

const onPage = computed(() => {
  const page = PAGE[tutorial.step]
  if (!page || !tutorial.showing()) return false
  if (page === '/battle') return route.path.startsWith('/battle')
  return route.path === page
})

const visible = computed(() => user.audience === 'PUBLIC' && onPage.value && !paused.value)

const showAck = computed(() => ACK.includes(tutorial.step))
const message = computed(() => {
  const extra = liveHint.value || tutorial.hint
  const key = extra ? `${tutorial.step}:${extra}` : tutorial.step
  return tutorialCopy(key, lang.value === 'en' ? 'en' : 'zh')
})

function word(key: string) {
  return tutorialCopy(key, lang.value === 'en' ? 'en' : 'zh')
}

function documentBlocked() {
  return Array.from(document.querySelectorAll('.el-overlay, .reconnect-overlay, .void-blocked-overlay, .target-overlay')).some((node) => {
    const style = window.getComputedStyle(node)
    return style.display !== 'none' && style.visibility !== 'hidden' && Number(style.opacity) !== 0
  })
}

function findTarget(): HTMLElement | null {
  const step = tutorial.step
  if ((step === 'battle-goal' || step === 'battle-play') && document.querySelector('.first-player-overlay')) {
    return document.querySelector('.first-player-card') as HTMLElement | null
  }
  if (step === 'room-dept') {
    return (document.querySelector('.dept-modal') || document.querySelector('[data-tutorial="room-dept"]')) as HTMLElement | null
  }
  return document.querySelector(`[data-tutorial="${step}"]`) as HTMLElement | null
}

function measure() {
  paused.value = documentBlocked()
  if (!onPage.value || paused.value) {
    box.value = null
    return
  }
  liveHint.value = ''
  if ((tutorial.step === 'battle-goal' || tutorial.step === 'battle-play') && document.querySelector('.first-player-overlay')) {
    liveHint.value = tutorial.step === 'battle-play' ? 'first-player' : ''
  }
  if (tutorial.step === 'room-dept' && document.querySelector('.dept-modal')) liveHint.value = 'dept-modal'
  layerZ.value = route.path.startsWith('/battle')
    ? 200001
    : (document.querySelector('.first-player-overlay') ? 100001 : 2600)
  const target = findTarget()
  if (!target) {
    box.value = null
    return
  }
  const rect = target.getBoundingClientRect()
  if (rect.width < 2 || rect.height < 2) {
    box.value = null
    return
  }
  const pad = 8
  box.value = {
    top: Math.max(0, rect.top - pad),
    left: Math.max(0, rect.left - pad),
    width: rect.width + pad * 2,
    height: rect.height + pad * 2,
  }
}

const hole = computed(() => box.value)
const shadeTop = computed(() => ({ height: `${box.value?.top ?? 0}px` }))
const shadeLeft = computed(() => ({
  top: `${box.value?.top ?? 0}px`,
  width: `${box.value?.left ?? 0}px`,
  height: `${box.value?.height ?? 0}px`,
}))
const shadeRight = computed(() => {
  const holeBox = box.value
  const right = holeBox ? holeBox.left + holeBox.width : 0
  return {
    top: `${holeBox?.top ?? 0}px`,
    left: `${right}px`,
    width: `${Math.max(0, window.innerWidth - right)}px`,
    height: `${holeBox?.height ?? 0}px`,
  }
})
const shadeBottom = computed(() => {
  const holeBox = box.value
  const bottom = holeBox ? holeBox.top + holeBox.height : 0
  return { top: `${bottom}px`, height: `${Math.max(0, window.innerHeight - bottom)}px` }
})
const ringStyle = computed(() => {
  const holeBox = box.value
  if (!holeBox) return {}
  return {
    top: `${holeBox.top}px`,
    left: `${holeBox.left}px`,
    width: `${holeBox.width}px`,
    height: `${holeBox.height}px`,
  }
})
const cardStyle = computed(() => {
  const holeBox = box.value
  const width = Math.min(240, window.innerWidth - 24)
  if (!holeBox) {
    return { width: `${width}px`, left: '50%', top: '50%', transform: 'translate(-50%, -50%)' }
  }
  const below = holeBox.top + holeBox.height + 12
  const placeBelow = below + 160 < window.innerHeight
  const top = placeBelow ? below : Math.max(12, holeBox.top - 172)
  let left = holeBox.left
  if (left + width > window.innerWidth - 12) left = window.innerWidth - width - 12
  if (left < 12) left = 12
  return { width: `${width}px`, left: `${left}px`, top: `${top}px` }
})

watch(() => [route.path, tutorial.step, tutorial.hidden, lang.value], () => {
  window.setTimeout(measure, 40)
})

onMounted(() => {
  measure()
  timer = window.setInterval(measure, 400)
  window.addEventListener('resize', measure)
})

onUnmounted(() => {
  window.clearInterval(timer)
  window.removeEventListener('resize', measure)
})
</script>

<style scoped>
.tutorial-coach { position: fixed; inset: 0; pointer-events: none; }
.shade { position: fixed; left: 0; top: 0; width: 100%; background: rgba(20, 12, 4, 0.55); pointer-events: auto; }
.shade-full { height: 100%; }
.ring {
  position: fixed;
  border: 3px solid #f0d48a;
  border-radius: 10px;
  box-shadow: 0 0 0 2px rgba(90, 58, 18, 0.45);
  pointer-events: none;
}
.card {
  position: fixed;
  pointer-events: auto;
  background: #f6ead2;
  color: #4a3018;
  border: 2px solid #c4a15a;
  border-radius: 12px;
  padding: 10px 12px 8px;
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.28);
}
.card p { margin: 0 0 10px; font-size: 15px; line-height: 1.5; }
.actions { display: flex; gap: 8px; justify-content: flex-end; }
.actions button {
  border: 1px solid #b08948;
  background: transparent;
  color: #6a4a22;
  border-radius: 8px;
  padding: 4px 10px;
  cursor: pointer;
}
.actions .ack { background: #e6c98a; font-weight: 700; }
</style>
