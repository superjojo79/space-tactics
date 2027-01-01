package com.spacetactics.app.ui.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.model.Objective
import com.spacetactics.core.model.Team
import kotlin.math.max
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.TacticalMapView
import com.spacetactics.app.ui.dp
import com.spacetactics.app.ui.sp
import com.spacetactics.app.ui.withAlpha

/** Renderer extrait de [TacticalMapView], sans allocation dans les passes de dessin. */
internal class TargetRenderer(private val view: TacticalMapView) {
    internal fun drawAbilityOverlay(canvas: Canvas) {
        with(view) {
            for (i in 0 until abilityCellsSnapshot.size) {
                val pos = abilityCellsSnapshot[i]
                val l = originX + pos.x * cell
                val t = originY + pos.y * cell
                rect.set(l + 2f, t + 2f, l + cell - 2f, t + cell - 2f)
                fill.color = Color.argb(40, Color.red(abilityTint), Color.green(abilityTint), Color.blue(abilityTint))
                canvas.drawRoundRect(rect, cell * 0.12f, cell * 0.12f, fill)
                stroke.color = withAlpha(abilityTint, 170)
                stroke.strokeWidth = max(1.3f, density)
                canvas.drawRoundRect(rect, cell * 0.12f, cell * 0.12f, stroke)
            }
            val center = abilityCenter ?: return
            val map = engine?.state?.map ?: return
            for (dy in -abilityRadius..abilityRadius) for (dx in -abilityRadius..abilityRadius) {
                if (max(kotlin.math.abs(dx), kotlin.math.abs(dy)) > abilityRadius) continue
                val px = center.x + dx
                val py = center.y + dy
                if (!map.inBounds(px, py)) continue
                val l = originX + px * cell
                val t = originY + py * cell
                fill.color = Color.argb(70, Color.red(abilityTint), Color.green(abilityTint), Color.blue(abilityTint))
                rect.set(l + 2f, t + 2f, l + cell - 2f, t + cell - 2f)
                canvas.drawRoundRect(rect, cell * 0.1f, cell * 0.1f, fill)
                stroke.color = withAlpha(abilityTint, 220)
                stroke.strokeWidth = max(1.5f, density * 1.2f)
                canvas.drawRoundRect(rect, cell * 0.1f, cell * 0.1f, stroke)
            }

        }
    }

    internal fun drawInteractionHighlight(canvas: Canvas, eng: BattleEngine) {
        with(view) {
            val pos = interactObjectivePos ?: return
            var objective: Objective? = null
            val objectives = eng.state.objectives
            for (i in 0 until objectives.size) {
                val candidate = objectives[i]
                if (candidate.pos == pos) {
                    objective = candidate
                    break
                }
            }
            val obj = objective ?: return
            val label = when {
                obj.isTerminal && !obj.hacked -> interactHackLabel
                obj.isActiveRelay -> interactSabotageLabel
                else -> return
            }
            val accent = Palette.AMBER
            val l = originX + pos.x * cell
            val t = originY + pos.y * cell
            // Halo et voile ambre pour distinguer l'objectif des cases de déplacement (cyan).
            glow.color = withAlpha(accent, 62)
            rect.set(l - cell * 0.04f, t - cell * 0.04f, l + cell * 1.04f, t + cell * 1.04f)
            canvas.drawRoundRect(rect, cell * 0.2f, cell * 0.2f, glow)
            fill.color = withAlpha(accent, 38)
            rect.set(l + 1.5f, t + 1.5f, l + cell - 1.5f, t + cell - 1.5f)
            canvas.drawRoundRect(rect, cell * 0.14f, cell * 0.14f, fill)
            stroke.color = accent
            stroke.strokeWidth = max(2.2f, density * 1.8f)
            stroke.pathEffect = interactionDash
            canvas.drawRoundRect(rect, cell * 0.14f, cell * 0.14f, stroke)
            stroke.pathEffect = null
            // Coins pleins pour renforcer le repérage.
            val corner = cell * 0.24f
            val inset = 2.5f
            stroke.strokeWidth = max(2.6f, density * 2.1f)
            canvas.drawLine(l + inset, t + inset, l + inset + corner, t + inset, stroke)
            canvas.drawLine(l + inset, t + inset, l + inset, t + inset + corner, stroke)
            canvas.drawLine(l + cell - inset, t + inset, l + cell - inset - corner, t + inset, stroke)
            canvas.drawLine(l + cell - inset, t + inset, l + cell - inset, t + inset + corner, stroke)
            canvas.drawLine(l + inset, t + cell - inset, l + inset + corner, t + cell - inset, stroke)
            canvas.drawLine(l + inset, t + cell - inset, l + inset, t + cell - inset - corner, stroke)
            canvas.drawLine(l + cell - inset, t + cell - inset, l + cell - inset - corner, t + cell - inset, stroke)
            canvas.drawLine(l + cell - inset, t + cell - inset, l + cell - inset, t + cell - inset - corner, stroke)
            // Badge d'action au-dessus de la case.
            tinyText.textAlign = Paint.Align.CENTER
            tinyText.textSize = max(context.sp(9f), cell * 0.2f)
            tinyText.color = accent
            val textWidth = tinyText.measureText(label)
            val badgeH = tinyText.textSize * 1.55f
            val badgeW = textWidth + cell * 0.22f
            val badgeCx = l + cell * 0.5f
            val badgeBottom = t - cell * 0.06f
            rect2.set(badgeCx - badgeW / 2f, badgeBottom - badgeH, badgeCx + badgeW / 2f, badgeBottom)
            fill.color = Color.argb(228, 20, 14, 4)
            canvas.drawRoundRect(rect2, badgeH * 0.32f, badgeH * 0.32f, fill)
            stroke.color = accent
            stroke.strokeWidth = max(1.2f, density)
            canvas.drawRoundRect(rect2, badgeH * 0.32f, badgeH * 0.32f, stroke)
            canvas.drawText(label, badgeCx, badgeBottom - badgeH * 0.24f, tinyText)

        }
    }

    internal fun drawReachability(canvas: Canvas) {
        with(view) {
            if (reachableCells.isEmpty()) return
            for (i in 0 until reachableCells.size) {
                val pos = reachableCells[i]
                val l = originX + pos.x * cell
                val t = originY + pos.y * cell
                fill.color = Color.argb(34, 79, 227, 232)
                rect.set(l + 1f, t + 1f, l + cell - 1f, t + cell - 1f)
                canvas.drawRoundRect(rect, cell * 0.1f, cell * 0.1f, fill)
                stroke.color = Color.argb(125, 79, 227, 232)
                stroke.strokeWidth = max(1f, density)
                canvas.drawRoundRect(rect, cell * 0.1f, cell * 0.1f, stroke)
                fill.color = Color.argb(155, 130, 245, 248)
                canvas.drawCircle(l + cell / 2f, t + cell / 2f, max(1.8f, cell * 0.045f), fill)
            }

        }
    }

    internal fun drawTargetRings(canvas: Canvas, eng: BattleEngine) {
        with(view) {
            val units = eng.state.units
            for (i in 0 until units.size) {
                val unit = units[i]
                if (!unit.alive || unit.team != Team.ENEMY) continue
                val chance = targetChances[unit.id] ?: continue
                if (chance <= 0) continue
                val cx = originX + (unit.pos.x + 0.5f) * cell
                val cy = originY + (unit.pos.y + 0.5f) * cell
                val r = cell * (if (unit.elite) 0.40f else 0.34f) + cell * 0.08f
                stroke.color = if (chance >= 65) Palette.RED else Palette.AMBER
                stroke.strokeWidth = max(2f, density * 1.7f)
                stroke.pathEffect = targetEnemyDash
                canvas.drawCircle(cx, cy, r, stroke)
                stroke.pathEffect = null
            }
            val objectives = eng.state.objectives
            for (i in 0 until objectives.size) {
                val obj = objectives[i]
                val chance = targetObjectiveChances[obj.id] ?: continue
                val cx = originX + (obj.x + 0.5f) * cell
                val cy = originY + (obj.y + 0.5f) * cell
                stroke.color = Palette.AMBER
                stroke.strokeWidth = max(2f, density * 1.6f)
                stroke.pathEffect = targetObjectiveDash
                canvas.drawCircle(cx, cy, cell * 0.42f, stroke)
                stroke.pathEffect = null
            }

        }
    }

    internal fun drawTargetBadges(canvas: Canvas, eng: BattleEngine) {
        with(view) {
            val units = eng.state.units
            for (i in 0 until units.size) {
                val unit = units[i]
                if (!unit.alive) continue
                val chance = targetChances[unit.id] ?: continue
                if (chance <= 0) continue
                val cx = originX + (unit.pos.x + 0.5f) * cell
                val cy = originY + (unit.pos.y + 0.5f) * cell
                val radius = cell * (if (unit.elite) 0.35f else 0.31f)
                drawChanceBadge(canvas, cx, cy - radius - cell * 0.38f, chance, if (chance >= 65) Palette.RED else Palette.AMBER)
            }
            val objectives = eng.state.objectives
            for (i in 0 until objectives.size) {
                val obj = objectives[i]
                val chance = targetObjectiveChances[obj.id] ?: continue
                val cx = originX + (obj.x + 0.5f) * cell
                val cy = originY + (obj.y + 0.5f) * cell - cell * 0.56f
                drawChanceBadge(canvas, cx, cy, chance, Palette.AMBER)
            }

        }
    }

    internal fun drawChanceBadge(canvas: Canvas, cx: Float, cy: Float, chance: Int, color: Int) {
        with(view) {
            val w = cell * 0.78f
            val h = cell * 0.32f
            rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
            fill.color = Color.argb(232, 8, 13, 20)
            canvas.drawRoundRect(rect, h * 0.3f, h * 0.3f, fill)
            stroke.color = color
            stroke.strokeWidth = max(1.4f, density * 1.15f)
            canvas.drawRoundRect(rect, h * 0.3f, h * 0.3f, stroke)
            tinyText.textSize = h * 0.66f
            tinyText.color = color
            val value = chance.coerceIn(0, 100)
            var len = 0
            if (value >= 100) {
                chanceBuffer[len++] = '1'
                chanceBuffer[len++] = '0'
                chanceBuffer[len++] = '0'
            } else if (value >= 10) {
                chanceBuffer[len++] = (48 + value / 10).toChar()
                chanceBuffer[len++] = (48 + value % 10).toChar()
            } else {
                chanceBuffer[len++] = (48 + value).toChar()
            }
            chanceBuffer[len++] = '%'
            canvas.drawText(chanceBuffer, 0, len, cx, cy + h * 0.23f, tinyText)

        }
    }

    internal fun drawLegend(canvas: Canvas, eng: BattleEngine) {
        with(view) {
            val y = height.toFloat() - context.dp(5f)
            tinyText.textAlign = Paint.Align.LEFT
            tinyText.textSize = context.sp(9f)
            tinyText.color = withAlpha(Palette.MUTED, 185)
            val text = mapLegendLabel
            canvas.drawText(text, originX, y, tinyText)
            tinyText.textAlign = Paint.Align.CENTER

        }
    }}
