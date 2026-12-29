import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

// 独立后台：部署在独立二级域名根路径（base '/'），开发端口 5175，不与用户站 5173 冲突
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const proxy = {
    '/api': { target: env.VITE_API_PROXY_TARGET || 'http://localhost:8080', changeOrigin: true },
  }
  return {
    base: '/',
    plugins: [
      vue(),
      // Element Plus 按需引入：模板中的组件与 ElMessage 等 API 自动导入，并附带对应样式
      AutoImport({ resolvers: [ElementPlusResolver()], dts: 'src/auto-imports.d.ts' }),
      Components({ resolvers: [ElementPlusResolver()], dts: 'src/components.d.ts' }),
    ],
    resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
    server: { port: 5175, strictPort: true, host: true, proxy },
    preview: { port: 4175, strictPort: true, proxy },
  }
})
