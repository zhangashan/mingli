import { defineStore } from 'pinia'
import { ref } from 'vue'
import { feedbackApi } from '@/api/feedback'

const POLL_MS = 60000

/** 留言反馈未处理数（侧边栏角标）。每 60 秒轮询一次，页面隐藏时暂停。 */
export const useFeedbackBadgeStore = defineStore('feedbackBadge', () => {
  const newCount = ref(0)
  let timer: number | undefined
  let started = false

  async function refresh() {
    try {
      newCount.value = await feedbackApi.newCount()
    } catch {
      /* 角标刷新失败不打扰用户 */
    }
  }

  function stopTimer() {
    if (timer !== undefined) {
      clearInterval(timer)
      timer = undefined
    }
  }
  function startTimer() {
    stopTimer()
    if (document.visibilityState === 'hidden') return
    timer = window.setInterval(refresh, POLL_MS)
  }
  function onVisibility() {
    if (document.visibilityState === 'hidden') stopTimer()
    else {
      refresh()
      startTimer()
    }
  }

  /** 登录进入后台后启动 */
  function start() {
    if (started) return
    started = true
    document.addEventListener('visibilitychange', onVisibility)
    refresh()
    startTimer()
  }
  /** 退出登录后停止并清零 */
  function stop() {
    started = false
    stopTimer()
    document.removeEventListener('visibilitychange', onVisibility)
    newCount.value = 0
  }

  return { newCount, refresh, start, stop }
})
