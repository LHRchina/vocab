package com.picwords.app.playback

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.net.toUri
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The line being heard, drawn over whatever else is on the screen, the home screen or another app. It takes
 * the permission to draw over other apps (see [allowed]); it can be dragged up and down, and tapping it
 * brings the app back.
 */
class FloatingSubtitle(private val context: Context, private val onOpen: () -> Unit) {
    private val manager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    private var root: ViewGroup? = null
    private var line: TextView? = null
    private var translation: TextView? = null
    private var params: WindowManager.LayoutParams? = null

    private var shown = false
    /** Whether the user moved the window, which keeps it where they put it. */
    private var placed = false

    private var downY = 0f
    private var startY = 0
    private var dragging = false

    /** Whether the app may draw over other apps, without which no window is shown. */
    fun allowed(): Boolean = Settings.canDrawOverlays(context)

    /** Puts the line up, or changes it when it is up; nothing is shown without the permission. */
    fun show(text: String, translated: String) {
        if (!allowed()) {
            hide()
            return
        }
        val view = root ?: build()
        val window = params ?: return
        if (line?.text?.toString() != text) line?.text = text
        translation?.let {
            if (it.text?.toString() != translated) it.text = translated
            it.visibility = if (translated.isBlank()) View.GONE else View.VISIBLE
        }
        if (shown) return
        try {
            manager.addView(view, window)
        } catch (_: WindowManager.BadTokenException) {
            return
        } catch (_: SecurityException) {
            return
        }
        shown = true
        // The window's height is known only after layout, so it drops near the bottom on its first showing.
        view.post {
            if (shown && !placed) {
                window.y = defaultY(view.height)
                move(view, window)
            }
        }
    }

    fun hide() {
        if (!shown) return
        root?.let { runCatching { manager.removeView(it) } }
        shown = false
    }

    private fun build(): ViewGroup {
        val card = OverlayCard(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0xEB1C2026.toInt())
                setStroke(dp(1), 0x2AFFFFFF)
            }
            elevation = dp(6).toFloat()
            setPadding(dp(16), dp(11), dp(16), dp(11))
            isFocusable = false
        }
        line = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            setLineSpacing(0f, 1.15f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
        }
        translation = TextView(context).apply {
            setTextColor(0xFFD0D8E0.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        card.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(line)
                addView(
                    translation,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(4)
                    },
                )
            },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        val view = FrameLayout(context).apply {
            setPadding(dp(12), 0, dp(12), 0)
            addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            y = (usableHeight() * 0.72f).roundToInt()
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        }
        root = view
        return view
    }

    /** Handles vertical drag to move the overlay and tap to open the app, while satisfying view accessibility. */
    private inner class OverlayCard(context: Context) : FrameLayout(context) {
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val view = root ?: return false
            val window = params ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    startY = window.y
                    dragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val moved = event.rawY - downY
                    if (dragging || abs(moved) > slop) {
                        dragging = true
                        window.y = (startY + moved).toInt().coerceIn(topLimit(), bottomLimit(view.height))
                        move(view, window)
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        placed = true
                    } else {
                        performClick()
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) placed = true
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun performClick(): Boolean {
            super.performClick()
            onOpen()
            return true
        }
    }

    private fun move(view: View, window: WindowManager.LayoutParams) {
        runCatching { manager.updateViewLayout(view, window) }
    }

    private fun dp(value: Int) = (value * density).roundToInt()

    private fun topLimit() = dp(8)

    /** Available vertical span inside system bars where the overlay can sit. */
    private fun usableHeight(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = manager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
            return (metrics.bounds.height() - insets.top - insets.bottom).coerceAtLeast(dp(200))
        }
        return context.resources.displayMetrics.heightPixels
    }

    /** The lowest the window's top can be: its bottom edge a little above the navigation bar. */
    private fun bottomLimit(height: Int) = (usableHeight() - height - dp(16)).coerceAtLeast(topLimit())

    /** Default resting spot: near the lower quarter of the screen, clear of the bottom dock. */
    private fun defaultY(height: Int) = (usableHeight() - height - dp(96)).coerceIn(topLimit(), bottomLimit(height))

    companion object {
        /** Opens the system settings screen where the user grants "Display over other apps" to PicWords. */
        fun permissionIntent(context: Context): Intent =
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
    }
}
