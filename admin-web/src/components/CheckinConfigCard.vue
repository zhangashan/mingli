<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ApiError } from '@/api/http'
import { CHECKIN_REWARD_MAX, DEFAULT_CHECKIN_CONFIG, checkinConfigApi, type CheckinConfig } from '@/api/checkinConfig'

const cfg = reactive<CheckinConfig>({ ...DEFAULT_CHECKIN_CONFIG })
const loading = ref(false)
const saving = ref(false)
const error = ref('')
/** 后端尚未提供签到配置接口（404） */
const unavailable = ref(false)

const isMissing = (e: unknown) => e instanceof ApiError && (e.status === 404 || e.code === 40401)

async function load() {
  loading.value = true
  error.value = ''
  try {
    Object.assign(cfg, await checkinConfigApi.get())
    unavailable.value = false
  } catch (e) {
    if (isMissing(e)) {
      unavailable.value = true
      Object.assign(cfg, DEFAULT_CHECKIN_CONFIG)
    } else {
      error.value = e instanceof Error ? e.message : '请求失败'
    }
  } finally {
    loading.value = false
  }
}

async function save() {
  if (!Number.isInteger(cfg.checkinReward) || cfg.checkinReward < 0 || cfg.checkinReward > CHECKIN_REWARD_MAX) {
    ElMessage.error('每日签到奖励次数须为 0–' + CHECKIN_REWARD_MAX + ' 的整数')
    return
  }
  saving.value = true
  try {
    Object.assign(cfg, await checkinConfigApi.save({ checkinEnabled: cfg.checkinEnabled, checkinReward: cfg.checkinReward }))
    ElMessage.success('签到配置已保存')
  } catch (e) {
    if (isMissing(e)) unavailable.value = true
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <el-card shadow="never" class="mt" v-loading="loading">
    <template #header>
      <div class="card-head">
        <b>签到配置</b>
        <el-tag v-if="unavailable" type="warning" size="small">需留存功能后端合并后生效</el-tag>
      </div>
    </template>
    <el-alert v-if="unavailable" type="info" show-icon :closable="false" class="mb" title="需留存功能后端合并后生效：当前后端尚未提供签到配置接口，以下为默认值，暂不能保存。" />
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb" />
    <el-form label-width="160px" label-position="left" :disabled="unavailable" @submit.prevent="save" style="max-width: 640px">
      <el-form-item label="签到功能">
        <el-switch v-model="cfg.checkinEnabled" inline-prompt active-text="开" inactive-text="关" :disabled="unavailable" aria-label="签到功能开关" />
        <span class="muted small ml">关闭后用户不能签到，默认开启</span>
      </el-form-item>
      <el-form-item label="每日签到奖励次数">
        <el-input-number v-model="cfg.checkinReward" :min="0" :max="CHECKIN_REWARD_MAX" :precision="0" :disabled="unavailable" />
        <span class="muted small ml">每天签到奖励的测算次数，默认 1，范围 0–1000</span>
      </el-form-item>
      <el-form-item>
        <el-button :disabled="unavailable || saving" @click="load">重新读取</el-button>
        <el-button type="primary" native-type="submit" :loading="saving" :disabled="unavailable">保存签到配置</el-button>
      </el-form-item>
    </el-form>
  </el-card>
</template>
