<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  GIFT_CODE_STATUS_NAMES,
  GIFT_CODE_TYPE_NAMES,
  giftCodeApi,
  type GiftCode,
  type GiftCodeRedemption,
  type GiftCodeStatus,
  type GiftCodeType,
} from '@/api/giftCodes'

const SIZE = 20
const errText = (e: unknown) => (e instanceof Error ? e.message : '请求失败')
const fmtTime = (s: string | null | undefined) => (s ? s.replace('T', ' ').slice(0, 16) : '—')

const keyword = ref('')
const typeFilter = ref<'' | GiftCodeType>('')
const statusFilter = ref<'' | GiftCodeStatus>('')
const page = ref(0)
const list = ref<GiftCode[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await giftCodeApi.list({ keyword: keyword.value.trim() || undefined, type: typeFilter.value, status: statusFilter.value, page: page.value, size: SIZE })
    list.value = res.list
    total.value = res.total
    if (!res.list.length && page.value > 0) {
      page.value -= 1
      return load()
    }
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}
function search() {
  page.value = 0
  load()
}
watch([typeFilter, statusFilter], search)
const current = computed({
  get: () => page.value + 1,
  set: (p: number) => {
    page.value = Math.max(0, p - 1)
    load()
  },
})

const statusType = (s: GiftCodeStatus) => (s === 'ACTIVE' ? 'success' : s === 'DISABLED' ? 'info' : s === 'EXPIRED' ? 'warning' : 'danger')

/* 创建 */
const createOpen = ref(false)
const creating = ref(false)
const form = reactive({
  type: 'UNIVERSAL' as GiftCodeType,
  code: '',
  grantQuota: 10,
  maxRedemptions: 50,
  unlimited: true,
  quantity: 1,
  range: null as [string, string] | null,
  remark: '',
})
const created = ref<GiftCode[]>([])

function openCreate() {
  Object.assign(form, { type: 'UNIVERSAL', code: '', grantQuota: 10, maxRedemptions: 50, unlimited: true, quantity: 1, range: null, remark: '' })
  created.value = []
  createOpen.value = true
}

async function submitCreate() {
  if (!Number.isInteger(form.grantQuota) || form.grantQuota <= 0) {
    ElMessage.error('赠送次数须为正整数')
    return
  }
  if (form.type === 'MULTI' && (!Number.isInteger(form.maxRedemptions) || form.maxRedemptions <= 0)) {
    ElMessage.error('多次码须填写可用总次数（正整数）')
    return
  }
  if (form.type === 'UNIVERSAL' && !form.unlimited && (!Number.isInteger(form.maxRedemptions) || form.maxRedemptions <= 0)) {
    ElMessage.error('可用总次数须为正整数，或选择不限')
    return
  }
  if (form.code && !/^[A-Za-z0-9_-]{8,32}$/.test(form.code.trim())) {
    ElMessage.error('自定义码须为 8–32 位字母、数字、下划线或短横线')
    return
  }
  if (form.range && form.range[0] > form.range[1]) {
    ElMessage.error('有效期开始时间不能晚于结束时间')
    return
  }
  const maxRedemptions = form.type === 'SINGLE' ? 1 : form.type === 'UNIVERSAL' && form.unlimited ? null : form.maxRedemptions
  creating.value = true
  try {
    created.value = await giftCodeApi.create({
      type: form.type,
      code: form.code.trim() || undefined,
      grantQuota: form.grantQuota,
      maxRedemptions,
      validFrom: form.range ? form.range[0] : null,
      validTo: form.range ? form.range[1] : null,
      remark: form.remark.trim(),
      quantity: form.code.trim() ? 1 : form.quantity,
    })
    ElMessage.success('已创建 ' + created.value.length + ' 个礼品码')
    await load()
  } catch (e) {
    if (e instanceof Error && !(e as { code?: number }).code) ElMessage.error(e.message)
  } finally {
    creating.value = false
  }
}

async function copyCode(code: string) {
  try {
    await navigator.clipboard.writeText(code)
    ElMessage.success('已复制礼品码 ' + code)
  } catch {
    ElMessage.error('复制失败，请手动复制')
  }
}

async function copyCreated() {
  try {
    await navigator.clipboard.writeText(created.value.map((c) => c.code).join('\n'))
    ElMessage.success('已复制')
  } catch {
    ElMessage.error('复制失败，请手动复制')
  }
}

/* 停用：二次确认 */
async function disable(row: GiftCode) {
  try {
    await ElMessageBox.confirm('确定停用礼品码「' + row.code + '」吗？停用后用户将无法再兑换，已兑换的次数不受影响。', '停用礼品码', {
      type: 'warning',
      confirmButtonText: '确认停用',
      cancelButtonText: '取消',
      confirmButtonClass: 'el-button--danger',
    })
  } catch {
    return
  }
  try {
    await giftCodeApi.disable(row.id)
    ElMessage.success('已停用')
    await load()
  } catch {
    /* 已提示 */
  }
}

/* 兑换记录 */
const redeemTarget = ref<GiftCode | null>(null)
const redeemList = ref<GiftCodeRedemption[]>([])
const redeemTotal = ref(0)
const redeemPage = ref(0)
const redeemLoading = ref(false)
async function loadRedemptions() {
  if (!redeemTarget.value) return
  redeemLoading.value = true
  try {
    const res = await giftCodeApi.redemptions(redeemTarget.value.id, { page: redeemPage.value, size: SIZE })
    redeemList.value = res.list
    redeemTotal.value = res.total
  } catch {
    /* 已提示 */
  } finally {
    redeemLoading.value = false
  }
}
function openRedemptions(row: GiftCode) {
  redeemTarget.value = row
  redeemPage.value = 0
  redeemList.value = []
  loadRedemptions()
}
const redeemCurrent = computed({
  get: () => redeemPage.value + 1,
  set: (p: number) => {
    redeemPage.value = Math.max(0, p - 1)
    loadRedemptions()
  },
})

onMounted(load)
</script>

<template>
  <div>
    <el-card shadow="never" class="filters">
      <el-form inline @submit.prevent="search">
        <el-form-item><el-input v-model="keyword" clearable placeholder="搜索礼品码 / 备注" style="width: 220px" /></el-form-item>
        <el-form-item>
          <el-select v-model="typeFilter" placeholder="类型" style="width: 130px">
            <el-option label="全部类型" value="" />
            <el-option v-for="(name, key) in GIFT_CODE_TYPE_NAMES" :key="key" :label="name" :value="key" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-select v-model="statusFilter" placeholder="状态" style="width: 130px">
            <el-option label="全部状态" value="" />
            <el-option v-for="(name, key) in GIFT_CODE_STATUS_NAMES" :key="key" :label="name" :value="key" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" native-type="submit">搜索</el-button></el-form-item>
        <el-form-item><el-button type="success" :icon="Plus" @click="openCreate">创建礼品码</el-button></el-form-item>
      </el-form>
    </el-card>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mt" />

    <el-card shadow="never" class="mt">
      <el-table v-loading="loading" :data="list" row-key="id" stripe empty-text="没有符合条件的礼品码">
        <el-table-column label="礼品码" min-width="260">
          <template #default="{ row }">
            <span class="gift-code">{{ row.code }}</span>
            <el-button size="small" link type="primary" class="copy-btn" @click="copyCode(row.code)">复制</el-button>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="90"><template #default="{ row }"><el-tag size="small">{{ GIFT_CODE_TYPE_NAMES[row.type as GiftCodeType] }}</el-tag></template></el-table-column>
        <el-table-column prop="grantQuota" label="赠送次数" width="90" />
        <el-table-column label="已兑 / 总次数" width="120"><template #default="{ row }">{{ row.redeemedCount }} / {{ row.maxRedemptions == null ? '不限' : row.maxRedemptions }}</template></el-table-column>
        <el-table-column label="有效期" min-width="220"><template #default="{ row }">{{ row.validFrom || row.validTo ? fmtTime(row.validFrom) + ' ~ ' + fmtTime(row.validTo) : '长期有效' }}</template></el-table-column>
        <el-table-column label="状态" width="90"><template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ GIFT_CODE_STATUS_NAMES[row.status as GiftCodeStatus] }}</el-tag></template></el-table-column>
        <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
        <el-table-column label="创建时间" width="150"><template #default="{ row }">{{ fmtTime(row.createdAt) }}</template></el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openRedemptions(row as GiftCode)">兑换记录</el-button>
            <el-button size="small" type="danger" plain :disabled="row.status === 'DISABLED'" @click="disable(row as GiftCode)">停用</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="total > 0" class="pager">
        <el-pagination v-model:current-page="current" :page-size="SIZE" :total="total" layout="total, prev, pager, next" background />
      </div>
    </el-card>

    <!-- 创建 -->
    <el-dialog v-model="createOpen" title="创建礼品码" width="560px">
      <template v-if="!created.length">
        <el-form label-width="110px" @submit.prevent="submitCreate">
          <el-form-item label="类型">
            <el-radio-group v-model="form.type">
              <el-radio-button value="UNIVERSAL">通用</el-radio-button>
              <el-radio-button value="SINGLE">一次性</el-radio-button>
              <el-radio-button value="MULTI">多次</el-radio-button>
            </el-radio-group>
            <div class="muted small tip">
              {{ form.type === 'UNIVERSAL' ? '通用码：多人可兑换，每人限一次，可设置总次数上限或不限。' : form.type === 'SINGLE' ? '一次性码：总共只能被兑换一次。' : '多次码：限定可兑换总次数，每人限一次。' }}
            </div>
          </el-form-item>
          <el-form-item label="赠送次数" required>
            <el-input-number v-model="form.grantQuota" :min="1" :max="100000" :precision="0" />
          </el-form-item>
          <el-form-item v-if="form.type === 'MULTI'" label="可用总次数" required>
            <el-input-number v-model="form.maxRedemptions" :min="1" :max="1000000" :precision="0" />
          </el-form-item>
          <el-form-item v-if="form.type === 'UNIVERSAL'" label="可用总次数">
            <el-switch v-model="form.unlimited" active-text="不限" inactive-text="限定" inline-prompt />
            <el-input-number v-if="!form.unlimited" v-model="form.maxRedemptions" :min="1" :max="1000000" :precision="0" class="ml" />
          </el-form-item>
          <el-form-item label="有效期">
            <el-date-picker v-model="form.range" type="datetimerange" value-format="YYYY-MM-DDTHH:mm:ssZ" start-placeholder="开始时间" end-placeholder="结束时间" />
            <div class="muted small tip">留空表示长期有效</div>
          </el-form-item>
          <el-form-item label="自定义码">
            <el-input v-model="form.code" maxlength="32" placeholder="8–32 位，留空则自动生成" style="width: 240px" />
          </el-form-item>
          <el-form-item v-if="!form.code.trim()" label="生成数量">
            <el-input-number v-model="form.quantity" :min="1" :max="500" :precision="0" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.remark" maxlength="200" placeholder="例如：社群活动" />
          </el-form-item>
        </el-form>
      </template>
      <template v-else>
        <el-result icon="success" :title="'已创建 ' + created.length + ' 个礼品码'" />
        <el-input type="textarea" :rows="Math.min(8, created.length + 1)" readonly :model-value="created.map((c) => c.code).join('\n')" />
      </template>
      <template #footer>
        <template v-if="!created.length">
          <el-button @click="createOpen = false">取消</el-button>
          <el-button type="primary" :loading="creating" @click="submitCreate">创建</el-button>
        </template>
        <template v-else>
          <el-button @click="copyCreated">复制全部</el-button>
          <el-button type="primary" @click="createOpen = false">完成</el-button>
        </template>
      </template>
    </el-dialog>

    <!-- 兑换记录 -->
    <el-dialog :model-value="!!redeemTarget" :title="'兑换记录 · ' + (redeemTarget?.code ?? '')" width="680px" @close="redeemTarget = null">
      <el-table v-loading="redeemLoading" :data="redeemList" size="small" stripe empty-text="暂无兑换记录">
        <el-table-column prop="userId" label="用户 ID" width="90" />
        <el-table-column prop="username" label="账号" min-width="120" />
        <el-table-column prop="nickname" label="昵称" min-width="110" />
        <el-table-column prop="grantQuota" label="赠送次数" width="90" />
        <el-table-column label="兑换时间" width="150"><template #default="{ row }">{{ fmtTime(row.redeemedAt) }}</template></el-table-column>
      </el-table>
      <div v-if="redeemTotal > 0" class="pager">
        <el-pagination v-model:current-page="redeemCurrent" :page-size="SIZE" :total="redeemTotal" layout="total, prev, pager, next" background />
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.filters :deep(.el-form-item) { margin-bottom: 0; }
.mt { margin-top: 16px; }
.ml { margin-left: 10px; }
.tip { width: 100%; line-height: 1.6; }
.gift-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, 'Liberation Mono', monospace;
  white-space: nowrap;
  letter-spacing: 0.5px;
}
.copy-btn { margin-left: 8px; }
</style>
