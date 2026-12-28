import { nextTick, onBeforeUnmount, watch, type Ref } from 'vue'

/** Focus management, Escape handling and scroll lock for dialogs and sheets. */
export function useOverlay(open: Ref<boolean>, panel: Ref<HTMLElement | undefined>, close: () => void) {
  let previous: HTMLElement | null = null

  function onKey(e: KeyboardEvent) {
    if (e.key === 'Escape') {
      e.stopPropagation()
      close()
      return
    }
    if (e.key !== 'Tab' || !panel.value) return
    const items = [...panel.value.querySelectorAll<HTMLElement>('button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea, [tabindex]:not([tabindex="-1"])')]
    if (!items.length) return
    const first = items[0]
    const last = items[items.length - 1]
    if (e.shiftKey && document.activeElement === first) {
      e.preventDefault()
      last.focus()
    } else if (!e.shiftKey && document.activeElement === last) {
      e.preventDefault()
      first.focus()
    }
  }

  function release() {
    document.removeEventListener('keydown', onKey)
    document.body.style.overflow = ''
    previous?.focus?.()
    previous = null
  }

  watch(open, async (v) => {
    if (v) {
      previous = document.activeElement as HTMLElement | null
      document.addEventListener('keydown', onKey)
      document.body.style.overflow = 'hidden'
      await nextTick()
      panel.value?.focus()
    } else release()
  }, { immediate: true })

  onBeforeUnmount(() => {
    if (open.value) release()
  })
}
