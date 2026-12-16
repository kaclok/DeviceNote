import { onBeforeUnmount, onMounted, ref } from 'vue'
import cfg from '@/data/cfg.json'

/**
 * 响应式视口断点检测，用于移动端与电脑端自适应布局
 */
export function useViewport() {
  const breakpoint = cfg.responsive.mobileBreakpoint
  const isMobile = ref(typeof window !== 'undefined' ? window.innerWidth <= breakpoint : false)

  let mediaQuery = null

  function handleChange(event) {
    isMobile.value = event.matches
  }

  onMounted(() => {
    if (typeof window === 'undefined' || !window.matchMedia) return
    mediaQuery = window.matchMedia(`(max-width: ${breakpoint}px)`)
    isMobile.value = mediaQuery.matches
    mediaQuery.addEventListener('change', handleChange)
  })

  onBeforeUnmount(() => {
    mediaQuery?.removeEventListener('change', handleChange)
  })

  return { isMobile }
}
