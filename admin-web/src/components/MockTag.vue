<script setup lang="ts">
import { ADMIN_MOCK_ENABLED, MOCK_LABEL } from '@/api/mockFlag'
withDefaults(defineProps<{ text?: string }>(), { text: '' })
</script>

<template>
  <el-tag v-if="ADMIN_MOCK_ENABLED" type="warning" effect="plain" size="small" class="mock-tag">{{ text || MOCK_LABEL }}</el-tag>
</template>

<style scoped>
.mock-tag { vertical-align: middle; }
</style>
