/**
 * Draw a rounded rectangle path on the given 2D context.
 */
export function drawRoundedRect(ctx, x, y, w, h, r) {
  const rad = Math.min(r, w / 2, h / 2)
  ctx.beginPath()
  ctx.moveTo(x + rad, y)
  ctx.arcTo(x + w, y, x + w, y + h, rad)
  ctx.arcTo(x + w, y + h, x, y + h, rad)
  ctx.arcTo(x, y + h, x, y, rad)
  ctx.arcTo(x, y, x + w, y, rad)
  ctx.closePath()
}

/**
 * Draw a rectangular block (piece or obstacle) with optional unit grid lines.
 */
export function drawBlockRect(ctx, x, y, wCells, hCells, cellSize, color, alpha = 1, showUnitGrid = true) {
  const w = wCells * cellSize
  const h = hCells * cellSize
  const inset = Math.max(1.2, cellSize * 0.04)
  const rx = x + inset
  const ry = y + inset
  const rw = w - inset * 2
  const rh = h - inset * 2
  const rad = Math.max(3, cellSize * 0.14)

  ctx.save()
  ctx.globalAlpha = alpha
  drawRoundedRect(ctx, rx, ry, rw, rh, rad)
  ctx.fillStyle = color.fill
  ctx.fill()

  if (showUnitGrid && (wCells > 1 || hCells > 1)) {
    ctx.save()
    drawRoundedRect(ctx, rx, ry, rw, rh, rad)
    ctx.clip()
    ctx.strokeStyle = 'rgba(0, 0, 0, 0.25)'
    ctx.lineWidth = Math.max(1, cellSize * 0.03)
    for (let c = 1; c < wCells; c++) {
      const lx = x + c * cellSize
      ctx.beginPath()
      ctx.moveTo(lx, ry)
      ctx.lineTo(lx, ry + rh)
      ctx.stroke()
    }
    for (let r = 1; r < hCells; r++) {
      const ly = y + r * cellSize
      ctx.beginPath()
      ctx.moveTo(rx, ly)
      ctx.lineTo(rx + rw, ly)
      ctx.stroke()
    }
    ctx.restore()
  }

  drawRoundedRect(ctx, rx, ry, rw, rh, rad)
  ctx.strokeStyle = color.border
  ctx.lineWidth = Math.max(1.2, cellSize * 0.04)
  ctx.stroke()
  ctx.restore()
}

/**
 * Render static board background, dashed grid lines, outer frame, and obstacles into a cached canvas.
 * 棋盘尺寸由调用方按关卡配置传入（cols × rows），格子始终为正方形（cell）。
 */
export function drawStaticBoardLayer(ctx, width, height, cell, cols, rows, obstacles, theme) {
  ctx.clearRect(0, 0, width, height)
  ctx.fillStyle = theme.boardBg
  ctx.fillRect(0, 0, width, height)

  ctx.save()
  ctx.strokeStyle = 'rgba(255, 255, 255, 0.28)'
  ctx.lineWidth = 1.5
  ctx.setLineDash([4, 4])
  for (let i = 1; i < cols; i++) {
    const x = i * cell
    ctx.beginPath()
    ctx.moveTo(x, 0)
    ctx.lineTo(x, height)
    ctx.stroke()
  }
  for (let i = 1; i < rows; i++) {
    const y = i * cell
    ctx.beginPath()
    ctx.moveTo(0, y)
    ctx.lineTo(width, y)
    ctx.stroke()
  }
  drawRoundedRect(ctx, 0.75, 0.75, width - 1.5, height - 1.5, 9.5)
  ctx.stroke()
  ctx.restore()

  const obsColor = { fill: theme.obsFill, border: theme.obsBorder }
  for (const obs of obstacles) {
    drawBlockRect(ctx, obs.c * cell, obs.r * cell, obs.w, obs.h, cell, obsColor, 1, true)
  }
}

/**
 * Render the live board using the cached static layer plus placed pieces and drag preview.
 */
export function drawDynamicBoardLayer(ctx, staticCanvas, width, height, cell, pieces, drag) {
  ctx.clearRect(0, 0, width, height)
  if (staticCanvas) {
    ctx.drawImage(staticCanvas, 0, 0, width, height)
  }

  const draggedId = drag && drag.isDragging ? drag.piece.id : null
  for (const p of pieces) {
    if (!p.placed || p.id === draggedId) continue
    drawBlockRect(ctx, p.boardC * cell, p.boardR * cell, p.w, p.h, cell, p.color, 1, true)
  }

  if (drag && drag.isDragging && drag.hoverR !== null && drag.hoverC !== null) {
    const p = drag.piece
    if (drag.valid) {
      drawBlockRect(ctx, drag.hoverC * cell, drag.hoverR * cell, p.w, p.h, cell, p.color, 0.42, true)
    } else {
      const x = drag.hoverC * cell + 2
      const y = drag.hoverR * cell + 2
      const w = p.w * cell - 4
      const h = p.h * cell - 4
      drawRoundedRect(ctx, x, y, w, h, 6)
      ctx.fillStyle = 'rgba(239, 68, 68, 0.25)'
      ctx.fill()
      ctx.strokeStyle = 'rgba(239, 68, 68, 0.8)'
      ctx.lineWidth = 2
      ctx.stroke()
    }
  }
}

/**
 * Render a single tray piece thumbnail canvas.
 */
export function drawThumbPiece(canvas, dpr, piece, isDragged) {
  if (!canvas) return
  const ctx = canvas.getContext('2d')
  const cssW = canvas.width / dpr
  const cssH = canvas.height / dpr
  ctx.clearRect(0, 0, cssW, cssH)

  if (isDragged) return

  const padX = 6
  const topPad = 18
  const bottomPad = 4
  const availW = Math.max(24, cssW - padX * 2)
  const availH = Math.max(24, cssH - topPad - bottomPad)
  const unit = Math.min(availW, availH) / 5
  const pw = piece.w * unit
  const ph = piece.h * unit
  const ox = (cssW - pw) / 2
  const oy = topPad + (availH - ph) / 2

  drawBlockRect(ctx, ox, oy, piece.w, piece.h, unit, piece.color, 1, true)
}
