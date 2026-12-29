import { ref } from 'vue'

export interface Toast {
  id: number
  text: string
  kind: 'info' | 'success' | 'error'
}

const toasts = ref<Toast[]>([])
let seq = 0

export function toast(text: string, kind: Toast['kind'] = 'info', duration = kind === 'error' ? 4200 : 2600): void {
  const id = ++seq
  toasts.value = [...toasts.value.slice(-3), { id, text, kind }]
  window.setTimeout(() => {
    toasts.value = toasts.value.filter((t) => t.id !== id)
  }, duration)
}

export function useToast() {
  return { toasts, toast }
}
