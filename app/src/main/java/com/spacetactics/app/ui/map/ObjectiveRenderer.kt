package com.spacetactics.app.ui.map

import android.graphics.Canvas
import android.graphics.Color
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.model.ObjectiveKind
import kotlin.math.max
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.TacticalMapView
import com.spacetactics.app.ui.withAlpha

/** Renderer extrait de [TacticalMapView], sans allocation dans les passes de dessin. */
internal class ObjectiveRenderer(private val view: TacticalMapView) {
    internal fun drawObjectives(canvas: Canvas, eng: BattleEngine) {
        with(view) {
            val objectives = eng.state.objectives
            for (index in 0 until objectives.size) {
                val obj = objectives[index]
                val cx = originX + (obj.x + 0.5f) * cell
                val cy = originY + (obj.y + 0.5f) * cell
                if (obj.isRelay) {
                    if (obj.destroyed) {
                        // Débris fumants
                        fill.color = Color.argb(180, 80, 42, 38)
                        canvas.drawCircle(cx, cy, cell * 0.2f, fill)
                        stroke.color = Palette.RED
                        stroke.strokeWidth = max(1.4f, density)
                        canvas.drawLine(cx - cell * 0.18f, cy - cell * 0.16f, cx + cell * 0.18f, cy + cell * 0.16f, stroke)
                        canvas.drawLine(cx + cell * 0.18f, cy - cell * 0.16f, cx - cell * 0.18f, cy + cell * 0.16f, stroke)
                    } else {
                        glow.color = Color.argb(44, 255, 96, 96)
                        canvas.drawCircle(cx, cy, cell * 0.44f, glow)
                        // Base
                        fill.color = Color.rgb(54, 35, 45)
                        rect.set(cx - cell * 0.28f, cy - cell * 0.3f, cx + cell * 0.28f, cy + cell * 0.34f)
                        canvas.drawRoundRect(rect, cell * 0.08f, cell * 0.08f, fill)
                        stroke.color = Palette.RED
                        stroke.strokeWidth = max(1.6f, density * 1.3f)
                        canvas.drawRoundRect(rect, cell * 0.08f, cell * 0.08f, stroke)
                        // Antenne
                        stroke.color = Color.rgb(255, 175, 150)
                        stroke.strokeWidth = max(2f, density * 1.5f)
                        canvas.drawLine(cx, cy + cell * 0.05f, cx, cy - cell * 0.38f, stroke)
                        fill.color = Palette.RED
                        canvas.drawCircle(cx, cy - cell * 0.12f, cell * 0.1f, fill)
                        stroke.color = Color.argb(190, 255, 170, 160)
                        stroke.strokeWidth = max(1f, density)
                        rect2.set(cx - cell * 0.26f, cy - cell * 0.38f, cx + cell * 0.26f, cy + cell * 0.14f)
                        canvas.drawArc(rect2, 205f, 130f, false, stroke)
                        // Barre de PV
                        val bw = cell * 0.64f
                        val bh = max(2.5f * density, cell * 0.07f)
                        val bx = cx - bw / 2f
                        val by = cy + cell * 0.37f
                        fill.color = Color.rgb(14, 10, 14)
                        rect.set(bx, by, bx + bw, by + bh)
                        canvas.drawRoundRect(rect, bh / 2, bh / 2, fill)
                        fill.color = Palette.RED
                        val frac = if (obj.maxHp > 0) obj.hp.toFloat() / obj.maxHp else 0f
                        rect.set(bx, by, bx + bw * frac.coerceIn(0f, 1f), by + bh)
                        canvas.drawRoundRect(rect, bh / 2, bh / 2, fill)
                        tinyText.textSize = cell * 0.19f
                        tinyText.color = Color.rgb(255, 205, 195)
                        val labelLen = appendInt(textLabelBuffer, appendText(textLabelBuffer, 0, relayBadgePrefixLabel), obj.id + 1)
                        canvas.drawText(textLabelBuffer, 0, labelLen, cx, cy + cell * 0.53f, tinyText)
                    }
                } else if (obj.kind == ObjectiveKind.TERMINAL) {
                    glow.color = withAlpha(if (obj.hacked) Palette.GREEN else Palette.CYAN, 48)
                    canvas.drawCircle(cx, cy, cell * 0.42f, glow)
                    fill.color = Color.rgb(18, 36, 48)
                    rect.set(cx - cell * 0.3f, cy - cell * 0.26f, cx + cell * 0.3f, cy + cell * 0.32f)
                    canvas.drawRoundRect(rect, cell * 0.07f, cell * 0.07f, fill)
                    stroke.color = if (obj.hacked) Palette.GREEN else Palette.CYAN
                    stroke.strokeWidth = max(1.6f, density * 1.3f)
                    canvas.drawRoundRect(rect, cell * 0.07f, cell * 0.07f, stroke)
                    rect.set(cx - cell * 0.2f, cy - cell * 0.16f, cx + cell * 0.2f, cy + cell * 0.1f)
                    fill.color = withAlpha(if (obj.hacked) Palette.GREEN else Palette.CYAN, 150)
                    canvas.drawRoundRect(rect, cell * 0.03f, cell * 0.03f, fill)
                    stroke.color = withAlpha(Palette.CYAN, 180)
                    stroke.strokeWidth = max(1.2f, density)
                    for (k in 0..2) {
                        val ly = cy + cell * 0.16f + k * cell * 0.045f
                        canvas.drawLine(cx - cell * 0.18f, ly, cx + cell * 0.12f, ly, stroke)
                    }
                    tinyText.textSize = cell * 0.17f
                    tinyText.color = if (obj.hacked) Palette.GREEN else Palette.CYAN
                    canvas.drawText(if (obj.hacked) relayHackedLabel else terminalLabel, cx, cy + cell * 0.5f, tinyText)
                }
            }

        }
    }}
