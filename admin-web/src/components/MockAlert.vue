<script setup lang="ts">
import { ADMIN_MOCK_ENABLED } from '@/api/mockFlag'
withDefaults(defineProps<{ scope?: string }>(), { scope: '本页数据' })
</script>

<template>
  <el-alert v-if="ADMIN_MOCK_ENABLED" type="warning" show-icon :closable="false" class="mock-alert"
    :title="'接口未就绪（mock）：' + scope + '来自前端本地模拟数据，仅用于界面联调，不代表真实数据。'" />
</template>

<style scoped>
.mock-alert { margin-bottom: 16px; }
</style>
