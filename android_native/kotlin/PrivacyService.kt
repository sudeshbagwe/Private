package com.internal.appprivacy

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView

/**
 * Watches which app is in front. If it is on the protected list, a blur layer is
 * drawn over it. The layer lets touches through, so the app still works underneath.
 * Hold the eye button on the right edge to peek.
 *
 * The only thing read from the screen is the package name of the front app.
 */
class PrivacyService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: PrivacyService? = null
    }

    private lateinit var wm: WindowManager
    private var veil: View? = null
    private var veilParams: WindowManager.LayoutParams? = null
    private var peek: View? = null
    private var peeking = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        evaluate()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        when (event?.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> evaluate()
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        removeOverlay()
        instance = null
        return super.onUnbind(intent)
    }

    /** Called when the person changes the list, blur or pause switch. */
    fun refresh() = evaluate()

    // ---------------------------------------------------------------- logic

    private fun foregroundPackage(): String? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString()
        if (Build.VERSION.SDK_INT < 33) {
            try {
                @Suppress("DEPRECATION")
                root.recycle()
            } catch (_: Throwable) {
            }
        }
        return pkg
    }

    private fun keyboardPackage(): String? {
        val id = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?: return null
        return ComponentName.unflattenFromString(id)?.packageName
    }

    private fun evaluate() {
        val pkg = foregroundPackage() ?: return
        // The notification shade and the keyboard must not switch the blur off.
        if (pkg == "com.android.systemui" || pkg == keyboardPackage()) return

        val protect = !Prefs.paused(this) && pkg in Prefs.protectedApps(this)
        if (protect) showOverlay() else removeOverlay()
    }

    // -------------------------------------------------------------- overlay

    private fun blurSupported(): Boolean =
        Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled

    private fun showOverlay() {
        if (veil != null) {
            styleVeil(!peeking)
            return
        }
        val v = View(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        veil = v
        veilParams = lp
        styleVeil(true)
        wm.addView(v, lp)
        addPeekButton()
    }

    /** Android 12+ blurs what is behind the window. Older versions get a dark cover instead. */
    private fun styleVeil(visible: Boolean) {
        val v = veil ?: return
        val lp = veilParams ?: return
        val blur = blurSupported()
        v.setBackgroundColor(
            if (blur) Color.argb(48, 10, 14, 20) else Color.argb(244, 16, 20, 24)
        )
        if (Build.VERSION.SDK_INT >= 31) {
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            lp.blurBehindRadius = if (blur && visible) Prefs.blur(this) else 0
        }
        v.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        if (v.isAttachedToWindow) wm.updateViewLayout(v, lp)
    }

    private fun addPeekButton() {
        if (peek != null) return
        val dp = resources.displayMetrics.density
        val size = (56 * dp).toInt()

        val button = TextView(this).apply {
            text = "\uD83D\uDC41\uFE0F"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(235, 30, 41, 59))
            }
            setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        peeking = true
                        styleVeil(false)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        peeking = false
                        styleVeil(true)
                    }
                }
                true
            }
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = (6 * dp).toInt()
        }
        peek = button
        wm.addView(button, lp)
    }

    private fun removeOverlay() {
        peeking = false
        veil?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        peek?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        veil = null
        veilParams = null
        peek = null
    }
}
