package com.spacetactics.app.ui.map

import android.graphics.Canvas
import android.graphics.Color
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.Team
import com.spacetactics.core.model.Unit as GameUnit
import com.spacetactics.core.model.UnitClass
import com.spacetactics.core.model.isBoss
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.TacticalMapView
import com.spacetactics.app.ui.classAccent
import com.spacetactics.app.ui.enemyAccent
import com.spacetactics.app.ui.withAlpha

/** Renderer extrait de [TacticalMapView], sans allocation dans les passes de dessin. */
internal class UnitRenderer(private val view: TacticalMapView) {
    internal fun drawUnits(canvas: Canvas, eng: BattleEngine) {
        with(view) {
            val state = eng.state
            val units = state.units
            for (index in 0 until units.size) {
                val unit = units[index]
                if (!unit.alive) continue
                // Un ennemi camouflé hors détection n'est pas rendu : sa case ne doit pas être révélée.
                if (unit.team == Team.ENEMY && unit.hidden && unit.markedRounds <= 0) {
                    var detected = false
                    for (j in 0 until units.size) {
                        val other = units[j]
                        if (other.alive && other.team == Team.PLAYER && other.pos.chebyshevTo(unit.pos) <= 2) {
                            detected = true
                            break
                        }
                    }
                    if (!detected) continue
                }
                val cx = originX + (unit.pos.x + 0.5f) * cell
                val cy = originY + (unit.pos.y + 0.5f) * cell
                val selected = unit.id == selectedUnitId
                val radius = cell * when {
                    unit.team == Team.ENEMY && unit.archetype?.isBoss == true -> 0.39f
                    unit.elite -> 0.35f
                    else -> 0.31f
                }
                val accent = accentFor(unit)
                val alpha = if (unit.hidden) 150 else 255

                if (selected) {
                    stroke.color = withAlpha(Palette.CYAN, 185)
                    stroke.strokeWidth = max(2.5f, density * 2f)
                    stroke.pathEffect = selectedDash
                    canvas.drawCircle(cx, cy, radius + cell * 0.13f, stroke)
                    stroke.pathEffect = null
                    fill.color = withAlpha(Palette.CYAN, 55)
                    canvas.drawCircle(cx, cy, radius + cell * 0.13f, fill)
                }

                // Ombre et halo
                fill.color = Color.argb(150, 0, 0, 0)
                canvas.drawCircle(cx + density, cy + density * 2f, radius, fill)
                fill.color = Color.argb(40, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawCircle(cx, cy, radius + cell * 0.06f, fill)

                if (unit.team == Team.ENEMY) {
                    path.reset()
                    for (i in 0..5) {
                        val a = Math.toRadians((60 * i - 90).toDouble())
                        val px = cx + (radius * kotlin.math.cos(a)).toFloat()
                        val py = cy + (radius * kotlin.math.sin(a)).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    fill.color = Color.argb(alpha, 46, 22, 28)
                    canvas.drawPath(path, fill)
                    stroke.color = withAlpha(accent, alpha)
                    stroke.strokeWidth = max(2f, density * 1.6f)
                    canvas.drawPath(path, stroke)
                    // Glyphe antagoniste
                    stroke.color = withAlpha(Color.rgb(255, 190, 180), alpha)
                    stroke.strokeWidth = max(1.6f, density * 1.25f)
                    val g = radius * 0.45f
                    canvas.drawLine(cx - g, cy - g, cx + g, cy + g, stroke)
                    canvas.drawLine(cx + g, cy - g, cx - g, cy + g, stroke)
                    fill.color = withAlpha(accent, alpha)
                    canvas.drawCircle(cx, cy, radius * 0.18f, fill)
                    if (unit.elite) {
                        tinyText.textSize = cell * 0.17f
                        tinyText.color = Palette.AMBER
                        canvas.drawText("★", cx, cy - radius - cell * 0.07f, tinyText)
                    }
                } else {
                    fill.color = Color.argb(alpha, 14, 27, 38)
                    canvas.drawCircle(cx, cy, radius, fill)
                    stroke.color = withAlpha(accent, alpha)
                    stroke.strokeWidth = max(2.2f, density * 1.8f)
                    if (unit.hidden) stroke.pathEffect = hiddenPlayerDash
                    canvas.drawCircle(cx, cy, radius, stroke)
                    stroke.pathEffect = null
                    drawClassGlyph(canvas, unit, cx, cy, radius, accent, alpha)
                    if (unit.hidden) {
                        tinyText.textSize = cell * 0.16f
                        tinyText.color = Palette.CYAN
                        canvas.drawText(camouflageLabel, cx, cy + radius + cell * 0.18f, tinyText)
                    }
                }

                // Barre de vie
                val bw = cell * 0.62f
                val bh = max(2.6f * density, cell * 0.075f)
                val bx = cx - bw / 2f
                val by = cy + radius + cell * 0.075f
                fill.color = Color.argb(220, 7, 11, 17)
                rect.set(bx - 1f, by - 1f, bx + bw + 1f, by + bh + 1f)
                canvas.drawRoundRect(rect, bh, bh, fill)
                val frac = (unit.hp.toFloat() / unit.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
                fill.color = when {
                    frac <= 0.34f -> Palette.RED
                    frac <= 0.64f -> Palette.AMBER
                    else -> Palette.GREEN
                }
                rect.set(bx, by, bx + bw * frac, by + bh)
                canvas.drawRoundRect(rect, bh / 2f, bh / 2f, fill)

                // Points d'action (joueurs)
                if (unit.team == Team.PLAYER) {
                    val pip = cell * 0.085f
                    for (i in 0 until unit.maxAp) {
                        val px = cx - (unit.maxAp * pip * 1.25f) / 2f + i * pip * 1.25f
                        val py = cy - radius - cell * 0.16f
                        fill.color = if (i < unit.ap && unit.alive) Palette.CYAN else Color.argb(150, 40, 58, 74)
                        rect.set(px, py, px + pip, py + pip)
                        canvas.drawRoundRect(rect, pip * 0.3f, pip * 0.3f, fill)
                    }
                }

                drawStatusBadges(canvas, eng, unit, cx, cy, radius)
            }

        }
    }

    internal fun accentFor(unit: GameUnit): Int {
        with(view) {
            if (unit.team == Team.ENEMY) return enemyAccent(unit.archetype)
            return classAccent(unit.cls)

        }
    }

    internal fun drawClassGlyph(canvas: Canvas, unit: GameUnit, cx: Float, cy: Float, r: Float, accent: Int, alpha: Int) {
        with(view) {
            stroke.color = withAlpha(accent, alpha)
            fill.color = withAlpha(accent, alpha)
            stroke.strokeWidth = max(1.8f, density * 1.4f)
            val g = r * 0.46f
            when (unit.cls) {
                UnitClass.ASSAULT, UnitClass.VOID_RAVAGER, UnitClass.CINDER_BREACHER -> {
                    path.reset()
                    path.moveTo(cx, cy - g)
                    path.lineTo(cx + g * 0.9f, cy + g * 0.8f)
                    path.lineTo(cx, cy + g * 0.35f)
                    path.lineTo(cx - g * 0.9f, cy + g * 0.8f)
                    path.close()
                    canvas.drawPath(path, fill)
                }
                UnitClass.MARKSMAN, UnitClass.VOID_SPITTER, UnitClass.CINDER_SHARPSHOOTER -> {
                    stroke.strokeWidth = max(1.7f, density * 1.3f)
                    canvas.drawCircle(cx, cy, g * 0.78f, stroke)
                    canvas.drawLine(cx - g, cy, cx - g * 0.3f, cy, stroke)
                    canvas.drawLine(cx + g * 0.3f, cy, cx + g, cy, stroke)
                    canvas.drawLine(cx, cy - g, cx, cy - g * 0.3f, stroke)
                    canvas.drawLine(cx, cy + g * 0.3f, cx, cy + g, stroke)
                    canvas.drawCircle(cx, cy, g * 0.16f, fill)
                }
                UnitClass.TECHNICIAN, UnitClass.VOID_WEAVER, UnitClass.CINDER_SAPPER -> {
                    rect.set(cx - g * 0.75f, cy - g * 0.75f, cx + g * 0.75f, cy + g * 0.75f)
                    canvas.drawRoundRect(rect, g * 0.2f, g * 0.2f, stroke)
                    val t = max(1.8f, density * 1.4f)
                    rect.set(cx - g * 0.12f, cy - g * 0.48f, cx + g * 0.12f, cy + g * 0.48f)
                    canvas.drawRect(rect, fill)
                    rect.set(cx - g * 0.48f, cy - g * 0.12f, cx + g * 0.48f, cy + g * 0.12f)
                    canvas.drawRect(rect, fill)
                    // petit ergot qui évoque une clé
                    stroke.strokeWidth = t
                    canvas.drawLine(cx + g * 0.4f, cy + g * 0.4f, cx + g * 0.95f, cy + g * 0.95f, stroke)
                }
                UnitClass.SCOUT, UnitClass.VOID_STALKER, UnitClass.CINDER_RAIDER -> {
                    path.reset()
                    path.moveTo(cx - g, cy)
                    path.lineTo(cx, cy - g * 0.75f)
                    path.lineTo(cx + g, cy)
                    path.lineTo(cx, cy + g * 0.75f)
                    path.close()
                    canvas.drawPath(path, stroke)
                    canvas.drawCircle(cx, cy, g * 0.26f, fill)
                }
                null -> {
                    tinyText.textSize = r * 0.9f
                    tinyText.color = withAlpha(accent, alpha)
                    glyphBuffer[0] = if (unit.name.isNotEmpty()) unit.name[0] else '?'
                    canvas.drawText(glyphBuffer, 0, 1, cx, cy + r * 0.32f, tinyText)
                }
            }

        }
    }

    internal fun drawStatusBadges(canvas: Canvas, eng: BattleEngine, unit: GameUnit, cx: Float, cy: Float, radius: Float) {
        with(view) {
            var slot = 0
            val badgeR = cell * 0.115f
            // Couvert face à la menace la plus proche
            var nearestPos: Pos? = null
            var nearestDist = Int.MAX_VALUE
            val units = eng.state.units
            for (i in 0 until units.size) {
                val other = units[i]
                if (other.alive && other.team != unit.team) {
                    val d = other.pos.chebyshevTo(unit.pos)
                    if (d < nearestDist) {
                        nearestDist = d
                        nearestPos = other.pos
                    }
                }
            }
            val nearest = nearestPos
            val cover = if (nearest != null) eng.state.map.coverBonus(unit.pos, nearest) else 0
            if (cover > 0) {
                val bx = cx - radius * 0.75f + slot * badgeR * 1.85f
                val by = cy - radius * 0.82f
                slot++
                fill.color = Palette.BG_DEEP
                canvas.drawCircle(bx, by, badgeR, fill)
                stroke.color = if (cover >= 35) Palette.AMBER else Palette.CYAN
                stroke.strokeWidth = max(1.2f, density)
                canvas.drawCircle(bx, by, badgeR, stroke)
                path.reset()
                path.moveTo(bx, by - badgeR * 0.55f)
                path.lineTo(bx + badgeR * 0.52f, by)
                path.lineTo(bx + badgeR * 0.4f, by + badgeR * 0.48f)
                path.lineTo(bx, by + badgeR * 0.68f)
                path.lineTo(bx - badgeR * 0.4f, by + badgeR * 0.48f)
                path.lineTo(bx - badgeR * 0.52f, by)
                path.close()
                if (cover >= 35) {
                    fill.color = Palette.AMBER
                    canvas.drawPath(path, fill)
                } else {
                    stroke.color = Palette.CYAN
                    stroke.strokeWidth = max(1.1f, density)
                    canvas.drawPath(path, stroke)
                }
            }
            if (unit.hunkered) {
                val bx = cx - radius * 0.75f + slot * badgeR * 1.85f
                val by = cy - radius * 0.82f
                slot++
                fill.color = Palette.BG_DEEP
                canvas.drawCircle(bx, by, badgeR, fill)
                stroke.color = Palette.AMBER
                stroke.strokeWidth = max(1.4f, density)
                canvas.drawCircle(bx, by, badgeR, stroke)
                path.reset()
                path.moveTo(bx - badgeR * 0.45f, by - badgeR * 0.05f)
                path.lineTo(bx, by + badgeR * 0.35f)
                path.lineTo(bx + badgeR * 0.45f, by - badgeR * 0.05f)
                canvas.drawPath(path, stroke)
            }
            if (unit.overwatch) {
                val bx = cx - radius * 0.75f + slot * badgeR * 1.85f
                val by = cy - radius * 0.82f
                slot++
                fill.color = Palette.BG_DEEP
                canvas.drawCircle(bx, by, badgeR, fill)
                stroke.color = Palette.CYAN
                stroke.strokeWidth = max(1.2f, density)
                canvas.drawCircle(bx, by, badgeR, stroke)
                canvas.drawCircle(bx, by, badgeR * 0.42f, stroke)
                fill.color = Palette.CYAN
                canvas.drawCircle(bx, by, badgeR * 0.13f, fill)
            }
            if (unit.markedRounds > 0) {
                val bx = cx - radius * 0.75f + slot * badgeR * 1.85f
                val by = cy - radius * 0.82f
                slot++
                fill.color = Color.rgb(80, 24, 24)
                canvas.drawCircle(bx, by, badgeR, fill)
                stroke.color = Palette.RED
                stroke.strokeWidth = max(1.2f, density)
                canvas.drawCircle(bx, by, badgeR, stroke)
                tinyText.textSize = badgeR * 1.25f
                tinyText.color = Palette.RED
                canvas.drawText("!", bx, by + badgeR * 0.45f, tinyText)
            }
            if (unit.steadyAim) {
                val bx = cx - radius * 0.75f + slot * badgeR * 1.85f
                val by = cy - radius * 0.82f
                slot++
                fill.color = Color.rgb(62, 50, 20)
                canvas.drawCircle(bx, by, badgeR, fill)
                stroke.color = Palette.AMBER
                stroke.strokeWidth = max(1.2f, density)
                canvas.drawCircle(bx, by, badgeR, stroke)
                tinyText.textSize = badgeR * 1.1f
                tinyText.color = Palette.AMBER
                canvas.drawText("+", bx, by + badgeR * 0.4f, tinyText)
            }

        }
    }
}
