/**
 * 游戏相关 API：卡牌、游戏配置、结算
 */

import type { Card } from '@/utils/cardData'
import type { EmployerTrait } from '@/types/gameEntities'
import { apiCall } from './client'

// ---------- 图鉴卡牌（后端 API 格式）----------
export interface ApiCard {
  id: number
  cardId?: number
  cardCode: string
  cardName: string
  deptType: string
  cost: number | null
  cardType: string | null
  confidenceChange?: number
  satisfactionChange?: number
  rageChange?: number
  shieldChange?: number
  description: string
  imageUrl: string | null
  isUnique: number
  status: number
  requireUnlock?: number
  unlocked?: boolean
}

export async function fetchCardList(): Promise<ApiCard[]> {
  const list = await apiCall<any[]>('/cards')
  return (list ?? []).map((item) => {
    const unlocked = item.unlocked == null
      ? Number(item.requireUnlock ?? 0) !== 1
      : Boolean(item.unlocked)
    return {
      ...item,
      id: Number(item.id ?? item.cardId ?? 0),
      unlocked,
    }
  })
}

// ---------- 卡牌 ----------
export async function getAllCards(): Promise<Card[]> {
  return apiCall('/game/cards')
}

export async function getCardsByDept(dept: string): Promise<Card[]> {
  return apiCall(`/game/cards?dept=${encodeURIComponent(dept)}`)
}

// ---------- 配置 ----------
export interface GameConfig {
  turnFunds: number
  initialStamina: number
  maxBullyHP: number
  handSize: number
  bossMinDamage: number
  bossMaxDamage: number
  bullyMinDamage?: number
  bullyMaxDamage?: number
}

export async function getGameConfig(): Promise<GameConfig> {
  return apiCall('/game/config')
}

// ---------- 部门 ----------
export async function getDepartments(): Promise<string[]> {
  return apiCall('/game/departments')
}

export interface CustomerApiItem {
  customerTypeId?: number | string
  customerCode?: string
  customerName?: string
  description?: string
  effectType?: string
  effectValue?: number
  selectionWeight?: number
  triggerChance?: number
  status?: number
  imageUrl?: string | null
  bullyCode?: string | null
  bullyName?: string | null
  bullyDescription?: string | null
  bullySkillSummary?: string | null
  bullySkillChance?: number | null
}

function normalizeRate(value?: number) {
  if (value == null) return undefined
  return value > 1 ? value / 100 : value
}

function normalizeEffectType(customer: CustomerApiItem): EmployerTrait['effectType'] {
  const raw = `${customer.effectType || ''}`
  if (/player_discard/i.test(raw)) return 'player_discard'
  if (/player_shield_next|shield_next/i.test(raw)) return 'player_shield_next'
  if (/clear_boss_shield/i.test(raw)) return 'clear_boss_shield'
  if (/nullify_next_card/i.test(raw)) return 'nullify_next_card'
  if (/zero_defense_shield/i.test(raw)) return 'zero_defense_shield'
  if (/multiply_next_shield/i.test(raw)) return 'multiply_next_shield'
  if (/dual_jujube/i.test(raw)) return 'dual_jujube'
  if (/dual_phone/i.test(raw)) return 'dual_phone'
  if (/player_draw|draw_cards/i.test(raw)) return 'player_draw'
  if (/player_action_hp|harsh/i.test(raw)) return 'player_harsh'
  if (/player_action|action_points|调用机会/i.test(raw)) return 'player_action'
  if (/player_hp|heal_player/i.test(raw)) return 'player_hp'
  if (/hp|血/i.test(raw)) return 'hp'
  return 'attack'
}

export function transformCustomer(customer: CustomerApiItem): EmployerTrait {
  const typeTriggerRate = normalizeRate(customer.selectionWeight) ?? 0.4
  const effectTriggerRate = normalizeRate(customer.triggerChance) ?? typeTriggerRate
  return {
    id: String(customer.customerTypeId ?? customer.customerCode ?? ''),
    name: customer.customerName ?? '顾客',
    description: customer.description ?? '',
    helpChance: typeTriggerRate,
    helpMin: Math.abs(customer.effectValue ?? 0),
    helpMax: Math.abs(customer.effectValue ?? 0),
    hinderMin: Math.abs(customer.effectValue ?? 0),
    hinderMax: Math.abs(customer.effectValue ?? 0),
    effectType: normalizeEffectType(customer),
    effectValue: customer.effectValue ?? 0,
    typeTriggerRate,
    effectTriggerRate,
    imageUrl: customer.imageUrl ?? null,
    bullyName: customer.bullyName ?? null,
    bullyDescription: customer.bullyDescription ?? null,
    bullySkillSummary: customer.bullySkillSummary ?? null,
    bullySkillChance: customer.bullySkillChance == null ? null : normalizeRate(customer.bullySkillChance),
  }
}

export async function getCurrentCustomer(): Promise<EmployerTrait> {
  return apiCall<CustomerApiItem>('/customers/current').then(transformCustomer)
}

export async function getCustomers(): Promise<EmployerTrait[]> {
  return apiCall<CustomerApiItem[]>('/customers').then((customers) => customers.map(transformCustomer))
}

export async function getCustomerCatalog(): Promise<CustomerApiItem[]> {
  return apiCall('/customers')
}

export interface DailyPortraitItem extends CustomerApiItem {
  portraitId?: number | string
  bizDate?: string
}

export async function listDailyPortraits(): Promise<DailyPortraitItem[]> {
  return apiCall('/customers/daily')
}

export async function createDailyPortrait(customerTypeId: number, file: File): Promise<DailyPortraitItem> {
  const form = new FormData()
  form.append('customerTypeId', String(customerTypeId))
  form.append('file', file)
  return apiCall('/customers/daily', { method: 'POST', body: form, timeoutMs: 30000 })
}

export async function deleteDailyPortrait(portraitId: number | string): Promise<void> {
  await apiCall(`/customers/daily/${portraitId}`, { method: 'DELETE' })
}

export async function getCustomerCatalogRaw(): Promise<{ code?: number; message?: string; data?: CustomerApiItem[]; success?: boolean }> {
  return apiCall('/customers')
}

// ---------- 游戏结算 ----------
export interface GameResultPayload {
  totalDamage: number
  player1Stamina: number
  player2Stamina: number
  rounds: number
  isVictory: boolean
}

export interface GameResultResponse {
  pointsEarned: number
}

export async function submitGameResult(payload: GameResultPayload): Promise<GameResultResponse> {
  return apiCall('/game/result', { method: 'POST', body: payload })
}
