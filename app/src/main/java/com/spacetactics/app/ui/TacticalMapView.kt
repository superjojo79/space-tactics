package com.spacetactics.app.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.battle.ShotEvent
import com.spacetactics.core.model.AbilityType
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Objective
import com.spacetactics.core.model.ObjectiveKind
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.Team
import com.spacetactics.core.model.Tile
import com.spacetactics.core.model.TileType
import com.spacetactics.core.model.Unit as GameUnit
import com.spacetactics.core.model.UnitClass
import com.spacetactics.core.model.isBoss
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Rendu Canvas du champ de bataille. Aucune logique de jeu ici : la vue expose
 * les décors tactiles et dessine l'état fourni par BattleEngine + le contrôleur.
 */
class TacticalMapView(context: Context) : View(context) {
    var engine: BattleEngine? = null
        set(value) {
            field = value
            extractionCells.clear()
            value?.state?.extractionZone?.let { extractionCells.addAll(it) }
            computeLayout()
            invalidate()
        }
    var selectedUnitId: Int? = null
    var reachable: Set<Pos> = emptySet()
        set(value) { field = value; reachableCells = value.toTypedArray() }
    var targetChances: Map<Int, Int> = emptyMap()
    var targetObjectiveChances: Map<Int, Int> = emptyMap()
    var abilityCells: Set<Pos> = emptySet()
        set(value) { field = value; abilityCellsSnapshot = value.toTypedArray() }
    var abilityCenter: Pos? = null
    var abilityRadius: Int = 1
    var abilityTint: Int = Palette.AMBER
    /** Objectif (terminal non piraté ou relais actif) actionnable par l'opérateur sélectionné. */
    var interactObjectivePos: Pos? = null
    var onCellTap: ((Pos) -> Unit)? = null

    private val extractionCells = ArrayList<Pos>()
    private var reachableCells: Array<Pos> = emptyArray()
    private var abilityCellsSnapshot: Array<Pos> = emptyArray()

    private var cell = 40f
    private var originX = 0f
    private var originY = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val density = resources.displayMetrics.density

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    private val tinyText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val shotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shotText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    private var shotEvent: ShotEvent? = null
    private var shotProgress = 0f
    private var shotAnimator: ValueAnimator? = null
    private val path = Path()
    private val rect = RectF()
    private val rect2 = RectF()
    private var backgroundGradient: LinearGradient? = null
    private var dashCell = Float.NaN
    private var extractionDash: DashPathEffect? = null
    private var interactionDash: DashPathEffect? = null
    private var targetEnemyDash: DashPathEffect? = null
    private var targetObjectiveDash: DashPathEffect? = null
    private var selectedDash: DashPathEffect? = null
    private var hiddenPlayerDash: DashPathEffect? = null
    private val glyphBuffer = CharArray(1)
    private val chanceBuffer = CharArray(4)
    private val textLabelBuffer = CharArray(32)

    private data class BiomePalette(
        val floorA: Int, val floorB: Int, val grid: Int, val void: Int,
        val wallSide: Int, val wallTop: Int, val cover: Int, val coverTop: Int,
        val accent: Int
    )

    private fun palette(biome: Biome): BiomePalette = when (biome) {
        Biome.STATION -> STATION_PALETTE
        Biome.COLONY -> COLONY_PALETTE
        Biome.HIVE -> HIVE_PALETTE
    }

    private fun computeLayout() {
        val map = engine?.state?.map ?: return
        if (width == 0 || height == 0) return
        val margin = context.dp(9f).toFloat()
        cell = min((width - margin * 2) / map.width, (height - margin * 2) / map.height)
        originX = (width - map.width * cell) / 2f
        originY = (height - map.height * cell) / 2f
        if (cell != dashCell) {
            dashCell = cell
            extractionDash = DashPathEffect(floatArrayOf(cell * 0.12f, cell * 0.09f), 0f)
            interactionDash = DashPathEffect(floatArrayOf(cell * 0.16f, cell * 0.09f), 0f)
            targetEnemyDash = DashPathEffect(floatArrayOf(cell * 0.14f, cell * 0.08f), 0f)
            targetObjectiveDash = DashPathEffect(floatArrayOf(cell * 0.13f, cell * 0.08f), 0f)
            selectedDash = DashPathEffect(floatArrayOf(cell * 0.13f, cell * 0.07f), cell * 0.06f)
            hiddenPlayerDash = DashPathEffect(floatArrayOf(cell * 0.09f, cell * 0.06f), 0f)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backgroundGradient = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            Color.rgb(5, 8, 14), Color.rgb(9, 15, 24), Shader.TileMode.CLAMP)
        computeLayout()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (shotAnimator?.isRunning == true) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = event.x; downY = event.y; moved = false; return true }
            MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(event.x - downX) > touchSlop || kotlin.math.abs(event.y - downY) > touchSlop) moved = true
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    cellAt(event.x, event.y)?.let { pos ->
                        performClick()
                        onCellTap?.invoke(pos)
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDetachedFromWindow() {
        cancelShotAnimation()
        super.onDetachedFromWindow()
    }

    /** Trace un tir (projectile, impact et résultat) puis rend la main au contrôleur. */
    fun animateShot(event: ShotEvent, onFinished: (() -> Unit)? = null) {
        shotAnimator?.cancel()
        shotEvent = event
        shotProgress = 0f
        var cancelled = false
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SHOT_ANIMATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener {
                shotProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (shotAnimator === animation) {
                        shotAnimator = null
                        shotEvent = null
                        shotProgress = 0f
                        invalidate()
                    }
                    if (!cancelled) onFinished?.invoke()
                }
            })
        }
        shotAnimator = animator
        animator.start()
        invalidate()
    }

    /**
     * Enchaîne les animations de tirs dans l'ordre chronologique, puis rend la main.
     * Toute annulation (fermeture d'écran, issue de bataille) interrompt la séquence.
     */
    fun animateShots(events: List<ShotEvent>, onFinished: (() -> Unit)? = null) {
        if (events.isEmpty()) {
            onFinished?.invoke()
            return
        }
        fun play(index: Int) {
            if (index >= events.size) {
                onFinished?.invoke()
                return
            }
            animateShot(events[index]) { play(index + 1) }
        }
        play(0)
    }

    fun cancelShotAnimation() {
        val animator = shotAnimator
        shotAnimator = null
        animator?.cancel()
        shotEvent = null
        shotProgress = 0f
        invalidate()
    }

    fun cellAt(px: Float, py: Float): Pos? {
        val map = engine?.state?.map ?: return null
        val (x, y) = cellIndexAt(px, py, originX, originY, cell) ?: return null
        val pos = Pos(x, y)
        return if (map.inBounds(pos)) pos else null
    }

    fun cellCenter(pos: Pos): Pair<Float, Float> =
        Pair(originX + (pos.x + 0.5f) * cell, originY + (pos.y + 0.5f) * cell)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        computeLayout()
        val eng = engine ?: return
        val state = eng.state
        val map = state.map
        val pal = palette(map.biome)

        val gradient = backgroundGradient
        if (gradient != null) {
            fill.shader = gradient
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
            fill.shader = null
        } else {
            fill.color = Color.rgb(5, 8, 14)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        }

        // Cadre extérieur
        val pad = cell * 0.26f
        rect.set(originX - pad, originY - pad, originX + map.width * cell + pad, originY + map.height * cell + pad)
        fill.color = Color.argb(170, 6, 12, 19)
        canvas.drawRoundRect(rect, cell * 0.35f, cell * 0.35f, fill)
        stroke.color = Color.argb(95, 79, 227, 232)
        stroke.strokeWidth = density * 1.3f
        canvas.drawRoundRect(rect, cell * 0.35f, cell * 0.35f, stroke)

        // Tuiles
        for (y in 0 until map.height) for (x in 0 until map.width) {
            drawTile(canvas, x, y, map.get(x, y), pal)
        }

        drawExtraction(canvas, eng)
        drawReachability(canvas)
        drawAbilityOverlay(canvas)
        drawObjectives(canvas, eng)
        drawInteractionHighlight(canvas, eng)
        drawTargetRings(canvas, eng)
        drawUnits(canvas, eng)
        drawTargetBadges(canvas, eng)

        // Grille par-dessus, très discrète
        stroke.color = Color.argb(34, 150, 200, 230)
        stroke.strokeWidth = 1f
        for (x in 0..map.width) {
            canvas.drawLine(originX + x * cell, originY, originX + x * cell, originY + map.height * cell, stroke)
        }
        for (y in 0..map.height) {
            canvas.drawLine(originX, originY + y * cell, originX + map.width * cell, originY + y * cell, stroke)
        }
        drawLegend(canvas, eng)
        drawShot(canvas)
    }

    private fun drawShot(canvas: Canvas) {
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
            ev.objective && ev.killed -> labelLen = appendText(textLabelBuffer, 0, "RELAIS DÉTRUIT")
            ev.objective && ev.hit -> {
                labelLen = appendText(textLabelBuffer, 0, "RELAIS -")
                labelLen = appendInt(textLabelBuffer, labelLen, ev.damage)
            }
            ev.objective -> labelLen = appendText(textLabelBuffer, 0, "RATÉ")
            !ev.hit -> labelLen = appendText(textLabelBuffer, 0, "RATÉ")
            ev.shielded && ev.damage == 0 -> labelLen = appendText(textLabelBuffer, 0, "ABSORBÉ")
            ev.killed && ev.shielded -> labelLen = appendText(textLabelBuffer, 0, "ÉLIMINÉ · BOUCLIER")
            ev.killed -> labelLen = appendText(textLabelBuffer, 0, "ÉLIMINÉ")
            ev.shielded -> {
                labelLen = appendInt(textLabelBuffer, appendText(textLabelBuffer, 0, "-"), ev.damage)
                labelLen = appendText(textLabelBuffer, labelLen, " PV · BOUCLIER")
            }
            ev.critical -> {
                labelLen = appendText(textLabelBuffer, 0, "CRITIQUE -")
                labelLen = appendInt(textLabelBuffer, labelLen, ev.damage)
            }
            else -> {
                labelLen = appendInt(textLabelBuffer, appendText(textLabelBuffer, 0, "-"), ev.damage)
                labelLen = appendText(textLabelBuffer, labelLen, " PV")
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

    private fun appendText(buffer: CharArray, offset: Int, text: String): Int {
        var p = offset
        for (i in 0 until text.length) buffer[p++] = text[i]
        return p
    }

    private fun appendInt(buffer: CharArray, offset: Int, value: Int): Int {
        var p = offset
        if (value < 0) {
            buffer[p++] = '-'
            return appendInt(buffer, p, -value)
        }
        if (value >= 10) p = appendInt(buffer, p, value / 10)
        buffer[p++] = (48 + value % 10).toChar()
        return p
    }

    private fun drawTile(canvas: Canvas, x: Int, y: Int, tile: Tile, pal: BiomePalette) {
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

    private fun drawTileHp(canvas: Canvas, tile: Tile, left: Float, top: Float, bottomAlign: Boolean) {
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

    private fun drawRubble(canvas: Canvas, left: Float, top: Float, pal: BiomePalette) {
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

    private fun extractionHasCell(x: Int, y: Int): Boolean {
        for (i in 0 until extractionCells.size) {
            val p = extractionCells[i]
            if (p.x == x && p.y == y) return true
        }
        return false
    }

    private fun drawExtraction(canvas: Canvas, eng: BattleEngine) {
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

    private fun drawReachability(canvas: Canvas) {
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

    private fun drawAbilityOverlay(canvas: Canvas) {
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

    private fun drawObjectives(canvas: Canvas, eng: BattleEngine) {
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
                    val labelLen = appendInt(textLabelBuffer, appendText(textLabelBuffer, 0, "R"), obj.id + 1)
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
                canvas.drawText(if (obj.hacked) "PIRATÉ" else "TERMINAL", cx, cy + cell * 0.5f, tinyText)
            }
        }
    }

    /**
     * Surligne l'objectif actionnable par l'opérateur sélectionné : halo ambre, cadre pointillé,
     * coins renforcés et badge PIRATER / SABOTER au-dessus de la case.
     */
    private fun drawInteractionHighlight(canvas: Canvas, eng: BattleEngine) {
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
            obj.isTerminal && !obj.hacked -> "PIRATER"
            obj.isActiveRelay -> "SABOTER"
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

    private fun drawTargetRings(canvas: Canvas, eng: BattleEngine) {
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

    private fun drawUnits(canvas: Canvas, eng: BattleEngine) {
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
                    canvas.drawText("CAM", cx, cy + radius + cell * 0.18f, tinyText)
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

    private fun accentFor(unit: GameUnit): Int {
        if (unit.team == Team.ENEMY) return enemyAccent(unit.archetype)
        return classAccent(unit.cls)
    }

    private fun classColor(cls: UnitClass?): Int = classAccent(cls)

    private fun drawClassGlyph(canvas: Canvas, unit: GameUnit, cx: Float, cy: Float, r: Float, accent: Int, alpha: Int) {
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

    private fun drawStatusBadges(canvas: Canvas, eng: BattleEngine, unit: GameUnit, cx: Float, cy: Float, radius: Float) {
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

    private fun drawTargetBadges(canvas: Canvas, eng: BattleEngine) {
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

    private fun drawChanceBadge(canvas: Canvas, cx: Float, cy: Float, chance: Int, color: Int) {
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

    private fun drawLegend(canvas: Canvas, eng: BattleEngine) {
        val y = height.toFloat() - context.dp(5f)
        tinyText.textAlign = Paint.Align.LEFT
        tinyText.textSize = context.sp(9f)
        tinyText.color = withAlpha(Palette.MUTED, 185)
        val text = "◆ DEMI-COUVERT +20   ⬟ COUVERT LOURD +35   ● EXPLOSIF"
        canvas.drawText(text, originX, y, tinyText)
        tinyText.textAlign = Paint.Align.CENTER
    }

    companion object {
        private const val SHOT_ANIMATION_MS = 650L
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
