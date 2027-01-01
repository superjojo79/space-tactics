package com.spacetactics.app.ui.battle

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.LinearLayout
import android.widget.TextView
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.dp
import com.spacetactics.app.ui.roundedBg
import com.spacetactics.app.ui.withAlpha

internal class ActionTile(
    context: Context,
    tagName: String,
    private val accent: Int,
    onTap: () -> Unit
) : LinearLayout(context) {
    private val titleView: TextView
    private val detailView: TextView

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        minimumHeight = context.dp(62f)
        setPadding(context.dp(4f), context.dp(5f), context.dp(4f), context.dp(5f))
        tag = tagName
        titleView = TextView(context).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            letterSpacing = 0.03f
            includeFontPadding = false
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.9f)
        }
        detailView = TextView(context).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.2f)
            setLineSpacing(0f, 0.98f)
        }
        addView(titleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(detailView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(2f)
        })
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onTap()
        }
    }

    fun bind(title: String, detail: String, enabled: Boolean, active: Boolean = false) {
        isEnabled = enabled
        titleView.text = title
        detailView.text = detail
        val fill = when {
            active -> blend(accent, Palette.BG, 0.24f)
            enabled -> Palette.PANEL_LIGHT
            else -> Color.rgb(10, 17, 26)
        }
        val border = when {
            active -> accent
            enabled -> withAlpha(accent, 135)
            else -> Color.rgb(27, 42, 56)
        }
        background = context.roundedBg(fill, 9f, border, if (active) 1.7f else 1f)
        titleView.setTextColor(when {
            active -> accent
            enabled -> Palette.TEXT
            else -> Palette.DIM
        })
        detailView.setTextColor(when {
            active -> Palette.TEXT
            enabled -> Palette.MUTED
            else -> Color.rgb(151, 124, 99)
        })
    }

    private fun blend(foreground: Int, background: Int, ratio: Float): Int {
        val r = (Color.red(foreground) * ratio + Color.red(background) * (1f - ratio)).toInt()
        val g = (Color.green(foreground) * ratio + Color.green(background) * (1f - ratio)).toInt()
        val b = (Color.blue(foreground) * ratio + Color.blue(background) * (1f - ratio)).toInt()
        return Color.rgb(r, g, b)
    }
}
