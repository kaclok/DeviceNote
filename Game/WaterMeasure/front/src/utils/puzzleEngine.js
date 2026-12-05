function calcBfsParSteps(capA, capB, goal) {
  if (capA === goal || capB === goal) return 1
  const queue = [{ a: 0, b: 0, steps: 0 }]
  const visited = new Set(['0,0'])
  while (queue.length > 0) {
    const { a, b, steps } = queue.shift()
    const nextStates = [
      [capA, b],
      [a, capB],
      [0, b],
      [a, 0],
      [a - Math.min(a, capB - b), b + Math.min(a, capB - b)],
      [a + Math.min(b, capA - a), b - Math.min(b, capA - a)]
    ]
    for (const [na, nb] of nextStates) {
      if (na === goal || nb === goal) return steps + 1
      const key = na + ',' + nb
      if (!visited.has(key)) {
        visited.add(key)
        queue.push({ a: na, b: nb, steps: steps + 1 })
      }
    }
  }
  return 6
}

export function findShortestMoves(startA, startB, capacityA, capacityB, goal) {
  if (startA === goal || startB === goal) return []
  const queue = [{ a: startA, b: startB, path: [] }]
  const visited = new Set([startA + ',' + startB])
  while (queue.length > 0) {
    const { a, b, path } = queue.shift()
    const moves = [
      { na: capacityA, nb: b, action: ['W', 'A'] },
      { na: a, nb: capacityB, action: ['W', 'B'] },
      { na: 0, nb: b, action: ['A', 'W'] },
      { na: a, nb: 0, action: ['B', 'W'] },
      { na: a - Math.min(a, capacityB - b), nb: b + Math.min(a, capacityB - b), action: ['A', 'B'] },
      { na: a + Math.min(b, capacityA - a), nb: b - Math.min(b, capacityA - a), action: ['B', 'A'] }
    ]
    for (const m of moves) {
      const key = m.na + ',' + m.nb
      if (!visited.has(key)) {
        const nextPath = [...path, m.action]
        if (m.na === goal || m.nb === goal) return nextPath
        visited.add(key)
        queue.push({ a: m.na, b: m.nb, path: nextPath })
      }
    }
  }
  return null
}

const SEEDS = [
  [5, 3, 4], [8, 5, 4], [7, 4, 5], [9, 4, 6], [10, 7, 8],
  [11, 7, 6], [6, 5, 3], [9, 5, 7], [11, 4, 6], [12, 7, 10],
  [7, 3, 5], [8, 3, 4], [10, 3, 8], [11, 5, 9], [13, 5, 7],
  [9, 7, 6], [11, 8, 5], [13, 7, 10], [12, 5, 9], [14, 9, 8],
  [13, 8, 7], [15, 7, 11], [14, 5, 12], [11, 6, 8], [13, 9, 6],
  [15, 8, 12], [14, 11, 6], [16, 9, 11], [15, 11, 7], [17, 7, 13],
  [16, 11, 8], [17, 9, 12], [18, 7, 13], [17, 12, 9], [19, 8, 13],
  [18, 11, 10], [19, 12, 11], [20, 9, 13], [19, 14, 9], [21, 8, 15],
  [20, 13, 11], [21, 13, 10], [22, 9, 15], [23, 10, 16], [22, 15, 11],
  [23, 14, 12], [24, 11, 17], [25, 12, 16], [23, 16, 11], [25, 14, 17]
]

/**
 * 按 gd.json 的 totalLevels 生成关卡。
 * 超过内置 50 个种子时，按整数倍缩放容量与目标（保持可解性与题量节奏）。
 */
export function generateLevels(total = 50) {
  const count = Math.max(1, Math.floor(Number(total) || 50))
  const levels = []
  for (let i = 0; i < count; i++) {
    const seed = SEEDS[i % SEEDS.length]
    const scale = Math.floor(i / SEEDS.length) + 1
    const capA = seed[0] * scale
    const capB = seed[1] * scale
    const target = seed[2] * scale
    levels.push({
      id: i + 1,
      capA,
      capB,
      target,
      parSteps: calcBfsParSteps(capA, capB, target)
    })
  }
  return levels
}
