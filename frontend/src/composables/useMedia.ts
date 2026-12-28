import { onBeforeUnmount, ref } from 'vue'

export function useMedia(query: string) {
  const mq = window.matchMedia(query)
  const matches = ref(mq.matches)
  const update = (e: MediaQueryListEvent) => (matches.value = e.matches)
  mq.addEventListener('change', update)
  onBeforeUnmount(() => mq.removeEventListener('change', update))
  return matches
}

export const useIsMobile = () => useMedia('(max-width: 860px)')
