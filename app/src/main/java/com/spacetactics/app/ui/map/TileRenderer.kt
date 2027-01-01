package com.spacetactics.app.ui.map

import android.graphics.Canvas
import android.graphics.Color
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.ObjectiveKind
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Tile
import com.spacetactics.core.model.TileType
import kotlin.math.max
import com.spacetactics.core.model.GameMap
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.TacticalMapView
import com.spacetactics.app.ui.withAlpha

/** Renderer extrait de [TacticalMapView], sans allocation dans les passes de dessin. */
internal class TileRenderer(private val view: TacticalMapView) {
    internal fun drawTile(canvas: Canvas, x: Int, y: Int, tile: Tile, pal: BiomePalette) {
        with(view) {
            val left = originX + x * cell
            val top = originY + y * cell
            rect.set(left, top, left + cell, top + cell)
            when (tile.type) {
                TileType.VOID -> {
                    fill.color = pal.void
                    canvas.drawRect(rect, fill)
                    return
                }
                TileType.FLOOR, TileType.RUBBLE -> {
                    fill.color = if ((x + y) % 2 == 0) pal.floorA else pal.floorB
                    canvas.drawRect(rect, fill)
                    stroke.color = withAlpha(pal.grid, 60)
                    stroke.strokeWidth = 1f
                    canvas.drawRect(rect, stroke)
                    if ((x * 7 + y * 13) % 11 == 0) {
                        fill.color = withAlpha(pal.accent, 35)
                        val inset = cell * 0.08f
                        canvas.drawRect(left + inset, top + inset, left + cell - inset, top + cell - inset, fill)
                    }
                    if (tile.type == TileType.RUBBLE) drawRubble(canvas, left, top, pal)
                }
                TileType.WALL -> {
                    fill.color = pal.floorB
                    canvas.drawRect(rect, fill)
                    val inset = cell * 0.035f
                    rect2.set(left + inset, top + inset, left + cell - inset, top + cell - inset)
                    fill.color = pal.wallSide
                    canvas.drawRoundRect(rect2, cell * 0.08f, cell * 0.08f, fill)
                    rect2.set(left + inset, top + inset, left + cell - inset, top + cell * 0.32f)
                    fill.color = pal.wallTop
                    canvas.drawRoundRect(rect2, cell * 0.07f, cell * 0.07f, fill)
                    stroke.color = Color.argb(150, 0, 0, 0)
                    stroke.strokeWidth = max(1f, density)
                    canvas.drawRoundRect(rect2, cell * 0.07f, cell * 0.07f, stroke)
                    if (tile.isDestructible) {
                        stroke.color = Color.argb(175, 240, 190, 90)
                        stroke.strokeWidth = max(1.3f, density * 1.1f)
                        val cx = left + cell * 0.66f
                        val cy = top + cell * 0.64f
                        path.reset()
                        path.moveTo(cx - cell * 0.14f, cy - cell * 0.18f)
                        path.lineTo(cx + cell * 0.04f, cy - cell * 0.03f)
                        path.lineTo(cx - cell * 0.05f, cy + cell * 0.06f)
                        path.lineTo(cx + cell * 0.13f, cy + cell * 0.2f)
                        canvas.drawPath(path, stroke)
                        drawTileHp(canvas, tile, left, top, true)
                    } else {
                        fill.color = withAlpha(pal.accent, 55)
                        val r = cell * 0.035f
                        canvas.drawCircle(left + cell * 0.22f, top + cell * 0.24f, r, fill)
                        canvas.drawCircle(left + cell * 0.78f, top + cell * 0.24f, r, fill)
                    }
                    if (tile.hp <= 0) drawRubble(canvas, left, top, pal)
                }
                TileType.HALF_COVER -> {
                    fill.color = if ((x + y) % 2 == 0) pal.floorA else pal.floorB
                    canvas.drawRect(rect, fill)
                    val l = left + cell * 0.16f
                    val r = left + cell * 0.84f
                    val t = top + cell * 0.4f
                    val b = top + cell * 0.86f
                    rect2.set(l, t, r, b)
                    fill.color = pal.cover
                    canvas.drawRoundRect(rect2, cell * 0.08f, cell * 0.08f, fill)
                    rect2.set(l, t, r, t + cell * 0.18f)
                    fill.color = pal.coverTop
                    canvas.drawRoundRect(rect2, cell * 0.06f, cell * 0.06f, fill)
                    stroke.color = Color.argb(150, 0, 0, 0)
                    stroke.strokeWidth = max(1f, density)
                    rect2.set(l, t, r, b)
                    canvas.drawRoundRect(rect2, cell * 0.08f, cell * 0.08f, stroke)
                    stroke.color = Color.argb(145, 255, 255, 255)
                    stroke.strokeWidth = max(1f, density)
                    val midX = left + cell * 0.5f
                    canvas.drawLine(midX, t + cell * 0.2f, midX, b - cell * 0.07f, stroke)
                    drawTileHp(canvas, tile, left, top, false)
                }
                TileType.FULL_COVER -> {
                    fill.color = if ((x + y) % 2 == 0) pal.floorA else pal.floorB
                    canvas.drawRect(rect, fill)
                    val l = left + cell * 0.12f
                    val r = left + cell * 0.88f
                    val t = top + cell * 0.16f
                    val b = top + cell * 0.88f
                    rect2.set(l, t, r, b)
                    fill.color = pal.cover
                    canvas.drawRoundRect(rect2, cell * 0.09f, cell * 0.09f, fill)
                    rect2.set(l, t, r, t + cell * 0.22f)
                    fill.color = pal.coverTop
                    canvas.drawRoundRect(rect2, cell * 0.07f, cell * 0.07f, fill)
                    stroke.color = Color.argb(175, 0, 0, 0)
                    stroke.strokeWidth = max(1.2f, density)
                    rect2.set(l, t, r, b)
                    canvas.drawRoundRect(rect2, cell * 0.09f, cell * 0.09f, stroke)
                    // Blason de couvert lourd
                    val cx = left + cell * 0.5f
                    val cy = top + cell * 0.56f
                    path.reset()
                    path.moveTo(cx, cy - cell * 0.15f)
                    path.lineTo(cx + cell * 0.14f, cy - cell * 0.08f)
                    path.lineTo(cx + cell * 0.11f, cy + cell * 0.1f)
                    path.lineTo(cx, cy + cell * 0.18f)
                    path.lineTo(cx - cell * 0.11f, cy + cell * 0.1f)
                    path.lineTo(cx - cell * 0.14f, cy - cell * 0.08f)
                    path.close()
                    fill.color = withAlpha(pal.accent, 110)
                    canvas.drawPath(path, fill)
                    drawTileHp(canvas, tile, left, top, false)
                }
                TileType.EXPLOSIVE -> {
                    fill.color = if ((x + y) % 2 == 0) pal.floorA else pal.floorB
                    canvas.drawRect(rect, fill)
                    val cx = left + cell * 0.5f
                    val cy = top + cell * 0.54f
                    val r = cell * 0.25f
                    glow.color = Color.argb(48, 255, 96, 70)
                    canvas.drawCircle(cx, cy, cell * 0.42f, glow)
                    fill.color = Color.rgb(132, 34, 28)
                    canvas.drawCircle(cx, cy, r, fill)
                    stroke.color = Color.rgb(255, 120, 80)
                    stroke.strokeWidth = max(1.6f, density * 1.3f)
                    canvas.drawCircle(cx, cy, r, stroke)
                    stroke.color = Color.rgb(255, 205, 120)
                    stroke.strokeWidth = max(1.4f, density)
                    canvas.drawLine(cx - r * 0.5f, cy, cx + r * 0.5f, cy, stroke)
                    canvas.drawLine(cx, cy - r * 0.5f, cx, cy + r * 0.5f, stroke)
                    drawTileHp(canvas, tile, left, top, false)
                }
            }

        }
    }

    internal fun drawTileHp(canvas: Canvas, tile: Tile, left: Float, top: Float, bottomAlign: Boolean) {
        with(view) {
            if (!tile.isDestructible || tile.hp >= tile.maxHp) return
            val w = cell * 0.62f
            val h = max(2f * density, cell * 0.065f)
            val x = left + (cell - w) / 2f
            val y = if (bottomAlign) top + cell * 0.91f else top + cell * 0.94f
            fill.color = Color.argb(200, 8, 12, 18)
            rect.set(x, y, x + w, y + h)
            canvas.drawRoundRect(rect, h / 2, h / 2, fill)
            fill.color = Color.rgb(245, 184, 75)
            val frac = tile.hp.toFloat() / tile.maxHp.toFloat()
            rect.set(x, y, x + w * frac, y + h)
            canvas.drawRoundRect(rect, h / 2, h / 2, fill)

        }
    }

    internal fun drawRubble(canvas: Canvas, left: Float, top: Float, pal: BiomePalette) {
        with(view) {
            fill.color = withAlpha(pal.wallSide, 150)
            val c = cell
            rect.set(left + c * 0.16f, top + c * 0.62f, left + c * 0.36f, top + c * 0.8f)
            canvas.drawRoundRect(rect, c * 0.03f, c * 0.03f, fill)
            rect.set(left + c * 0.48f, top + c * 0.5f, left + c * 0.7f, top + c * 0.75f)
            canvas.drawRoundRect(rect, c * 0.03f, c * 0.03f, fill)
            rect.set(left + c * 0.7f, top + c * 0.7f, left + c * 0.84f, top + c * 0.82f)
            canvas.drawRoundRect(rect, c * 0.02f, c * 0.02f, fill)
            stroke.color = withAlpha(pal.wallTop, 110)
            stroke.strokeWidth = max(1f, density)
            canvas.drawLine(left + c * 0.2f, top + c * 0.45f, left + c * 0.44f, top + c * 0.6f, stroke)
            canvas.drawLine(left + c * 0.55f, top + c * 0.35f, left + c * 0.78f, top + c * 0.55f, stroke)

        }
    }

    internal fun extractionHasCell(x: Int, y: Int): Boolean {
        with(view) {
            for (i in 0 until extractionCells.size) {
                val p = extractionCells[i]
                if (p.x == x && p.y == y) return true
            }
            return false

        }
    }

    internal fun drawExtraction(canvas: Canvas, eng: BattleEngine) {
        with(view) {
            val state = eng.state
            if (extractionCells.isEmpty()) return
            var terminalHacked = false
            val objectives = state.objectives
            for (i in 0 until objectives.size) {
                val obj = objectives[i]
                if (obj.kind == ObjectiveKind.TERMINAL && obj.hacked) terminalHacked = true
            }
            val active = terminalHacked || state.objectiveType != ObjectiveType.EXTRACTION
            val accent = if (active) Palette.GREEN else Palette.CYAN
            for (i in 0 until extractionCells.size) {
                val pos = extractionCells[i]
                val l = originX + pos.x * cell
                val t = originY + pos.y * cell
                fill.color = Color.argb(if (active) 46 else 26, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawRect(l + 1f, t + 1f, l + cell - 1f, t + cell - 1f, fill)
                stroke.color = withAlpha(accent, if (active) 170 else 100)
                stroke.strokeWidth = max(1.2f, density)
                stroke.pathEffect = extractionDash
                val hasLeft = !extractionHasCell(pos.x - 1, pos.y)
                val hasRight = !extractionHasCell(pos.x + 1, pos.y)
                val hasUp = !extractionHasCell(pos.x, pos.y - 1)
                val hasDown = !extractionHasCell(pos.x, pos.y + 1)
                if (hasLeft) canvas.drawLine(l + 2f, t + 2f, l + 2f, t + cell - 2f, stroke)
                if (hasRight) canvas.drawLine(l + cell - 2f, t + 2f, l + cell - 2f, t + cell - 2f, stroke)
                if (hasUp) canvas.drawLine(l + 2f, t + 2f, l + cell - 2f, t + 2f, stroke)
                if (hasDown) canvas.drawLine(l + 2f, t + cell - 2f, l + cell - 2f, t + cell - 2f, stroke)
                stroke.pathEffect = null
                // Chevrons d'extraction
                val cx = l + cell * 0.5f
                val cy = t + cell * 0.52f
                stroke.color = withAlpha(accent, if (active) 190 else 90)
                stroke.strokeWidth = max(1.5f, density * 1.2f)
                for (k in -1..1) {
                    val oy = cy + k * cell * 0.13f
                    path.reset()
                    path.moveTo(cx - cell * 0.14f, oy + cell * 0.06f)
                    path.lineTo(cx, oy - cell * 0.06f)
                    path.lineTo(cx + cell * 0.14f, oy + cell * 0.06f)
                    canvas.drawPath(path, stroke)
                }
            }

        }
    }
    /** Boucle de tuiles, sans allocation de palette par frame. */
    internal fun drawTiles(canvas: Canvas, map: GameMap) {
        val pal = palette(map.biome)
        for (y in 0 until map.height) for (x in 0 until map.width) {
            drawTile(canvas, x, y, map.get(x, y), pal)
        }
    }

    private fun palette(biome: Biome): BiomePalette = when (biome) {
        Biome.STATION -> STATION_PALETTE
        Biome.COLONY -> COLONY_PALETTE
        Biome.HIVE -> HIVE_PALETTE
    }

    companion object {
        private val STATION_PALETTE = BiomePalette(
            Color.rgb(15, 27, 40), Color.rgb(12, 22, 34), Color.rgb(31, 53, 72), Color.rgb(5, 9, 15),
            Color.rgb(33, 54, 73), Color.rgb(58, 86, 108), Color.rgb(58, 75, 92), Color.rgb(92, 130, 152),
            Color.rgb(79, 227, 232)
        )
        private val COLONY_PALETTE = BiomePalette(
            Color.rgb(27, 22, 18), Color.rgb(22, 18, 15), Color.rgb(65, 46, 34), Color.rgb(8, 7, 8),
            Color.rgb(62, 50, 41), Color.rgb(102, 80, 62), Color.rgb(97, 65, 38), Color.rgb(154, 107, 63),
            Color.rgb(245, 184, 75)
        )
        private val HIVE_PALETTE = BiomePalette(
            Color.rgb(20, 17, 30), Color.rgb(15, 13, 24), Color.rgb(56, 37, 76), Color.rgb(6, 5, 12),
            Color.rgb(55, 36, 74), Color.rgb(99, 62, 128), Color.rgb(74, 43, 96), Color.rgb(132, 80, 166),
            Color.rgb(186, 122, 255)
        )
    }
}
