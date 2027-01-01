package com.spacetactics.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import com.spacetactics.core.model.DeterministicRng
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.UnitClass
import kotlin.math.max

object Palette {
    val BG = Color.rgb(7, 11, 18)
    val BG_DEEP = Color.rgb(4, 7, 12)
    val PANEL = Color.rgb(13, 22, 34)
    val PANEL_LIGHT = Color.rgb(20, 34, 50)
    val PANEL_HOVER = Color.rgb(25, 42, 61)
    val CYAN = Color.rgb(79, 227, 232)
    val CYAN_DARK = Color.rgb(22, 93, 108)
    val AMBER = Color.rgb(245, 184, 75)
    val RED = Color.rgb(255, 96, 96)
    val GREEN = Color.rgb(113, 230, 162)
    val VIOLET = Color.rgb(168, 134, 255)
    val TEXT = Color.rgb(230, 241, 248)
    val MUTED = Color.rgb(130, 153, 173)
    val DIM = Color.rgb(83, 104, 124)
    val BORDER = Color.rgb(36, 58, 78)
}

fun classAccent(cls: UnitClass?): Int = when (cls) {
    UnitClass.ASSAULT -> Color.rgb(255, 146, 86)
    UnitClass.MARKSMAN -> Palette.CYAN
    UnitClass.TECHNICIAN -> Palette.GREEN
    UnitClass.SCOUT -> Palette.VIOLET
    UnitClass.VOID_RAVAGER -> Color.rgb(235, 105, 170)
    UnitClass.VOID_SPITTER -> Color.rgb(110, 220, 190)
    UnitClass.VOID_WEAVER -> Color.rgb(165, 145, 255)
    UnitClass.VOID_STALKER -> Color.rgb(205, 125, 255)
    UnitClass.CINDER_BREACHER -> Color.rgb(255, 150, 70)
    UnitClass.CINDER_SHARPSHOOTER -> Color.rgb(255, 200, 90)
    UnitClass.CINDER_SAPPER -> Color.rgb(200, 175, 120)
    UnitClass.CINDER_RAIDER -> Color.rgb(255, 110, 110)
    null -> Palette.TEXT
}

fun enemyAccent(archetype: EnemyArchetype?): Int = when (archetype) {
    EnemyArchetype.SPECTER, EnemyArchetype.HUMAN_SPEC_OPS -> Palette.VIOLET
    EnemyArchetype.COLOSSUS, EnemyArchetype.HUMAN_COMMANDER, EnemyArchetype.CINDER_COMMANDER,
    EnemyArchetype.LEGION_SNIPER, EnemyArchetype.HUMAN_SNIPER -> Palette.AMBER
    EnemyArchetype.LEGION_HEAVY, EnemyArchetype.HUMAN_HEAVY -> Color.rgb(255, 135, 84)
    else -> Palette.RED
}

fun Context.dp(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

fun Context.sp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

fun withAlpha(color: Int, alpha: Int): Int =
    Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

/**
 * Fond arrondi (éventuellement dégradé) calibré sur la densité du [Context] appelant.
 * La densité provient toujours du contexte de l'activité appelante, ce qui respecte les
 * surcharges de configuration (densité, écran, multi-fenêtres).
 */
fun Context.roundedBg(
    color: Int,
    radiusDp: Float,
    strokeColor: Int = Color.TRANSPARENT,
    strokeDp: Float = 1f,
    topColor: Int? = null
): GradientDrawable {
    val density = resources.displayMetrics.density
    fun px(value: Float): Int = (value * density + 0.5f).toInt()
    val drawable = GradientDrawable()
    drawable.shape = GradientDrawable.RECTANGLE
    drawable.cornerRadius = px(radiusDp).toFloat()
    if (topColor != null) {
        drawable.colors = intArrayOf(topColor, color)
        drawable.orientation = GradientDrawable.Orientation.TOP_BOTTOM
    } else {
        drawable.setColor(color)
    }
    if (strokeColor != Color.TRANSPARENT) drawable.setStroke(max(1, px(strokeDp)), strokeColor)
    return drawable
}

fun Context.label(
    value: String,
    sizeSp: Float = 13f,
    color: Int = Palette.TEXT,
    bold: Boolean = false,
    condensed: Boolean = false,
    mono: Boolean = false,
    letterSpacing: Float = 0f
): TextView = TextView(this).apply {
    text = value
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color)
    typeface = when {
        mono -> Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
        condensed -> Typeface.create("sans-serif-condensed", if (bold) Typeface.BOLD else Typeface.NORMAL)
        bold -> Typeface.create("sans-serif", Typeface.BOLD)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }
    this.letterSpacing = letterSpacing
    includeFontPadding = false
}

fun Context.heading(value: String, sizeSp: Float = 20f, color: Int = Palette.TEXT): TextView =
    label(value, sizeSp, color, bold = true, condensed = true, letterSpacing = 0.035f)

fun Context.muted(value: String, sizeSp: Float = 12f, color: Int = Palette.MUTED): TextView =
    label(value, sizeSp, color)

fun Context.vSpace(heightDp: Int): Space = Space(this).apply {
    layoutParams = LinearLayout.LayoutParams(1, dp(heightDp.toFloat()))
}

fun Context.hSpace(widthDp: Int): Space = Space(this).apply {
    layoutParams = LinearLayout.LayoutParams(dp(widthDp.toFloat()), 1)
}

fun Context.panel(radiusDp: Float = 12f, color: Int = Palette.PANEL, stroke: Int = Palette.BORDER): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = this@panel.roundedBg(color, radiusDp, stroke)
        setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
    }

class HudButton(
    context: Context,
    label: String,
    kind: Kind = Kind.SECONDARY,
    private val onTap: () -> Unit
) : TextView(context) {
    enum class Kind { PRIMARY, SECONDARY, DANGER, GHOST, SELECTED }

    private var kind: Kind = kind

    init {
        text = label
        gravity = Gravity.CENTER
        isAllCaps = false
        isClickable = true
        isFocusable = true
        includeFontPadding = false
        maxLines = 2
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (kind == Kind.PRIMARY) 14.5f else 12.5f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        letterSpacing = 0.025f
        minimumHeight = context.dp(40f)
        setPadding(context.dp(10f), context.dp(7f), context.dp(10f), context.dp(7f))
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onTap()
        }
        applyStyle()
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        applyStyle()
    }

    /** Change l'apparence du bouton sans reconstruire la vue (sélection de chips en place). */
    fun setKind(newKind: Kind) {
        if (kind == newKind) return
        kind = newKind
        applyStyle()
    }

    private fun applyStyle() {
        val c = context
        when (kind) {
            Kind.PRIMARY -> {
                background = c.roundedBg(Palette.CYAN_DARK, 10f, Palette.CYAN, 1.2f, Palette.CYAN_DARK)
                setTextColor(Palette.TEXT)
                if (isEnabled) background = c.roundedBg(Palette.CYAN, 10f, Palette.CYAN, 1f, Color.rgb(120, 244, 247)).also {
                    // Dégradé cyan sombre vers cyan lisible, texte foncé
                    it.colors = intArrayOf(Palette.CYAN, Color.rgb(40, 176, 190))
                    it.orientation = GradientDrawable.Orientation.TOP_BOTTOM
                }
                setTextColor(Palette.BG_DEEP)
            }
            Kind.SECONDARY -> {
                background = c.roundedBg(Palette.PANEL_LIGHT, 10f, Palette.BORDER, 1.2f)
                setTextColor(Palette.TEXT)
            }
            Kind.DANGER -> {
                background = c.roundedBg(Color.rgb(58, 22, 27), 10f, Palette.RED, 1.2f)
                setTextColor(Color.rgb(255, 205, 205))
            }
            Kind.GHOST -> {
                background = c.roundedBg(Color.TRANSPARENT, 10f, Palette.BORDER, 1f)
                setTextColor(Palette.MUTED)
            }
            Kind.SELECTED -> {
                background = c.roundedBg(Color.rgb(20, 58, 70), 10f, Palette.CYAN, 1.6f)
                setTextColor(Palette.CYAN)
            }
        }
        alpha = if (isEnabled) 1f else 0.34f
    }
}

fun Context.button(
    label: String,
    kind: HudButton.Kind = HudButton.Kind.SECONDARY,
    weight: Float = 0f,
    onClick: () -> Unit
): HudButton = HudButton(this, label, kind, onClick).apply {
    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).takeIf { weight > 0f }
        ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
}

fun Context.chip(label: String, selected: Boolean, onClick: () -> Unit): HudButton =
    HudButton(this, label, if (selected) HudButton.Kind.SELECTED else HudButton.Kind.SECONDARY, onClick).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        minimumHeight = dp(34f)
        setPadding(dp(9f), dp(5f), dp(9f), dp(5f))
        letterSpacing = 0.01f
    }

fun TextView.dim(enabled: Boolean = true): TextView = apply {
    alpha = if (enabled) 1f else 0.4f
}

/** Fond spatial sombre dessiné en Canvas, sans aucune ressource réseau. */
class StarfieldView(context: Context) : View(context) {
    private val rng = DeterministicRng(0x5EA57AC715L)
    private val stars = List(150) { Star(rng.nextDouble().toFloat(), rng.nextDouble().toFloat(), rng.nextDouble().toFloat(), rng.nextDouble().toFloat()) }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint()
    private val nebulaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val planetPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(46, 79, 227, 232)
        strokeWidth = context.dp(1.2f).toFloat()
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(14, 120, 190, 220)
        strokeWidth = 1f
    }

    private data class Star(val x: Float, val y: Float, val size: Float, val alpha: Float)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        bgPaint.shader = LinearGradient(0f, 0f, w, h, Palette.BG_DEEP, Palette.BG, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        nebulaPaint.shader = RadialGradient(w * 0.18f, h * 0.12f, w * 0.58f,
            intArrayOf(Color.argb(60, 20, 95, 120), Color.argb(20, 40, 30, 100), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, nebulaPaint)
        nebulaPaint.shader = RadialGradient(w * 0.86f, h * 0.88f, w * 0.45f,
            intArrayOf(Color.argb(52, 120, 45, 88), Color.argb(14, 40, 30, 100), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, nebulaPaint)

        for (star in stars) {
            val x = star.x * w
            val y = star.y * h
            val twinkle = 0.55f + 0.45f * ((star.alpha + star.x) % 1f)
            starPaint.color = Color.argb((40 + 150 * star.alpha * twinkle).toInt().coerceIn(20, 200), 205, 232, 245)
            canvas.drawCircle(x, y, (0.7f + star.size * 1.6f) * context.resources.displayMetrics.density, starPaint)
        }

        // Planète sombre et trajectoire orbitale discrètes.
        val planetX = w * 0.91f
        val planetY = h * 0.16f
        val planetR = h * 0.26f
        planetPaint.shader = RadialGradient(planetX - planetR * 0.35f, planetY - planetR * 0.35f, planetR * 1.5f,
            intArrayOf(Color.rgb(22, 42, 60), Color.rgb(8, 15, 24), Palette.BG_DEEP),
            floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(planetX, planetY, planetR, planetPaint)
        canvas.drawCircle(planetX, planetY, planetR + context.dp(9f), arcPaint)
        canvas.drawCircle(planetX, planetY, planetR + context.dp(24f), arcPaint)

        // Trame technique très discrète.
        val step = context.dp(36f).toFloat()
        var x = -h
        while (x < w) {
            canvas.drawLine(x, 0f, x + h, h, gridPaint)
            x += step
        }
        val vignette = Paint(Paint.ANTI_ALIAS_FLAG)
        vignette.shader = RadialGradient(w / 2f, h / 2f, max(w, h) * 0.78f,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(150, 0, 0, 0)),
            floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, vignette)
    }
}

fun progressBarDrawable(context: Context, fraction: Float, color: Int, bg: Int = Color.rgb(25, 39, 54)): GradientDrawable {
    val d = GradientDrawable()
    d.cornerRadius = context.dp(4f).toFloat()
    d.setColor(bg)
    return d
}

fun drawRoundedRect(canvas: Canvas, rect: RectF, radius: Float, paint: Paint) {
    canvas.drawRoundRect(rect, radius, radius, paint)
}
