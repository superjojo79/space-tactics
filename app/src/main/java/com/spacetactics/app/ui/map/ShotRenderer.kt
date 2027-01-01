package com.spacetactics.app.ui.map

import android.graphics.Canvas
import android.graphics.Color
import com.spacetactics.core.model.Team
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.TacticalMapView
import com.spacetactics.app.ui.sp
import com.spacetactics.app.ui.withAlpha

/** Renderer extrait de [TacticalMapView], sans allocation dans les passes de dessin. */
internal class ShotRenderer(private val view: TacticalMapView) {
    internal fun drawShot(canvas: Canvas) {
        with(view) {
            val ev = shotEvent ?: return
            val sx = originX + (ev.from.x + 0.5f) * cell
            val sy = originY + (ev.from.y + 0.5f) * cell
            val tx = originX + (ev.to.x + 0.5f) * cell
            val ty = originY + (ev.to.y + 0.5f) * cell
            val dx = tx - sx
            val dy = ty - sy
            val length = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            val ux = dx / length
            val uy = dy / length
            val startX = sx + ux * cell * 0.34f
            val startY = sy + uy * cell * 0.34f
            val endX = tx - ux * cell * 0.18f
            val endY = ty - uy * cell * 0.18f
            val segLength = sqrt((endX - startX) * (endX - startX) + (endY - startY) * (endY - startY)).coerceAtLeast(1f)
            val color = when {
                ev.objective -> Palette.AMBER
                ev.attackerTeam == Team.PLAYER -> Palette.CYAN
                else -> Palette.RED
            }
            val p = shotProgress.coerceIn(0f, 1f)
            val travelEnd = 0.60f
            val travel = (p / travelEnd).coerceIn(0f, 1f)
            val fade = if (p <= travelEnd) 1f else (1f - (p - travelEnd) / (1f - travelEnd)).coerceIn(0f, 1f)

            // Flash de bouche au départ du canon.
            if (p < 0.22f) {
                val f = 1f - p / 0.22f
                shotFill.color = withAlpha(color, (150 * f).toInt())
                canvas.drawCircle(startX, startY, cell * (0.12f + 0.16f * f), shotFill)
                shotFill.color = withAlpha(Color.WHITE, (220 * f).toInt())
                canvas.drawCircle(startX, startY, cell * 0.06f, shotFill)
            }

            // Traceur : halo large, trait net puis tête lumineuse.
            if (travel > 0f && fade > 0f) {
                val headX = startX + (endX - startX) * travel
                val headY = startY + (endY - startY) * travel
                val tailT = max(0f, travel - (cell * 1.9f) / segLength)
                val tailX = startX + (endX - startX) * tailT
                val tailY = startY + (endY - startY) * tailT
                shotStroke.color = withAlpha(color, (70 * fade).toInt())
                shotStroke.strokeWidth = cell * 0.18f
                canvas.drawLine(tailX, tailY, headX, headY, shotStroke)
                shotStroke.color = withAlpha(color, (235 * fade).toInt())
                shotStroke.strokeWidth = cell * 0.065f
                canvas.drawLine(tailX, tailY, headX, headY, shotStroke)
                shotFill.color = withAlpha(color, (255 * fade).toInt())
                canvas.drawCircle(headX, headY, cell * 0.1f, shotFill)
                shotFill.color = withAlpha(Color.WHITE, (235 * fade).toInt())
                canvas.drawCircle(headX, headY, cell * 0.04f, shotFill)
            }

            if (p < travelEnd) return
            val q = ((p - travelEnd) / (1f - travelEnd)).coerceIn(0f, 1f)
            val impactColor = when {
                !ev.hit -> Color.rgb(155, 175, 195)
                ev.shielded -> Palette.CYAN
                ev.critical -> Color.rgb(255, 120, 80)
                else -> Palette.AMBER
            }
            val remaining = 1f - q

            // Onde de choc et éclats d'impact.
            shotStroke.color = withAlpha(impactColor, (220 * remaining).toInt())
            shotStroke.strokeWidth = max(1.6f, cell * 0.055f * (0.4f + remaining))
            canvas.drawCircle(tx, ty, cell * (0.14f + 0.62f * q), shotStroke)
            if (ev.hit) {
                val rays = if (ev.critical) 12 else 8
                for (i in 0 until rays) {
                    val angle = (Math.PI * 2.0 * i / rays + 0.35).toFloat()
                    val inner = cell * (0.12f + 0.38f * q)
                    val outer = cell * (0.26f + 0.52f * q)
                    shotStroke.color = withAlpha(impactColor, (210 * remaining).toInt())
                    shotStroke.strokeWidth = max(1.4f, cell * 0.045f)
                    canvas.drawLine(
                        tx + cos(angle) * inner, ty + sin(angle) * inner,
                        tx + cos(angle) * outer, ty + sin(angle) * outer,
                        shotStroke
                    )
                }
                if (q < 0.45f) {
                    val flash = 1f - q / 0.45f
                    shotFill.color = withAlpha(impactColor, (210 * flash).toInt())
                    canvas.drawCircle(tx, ty, cell * (0.24f + 0.16f * q), shotFill)
                    shotFill.color = withAlpha(Color.WHITE, (235 * flash).toInt())
                    canvas.drawCircle(tx, ty, cell * 0.12f, shotFill)
                }
            } else {
                // Râté : trois éclats courts, pas d'explosion.
                for (i in -1..1) {
                    val angle = (Math.PI * 0.25 + i * 0.5).toFloat()
                    val inner = cell * 0.12f
                    val outer = cell * (0.24f + 0.22f * q)
                    shotStroke.color = withAlpha(impactColor, (170 * remaining).toInt())
                    shotStroke.strokeWidth = max(1.2f, cell * 0.035f)
                    canvas.drawLine(
                        tx + cos(angle) * inner, ty + sin(angle) * inner,
                        tx + cos(angle) * outer, ty + sin(angle) * outer,
                        shotStroke
                    )
                }
            }

            var labelLen = 0
            when {
                ev.objective && ev.killed -> labelLen = appendText(textLabelBuffer, 0, relayDestroyedLabel)
                ev.objective && ev.hit -> {
                    labelLen = appendText(textLabelBuffer, 0, relayPrefixLabel)
                    labelLen = appendInt(textLabelBuffer, labelLen, ev.damage)
                }
                ev.objective -> labelLen = appendText(textLabelBuffer, 0, shotMissLabel)
                !ev.hit -> labelLen = appendText(textLabelBuffer, 0, shotMissLabel)
                ev.shielded && ev.damage == 0 -> labelLen = appendText(textLabelBuffer, 0, shotAbsorbedLabel)
                ev.killed && ev.shielded -> labelLen = appendText(textLabelBuffer, 0, shotEliminatedShieldLabel)
                ev.killed -> labelLen = appendText(textLabelBuffer, 0, shotEliminatedLabel)
                ev.shielded -> {
                    labelLen = appendInt(textLabelBuffer, appendText(textLabelBuffer, 0, "-"), ev.damage)
                    labelLen = appendText(textLabelBuffer, labelLen, shotHpShieldLabel)
                }
                ev.critical -> {
                    labelLen = appendText(textLabelBuffer, 0, shotCritPrefixLabel)
                    labelLen = appendInt(textLabelBuffer, labelLen, ev.damage)
                }
                else -> {
                    labelLen = appendInt(textLabelBuffer, appendText(textLabelBuffer, 0, "-"), ev.damage)
                    labelLen = appendText(textLabelBuffer, labelLen, shotHpSuffixLabel)
                }
            }
            val textAlpha = if (q < 0.68f) 1f else ((1f - (q - 0.68f) / 0.32f).coerceIn(0f, 1f))
            if (textAlpha <= 0f) return
            val baseY = ty - cell * (0.48f + 0.42f * q)
            shotText.textSize = max(context.sp(10.5f), cell * 0.30f)
            shotText.color = withAlpha(if (ev.hit) impactColor else Palette.TEXT, (255 * textAlpha).toInt())
            val textWidth = shotText.measureText(textLabelBuffer, 0, labelLen)
            val pillPad = cell * 0.14f
            rect.set(
                tx - textWidth / 2f - pillPad, baseY - shotText.textSize * 0.95f,
                tx + textWidth / 2f + pillPad, baseY + shotText.textSize * 0.32f
            )
            shotFill.color = Color.argb((205 * textAlpha).toInt(), 8, 13, 20)
            canvas.drawRoundRect(rect, cell * 0.12f, cell * 0.12f, shotFill)
            shotStroke.color = withAlpha(impactColor, (150 * textAlpha).toInt())
            shotStroke.strokeWidth = max(1f, density)
            canvas.drawRoundRect(rect, cell * 0.12f, cell * 0.12f, shotStroke)
            canvas.drawText(textLabelBuffer, 0, labelLen, tx, baseY, shotText)

        }
    }}
