package dev.glypher.app

import android.animation.ValueAnimator
import android.graphics.Rect
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.window.SplashScreenView
import androidx.core.animation.doOnEnd

/** Where Home draws the live matrix, in window pixels. Null until it has been laid out. */
internal var heroMatrix: Rect? = null

private const val ICON_CELL = 8f / 108 // one LED of the G, as a share of the icon (scripts/make-icon.py)

/**
 * The G of the splash flies up and settles on Home's matrix, LED on LED, while the page fades in
 * under it; then the live picture takes over. On any other page it just grows and fades.
 */
internal fun landOnTheMatrix(splash: SplashScreenView) {
    val icon = splash.iconView
    if (icon == null || icon.width == 0) return splash.remove()
    val at = IntArray(2).also(icon::getLocationInWindow)
    // The system's own icon lives in another surface and can't be faded, so a copy does the flying.
    val g = ImageView(splash.context).apply { setImageResource(R.drawable.ic_launcher_foreground) }
    splash.addView(g, FrameLayout.LayoutParams(icon.width, icon.height))
    g.x = at[0].toFloat(); g.y = at[1].toFloat()
    val target = heroMatrix
    val scale = if (target == null) 1.25f else target.width() / 13f / (icon.width * ICON_CELL)
    val dx = if (target == null) 0f else target.exactCenterX() - at[0] - icon.width / 2f
    val dy = if (target == null) 0f else target.exactCenterY() - at[1] - icon.height / 2f
    val ease = PathInterpolator(0.3f, 0f, 0.1f, 1f)
    splash.postOnAnimation {
        icon.visibility = View.INVISIBLE
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420
            addUpdateListener {
                val t = it.animatedFraction
                val e = ease.getInterpolation(t)
                g.translationX = at[0] + dx * e; g.translationY = at[1] + dy * e
                g.scaleX = 1 + (scale - 1) * e; g.scaleY = g.scaleX
                splash.background?.mutate()?.alpha = (255 * (1 - (t / 0.6f).coerceAtMost(1f))).toInt()
                g.alpha = 1 - ((t - 0.62f) / 0.38f).coerceIn(0f, 1f)
            }
            doOnEnd { splash.remove() }
            start()
        }
    }
}
