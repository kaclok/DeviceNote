import { ref } from 'vue'

export function useWaterDrag(getBodyRect, onDropTarget) {
  const activeId = ref(null)
  const hoverTargetId = ref(null)
  let pointerId = null
  let startX = 0
  let startY = 0
  let activeEl = null

  function detectCollision(srcId) {
    const r1 = getBodyRect(srcId)
    if (!r1) return null
    const c1x = r1.left + r1.width / 2
    const c1y = r1.top + r1.height / 2
    const candidates = ['W', 'A', 'B'].filter((id) => id !== srcId)
    let best = null
    let minDist = Infinity
    for (const tid of candidates) {
      const r2 = getBodyRect(tid)
      if (!r2) continue
      const c2x = r2.left + r2.width / 2
      const c2y = r2.top + r2.height / 2
      const dx = Math.abs(c1x - c2x)
      const dy = Math.abs(c1y - c2y)
      if (dx <= (r1.width + r2.width) * 0.48 && dy <= (r1.height + r2.height) * 0.48) {
        const dist = Math.hypot(dx, dy)
        if (dist < minDist) {
          minDist = dist
          best = tid
        }
      }
    }
    return best
  }

  function onPointerDown(e, id, isLocked) {
    if (isLocked || activeId.value) return
    activeId.value = id
    activeEl = e.currentTarget
    pointerId = e.pointerId
    startX = e.clientX
    startY = e.clientY
    hoverTargetId.value = null
    activeEl.classList.remove('spring-back', 'pouring-pose')
    activeEl.classList.add('dragging')
    try { activeEl.setPointerCapture(e.pointerId) } catch (err) {}
  }

  function onPointerMove(e, isLocked) {
    if (!activeId.value || e.pointerId !== pointerId || isLocked || !activeEl) return
    const dx = e.clientX - startX
    const dy = e.clientY - startY
    const tilt = Math.max(-22, Math.min(22, dx * 0.08))
    activeEl.style.transform = `translate3d(${dx}px, ${dy}px, 0) rotate(${tilt}deg) scale(1.04)`
    hoverTargetId.value = detectCollision(activeId.value)
  }

  function onPointerUp(e, isLocked) {
    if (!activeId.value || e.pointerId !== pointerId) return
    const src = activeId.value
    const el = activeEl
    const hit = detectCollision(src) || hoverTargetId.value
    if (el) {
      try { el.releasePointerCapture(e.pointerId) } catch (err) {}
      el.classList.remove('dragging')
    }
    activeId.value = null
    activeEl = null
    pointerId = null
    hoverTargetId.value = null
    if (!isLocked && hit) {
      onDropTarget(src, hit)
    } else if (el) {
      el.classList.add('spring-back')
      el.style.transform = 'translate3d(0px, 0px, 0) rotate(0deg) scale(1)'
    }
  }

  return { activeId, hoverTargetId, onPointerDown, onPointerMove, onPointerUp }
}
