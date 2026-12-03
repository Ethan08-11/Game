<template>
  <main class="customer-page" :class="{ 'is-en': lang === 'en' }" :style="{ '--hall-bg': bgImage ? `url(${bgImage})` : '' }">
    <BackButton to="/game-hall" :text="t('返回大厅')" />

    <section class="customer-card pick-panel" :style="{ '--panel-bg': `url(${panelBg})` }">
      <div class="card-title" :style="{ backgroundImage: `url(${titleBanner})` }">{{ t('今日顾客') }}</div>
      <p class="hint">{{ t('当天生成的形象只保留到今天结束。') }}</p>

      <form class="prep-form" @submit.prevent="generate">
        <label>
          <span>{{ t('顾客效果') }}</span>
          <select v-model="customerTypeId" required>
            <option value="">{{ t('请选择顾客效果') }}</option>
            <option v-for="customer in catalog" :key="customer.customerTypeId" :value="String(customer.customerTypeId)">
              {{ shown(customer).name }}
            </option>
          </select>
        </label>
        <label>
          <span>{{ t('上传正面照') }}</span>
          <input type="file" accept="image/jpeg,image/png,.jpg,.jpeg,.png" @change="onFile" />
        </label>
        <button type="submit" class="primary-btn" :disabled="generating" :style="{ backgroundImage: `url(${titleBanner})` }">
          {{ generating ? t('生成中...') : t('生成形象') }}
        </button>
        <button v-if="portraits.length" type="button" class="primary-btn" :style="{ backgroundImage: `url(${titleBanner})` }" @click="router.push('/customer-current')">
          {{ t('去选择本局顾客') }}
        </button>
      </form>

      <div v-if="ready" class="pick-grid">
        <article v-for="item in portraits" :key="item.portraitId" class="pick-item">
          <img :src="getImageUrl(item.imageUrl) || ''" :alt="t('顾客形象')" />
          <strong>{{ shown(item).name }}</strong>
          <span><em>{{ t('效果触发概率') }}</em><b>{{ formatRate(item.triggerChance) }}</b></span>
          <span><em>{{ t('效果类型') }}</em><b>{{ t(effectLabel(item.effectType)) }}</b></span>
          <button type="button" class="remove" @click="remove(item)">{{ t('删除') }}</button>
        </article>
      </div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/user'
import {
  createDailyPortrait,
  deleteDailyPortrait,
  getCustomerCatalog,
  listDailyPortraits,
  type CustomerApiItem,
  type DailyPortraitItem,
} from '@/api'
import BackButton from '@/components/BackButton.vue'
import bg1 from '@/assets/hall-bg.webp'
import bg2 from '@/assets/hall-bg2.webp'
import panelBg from '@/assets/customer-panel-bg.webp'
import titleBanner from '@/assets/title-banner.webp'
import { getImageUrl } from '@/utils/imageUrl'
import { customerEffectSummary } from '@/utils/customerEffectText'
import { lang, t } from '@/i18n'
import { localizeCustomer } from '@/i18n/catalog'

const router = useRouter()
const user = useUserStore()
const hour = new Date().getHours()
const bgImage = hour >= 6 && hour < 18 ? bg2 : bg1
const catalog = ref<CustomerApiItem[]>([])
const portraits = ref<DailyPortraitItem[]>([])
const customerTypeId = ref('')
const photo = ref<File | null>(null)
const generating = ref(false)
const ready = ref(false)

function shown(customer: CustomerApiItem) {
  return localizeCustomer({
    code: customer.customerCode,
    name: customer.customerName,
    description: customer.description,
  })
}

function formatRate(value?: number) {
  if (value == null) return t('后端未配置')
  return `${Math.round((value > 1 ? value / 100 : value) * 100)}%`
}

function effectLabel(effectType?: string) {
  const summary = customerEffectSummary({ id: '', name: '', effectType })
  if (summary) return summary
  const map: Record<string, string> = {
    bully_attack_down: '霸凌者攻击降低',
    bully_hp_up: '霸凌者血量提升',
    bully_attack_up: '霸凌者攻击提升',
    player_hp_up: '我方血值恢复',
    player_action_up: '一名玩家调用机会增加',
    player_draw: '两名玩家抽牌',
    player_discard: '一名玩家弃牌',
    player_shield_next: '下回合两人获得护盾',
    dual_jujube: '好坏两面',
    dual_phone: '好坏两面',
    player_action_hp_down: '一名玩家调用机会减少并失血',
    bully_defense_up: '霸凌者防御提升',
  }
  return map[effectType || ''] || effectType || '未知'
}

function onFile(event: Event) {
  const input = event.target as HTMLInputElement
  photo.value = input.files?.[0] ?? null
}

async function load() {
  const [types, today] = await Promise.all([getCustomerCatalog(), listDailyPortraits()])
  catalog.value = types
  portraits.value = today
  ready.value = true
}

async function generate() {
  if (!customerTypeId.value) {
    ElMessage.warning(t('请选择顾客效果'))
    return
  }
  if (!photo.value) {
    ElMessage.warning(t('请上传 jpg 或 png 照片'))
    return
  }
  generating.value = true
  try {
    await createDailyPortrait(Number(customerTypeId.value), photo.value)
    photo.value = null
    ElMessage.success(t('今日形象已生成'))
    portraits.value = await listDailyPortraits()
  } catch (error: any) {
    ElMessage.error(error?.message || t('顾客形象生成失败'))
  } finally {
    generating.value = false
  }
}

async function remove(item: DailyPortraitItem) {
  if (item.portraitId == null) return
  try {
    await ElMessageBox.confirm(t('删除这个今日形象？'), t('今日顾客'), { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteDailyPortrait(item.portraitId)
    portraits.value = portraits.value.filter(row => row.portraitId !== item.portraitId)
  } catch (error: any) {
    ElMessage.error(error?.message || t('这个形象正在使用，先打完再删'))
  }
}

onMounted(async () => {
  await user.loadMe()
  if (user.audience !== 'PUBLIC' || !user.portraitCreator) {
    await router.replace('/game-hall')
    return
  }
  try {
    await load()
  } catch (error: any) {
    ElMessage.error(error?.message || t('请求失败'))
    ready.value = true
  }
})
</script>

<style scoped>
.customer-page {
  height: 100%;
  min-height: 0;
  display: flex;
  justify-content: center;
  align-items: center;
  overflow: hidden;
  padding: 64px 32px;
  box-sizing: border-box;
  position: relative;
}
.customer-page::before {
  content: '';
  position: fixed;
  inset: -20px;
  background: var(--hall-bg) center/cover no-repeat;
  filter: blur(6px);
  z-index: 0;
}
.customer-card {
  position: relative;
  z-index: 1;
  width: min(92%, 1080px);
  padding: 56px 28px 24px;
}
.customer-card::before {
  content: '';
  position: absolute;
  inset: -18px -3%;
  background: var(--panel-bg) center/100% 100% no-repeat;
  z-index: -1;
}
.card-title {
  position: absolute;
  left: 50%;
  top: -24px;
  transform: translateX(-50%);
  width: 260px;
  height: 60px;
  background-size: contain;
  background-position: center;
  background-repeat: no-repeat;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  font-weight: 700;
  color: #4a3520;
}
.customer-page.is-en .card-title { font-size: 16px; }
.hint {
  margin: 0 0 12px;
  text-align: center;
  color: #5c3d2e;
}
.prep-form {
  display: grid;
  grid-template-columns: 1.2fr 1.4fr auto;
  gap: 12px;
  align-items: end;
  margin-bottom: 14px;
}
.prep-form label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: #4a2c1a;
  font-size: 14px;
}
.prep-form select,
.prep-form input {
  min-height: 36px;
  border: 1px solid #c4a574;
  border-radius: 8px;
  background: rgba(255, 248, 230, 0.9);
  color: #3a1f0d;
}
.primary-btn {
  min-width: 160px;
  height: 52px;
  border: none;
  background-color: transparent;
  background-size: 100% 100%;
  color: #4a3520;
  font-weight: 700;
  cursor: pointer;
}
.primary-btn:disabled { opacity: 0.55; cursor: default; }
.pick-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  max-height: min(46vh, 420px);
  overflow: auto;
}
.pick-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px;
  border-radius: 10px;
  background: rgba(255, 248, 230, 0.72);
  color: #3a1f0d;
}
.pick-item img {
  width: 100%;
  height: 120px;
  object-fit: contain;
}
.pick-item strong { text-align: center; }
.pick-item span {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
}
.pick-item em { font-style: normal; color: #5c3d2e; }
.remove {
  border: none;
  background: transparent;
  color: #8a3b2a;
  cursor: pointer;
  font-weight: 700;
}
@media (max-width: 800px) {
  .prep-form { grid-template-columns: 1fr; }
  .pick-grid { grid-template-columns: 1fr; }
}
</style>
