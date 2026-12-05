import { ref } from 'vue'

export function useWaterDrag(onReleaseOnTarget) {
  const draggingId = ref(null)
  const targetId = ref(null)

  function setHoverTarget(id) {
    targetId.value = id
  }

  function finishDrag(srcId) {
    const hit = targetId.value
    draggingId.value = null
    targetId.value = null
    if (hit && hit !== srcId && typeof onReleaseOnTarget === 'function') {
      onReleaseOnTarget(srcId, hit)
    }
  }

  return { draggingId, targetId, setHoverTarget, finishDrag }
}
