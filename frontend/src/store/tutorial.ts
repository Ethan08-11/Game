import { defineStore } from 'pinia'
import { ref } from 'vue'
import { saveTutorialStep } from '@/api'

export const TUTORIAL_STEPS = [
  'hall-gold',
  'hall-start',
  'pick-portrait',
  'pick-confirm',
  'room-invite',
  'room-dept',
  'room-ready',
  'battle-goal',
  'battle-play',
  'battle-end',
  'battle-bully',
  'hall-quest',
  'quest-claim',
  'done',
] as const

export type TutorialStep = (typeof TUTORIAL_STEPS)[number]

const STEP_SET = new Set<string>(TUTORIAL_STEPS)
const HIDDEN_KEY = 'tutorialHidden'

export const useTutorialStore = defineStore('tutorial', () => {
  const step = ref<TutorialStep>('done')
  const hidden = ref(sessionStorage.getItem(HIDDEN_KEY) === '1')
  const hint = ref('')

  function adopt(value?: string) {
    const incoming = value && STEP_SET.has(value) ? value as TutorialStep : 'done'
    if (step.value !== 'done') return
    step.value = incoming
  }

  function is(value: TutorialStep) {
    return step.value === value
  }

  function setStep(next: TutorialStep) {
    if (!STEP_SET.has(next)) return
    step.value = next
    if (next === 'done') hint.value = ''
    void saveTutorialStep(next).catch(() => {})
  }

  function ack() {
    if (step.value === 'hall-gold') setStep('hall-start')
    else if (step.value === 'battle-goal') setStep('battle-play')
    else if (step.value === 'battle-bully') setStep('hall-quest')
  }

  function skip() {
    hidden.value = false
    sessionStorage.removeItem(HIDDEN_KEY)
    setStep('done')
  }

  function hide() {
    hidden.value = true
    sessionStorage.setItem(HIDDEN_KEY, '1')
  }

  function replay() {
    hidden.value = false
    sessionStorage.removeItem(HIDDEN_KEY)
    hint.value = ''
    setStep('hall-gold')
  }

  function reset() {
    step.value = 'done'
    hint.value = ''
    hidden.value = false
    sessionStorage.removeItem(HIDDEN_KEY)
  }

  const showing = () => step.value !== 'done' && !hidden.value

  return { step, hidden, hint, adopt, is, setStep, ack, skip, hide, replay, reset, showing }
})
