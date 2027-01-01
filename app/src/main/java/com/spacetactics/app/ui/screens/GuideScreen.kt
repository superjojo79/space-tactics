package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.AppScreen
import com.spacetactics.app.ui.*

internal class GuideScreen(private val activity: MainActivity) {
    fun show() {
        with(activity) {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18f), dp(10f), dp(18f), dp(8f))
            }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            root.addView(top)
            val back = HudButton(this, activity.getString(R.string.guide_menu), HudButton.Kind.GHOST) { showMainMenu() }.apply {
                tag = "btn_guide_back"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                minimumHeight = dp(30f)
                setPadding(dp(9f), dp(4f), dp(9f), dp(4f))
            }
            top.addView(back)
            top.addView(hSpace(10))
            top.addView(heading(activity.getString(R.string.guide_tutoriel_legende), 22f))
            top.addView(hSpace(10))
            top.addView(
                label(activity.getString(R.string.guide_tous_les_elements_du_jeu_du_plateau), 10.5f, Palette.MUTED, bold = true, letterSpacing = 0.05f),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { gravity = Gravity.END }
            )
            root.addView(vSpace(6))
            val scroll = ScrollView(this).apply {
                isVerticalScrollBarEnabled = false
                isFillViewport = true
            }
            scroll.addView(GuideContent.build(this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            setScreen(root, AppScreen.GUIDE)

        }
    }

}
