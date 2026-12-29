<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { menuRoutes } from '@/router'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const menus = computed(() => menuRoutes.map((r) => ({ name: String(r.name), title: String(r.meta?.title ?? r.name) })))

async function logout() {
  await auth.logout()
  router.replace({ path: '/login' })
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="210px" class="aside">
      <div class="brand">知微札记<span>管理后台</span></div>
      <el-menu :default-active="String(route.name ?? '')" router class="menu" background-color="#1f1c19" text-color="#cfc6b6" active-text-color="#f6e3bf">
        <el-menu-item v-for="m in menus" :key="m.name" :index="m.name" :route="{ name: m.name }">{{ m.title }}</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <span class="title">{{ route.meta.title }}</span>
        <span class="spacer" />
        <el-tag type="warning" effect="plain">管理员 · {{ auth.user?.nickname || auth.user?.username }}</el-tag>
        <el-button link @click="logout">退出登录</el-button>
      </el-header>
      <el-main class="main">
        <RouterView />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout { min-height: 100%; }
.aside { background: #1f1c19; }
.brand { color: #f6e3bf; font-size: 18px; padding: 18px 20px; letter-spacing: 0.1em; display: flex; flex-direction: column; gap: 4px; }
.brand span { font-size: 12px; color: #a89c88; letter-spacing: 0.2em; }
.menu { border-right: 0; }
.header { display: flex; align-items: center; gap: 12px; background: #fff; border-bottom: 1px solid #e8e2d6; }
.header .title { font-size: 16px; font-weight: 600; }
.spacer { flex: 1; }
.main { padding: 20px; }
@media (max-width: 768px) {
  .aside { width: 120px !important; }
  .brand { padding: 14px 10px; font-size: 15px; }
}
</style>
