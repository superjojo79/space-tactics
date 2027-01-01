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
import com.spacetactics.app.R
import com.spacetactics.app.ui.map.*
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.battle.ShotEvent
import com.spacetactics.core.model.Pos
import kotlin.math.min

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

    internal val extractionCells = ArrayList<Pos>()
    internal var reachableCells: Array<Pos> = emptyArray()
    internal var abilityCellsSnapshot: Array<Pos> = emptyArray()

    internal var cell = 40f
    internal var originX = 0f
    internal var originY = 0f
    internal var downX = 0f
    internal var downY = 0f
    internal var moved = false
    internal val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    internal val density = resources.displayMetrics.density

    internal val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    internal val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    internal val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    internal val tinyText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    internal val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    internal val shotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    internal val shotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    internal val shotText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    internal var shotEvent: ShotEvent? = null
    internal var shotProgress = 0f
    internal var shotAnimator: ValueAnimator? = null
    internal val path = Path()
    internal val rect = RectF()
    internal val rect2 = RectF()
    internal var backgroundGradient: LinearGradient? = null
    internal var dashCell = Float.NaN
    internal var extractionDash: DashPathEffect? = null
    internal var interactionDash: DashPathEffect? = null
    internal var targetEnemyDash: DashPathEffect? = null
    internal var targetObjectiveDash: DashPathEffect? = null
    internal var selectedDash: DashPathEffect? = null
    internal var hiddenPlayerDash: DashPathEffect? = null
    internal val glyphBuffer = CharArray(1)
    internal val chanceBuffer = CharArray(4)
    internal val textLabelBuffer = CharArray(32)

    // Libellés résolus une fois : les renderers ne lisent aucune ressource dans onDraw().
    internal val camouflageLabel = context.getString(R.string.battle_map_camouflage)
    internal val interactHackLabel = context.getString(R.string.battle_map_interact_hack)
    internal val interactSabotageLabel = context.getString(R.string.battle_map_interact_sabotage)
    internal val mapLegendLabel = context.getString(R.string.battle_map_legend)
    internal val relayDestroyedLabel = context.getString(R.string.battle_map_relay_destroyed)
    internal val relayPrefixLabel = context.getString(R.string.battle_map_relay_prefix)
    internal val shotMissLabel = context.getString(R.string.battle_map_miss)
    internal val shotAbsorbedLabel = context.getString(R.string.battle_map_absorbed)
    internal val shotEliminatedShieldLabel = context.getString(R.string.battle_map_eliminated_shield)
    internal val shotEliminatedLabel = context.getString(R.string.battle_map_eliminated)
    internal val shotHpShieldLabel = context.getString(R.string.battle_map_hp_shield)
    internal val shotCritPrefixLabel = context.getString(R.string.battle_map_crit_prefix)
    internal val shotHpSuffixLabel = context.getString(R.string.battle_map_hp_suffix)
    internal val relayBadgePrefixLabel = context.getString(R.string.battle_r)
    internal val relayHackedLabel = context.getString(R.string.battle_map_relay_hacked)
    internal val terminalLabel = context.getString(R.string.battle_map_terminal)

    private val tileRenderer = TileRenderer(this)
    private val objectiveRenderer = ObjectiveRenderer(this)
    private val unitRenderer = UnitRenderer(this)
    private val targetRenderer = TargetRenderer(this)
    private val shotRenderer = ShotRenderer(this)

    internal fun computeLayout() {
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

        // Tuiles et couches tactiques, déléguées à des renderers persistants.
        tileRenderer.drawTiles(canvas, map)
        tileRenderer.drawExtraction(canvas, eng)
        targetRenderer.drawReachability(canvas)
        targetRenderer.drawAbilityOverlay(canvas)
        objectiveRenderer.drawObjectives(canvas, eng)
        targetRenderer.drawInteractionHighlight(canvas, eng)
        targetRenderer.drawTargetRings(canvas, eng)
        unitRenderer.drawUnits(canvas, eng)
        targetRenderer.drawTargetBadges(canvas, eng)

        // Grille par-dessus, très discrète
        stroke.color = Color.argb(34, 150, 200, 230)
        stroke.strokeWidth = 1f
        for (x in 0..map.width) {
            canvas.drawLine(originX + x * cell, originY, originX + x * cell, originY + map.height * cell, stroke)
        }
        for (y in 0..map.height) {
            canvas.drawLine(originX, originY + y * cell, originX + map.width * cell, originY + y * cell, stroke)
        }
        targetRenderer.drawLegend(canvas, eng)
        shotRenderer.drawShot(canvas)
    }

    /**
     * Surligne l'objectif actionnable par l'opérateur sélectionné : halo ambre, cadre pointillé,
     * coins renforcés et badge PIRATER / SABOTER au-dessus de la case.
     */

    companion object {
        private const val SHOT_ANIMATION_MS = 650L
    }
}
