package com.headswap.desk.dex

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.headswap.desk.AppLog
import com.headswap.desk.CallAction
import com.headswap.desk.CarLifeState
import com.headswap.desk.PhoneCallControls
import com.headswap.desk.aa.CallStateSource
import com.headswap.desk.embed.EmbeddedSessionRegistry

/** DB-P08: the Android call state of the live CarLife session; IDLE when no session reports one. */
object DesktopCallState {
    @Volatile var state: Int = CallStateSource.IDLE
        private set

    fun update(value: Int) { state = value }
    fun clear() { state = CallStateSource.IDLE }
}

/** What the call overlay shows. It carries no caller detail: no number, name or photo. */
internal data class CallOverlayContent(val title: String, val actions: List<CallAction>)

internal object CallOverlayPolicy {
    /** Accept first, end/reject last, so the destructive action is never the first target. */
    private val ORDER = listOf(CallAction.ACCEPT, CallAction.END, CallAction.REJECT)

    fun content(state: Int, offered: Set<CallAction>, overlayAllowed: Boolean, desktopLive: Boolean,
        displayId: Int, ownsParent: Boolean): CallOverlayContent? {
        if (!overlayAllowed || !desktopLive || displayId <= 0 || !ownsParent || offered.isEmpty()) return null
        val title = when (state) {
            CallStateSource.RINGING -> "Incoming call"
            CallStateSource.OFFHOOK -> "Call in progress"
            else -> return null
        }
        return CallOverlayContent(title, ORDER.filter { it in offered })
    }

    fun label(action: CallAction): String = when (action) {
        CallAction.ACCEPT -> "Accept"
        CallAction.REJECT -> "Decline"
        CallAction.END -> "End call"
    }
}

/**
 * A small, non-focusable bar at the top of the owned CarLife display while a call can be
 * controlled. It does not take focus or cover the workspace beyond its own bounds, and it
 * disappears when the call ends, the session ends or the user withdraws a permission.
 */
internal class DesktopCallOverlay(context: Context) : AutoCloseable {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val controls = PhoneCallControls(app)
    private var manager: WindowManager? = null
    private var bar: LinearLayout? = null
    private var displayId = -1
    private var shown: CallOverlayContent? = null
    private var density = 1f
    private var failedDisplay = -1
    @Volatile private var closed = false

    private val tick = object : Runnable {
        override fun run() {
            if (closed) return
            reconcile()
            main.postDelayed(this, 250)
        }
    }

    fun start() { main.removeCallbacks(tick); main.post(tick) }

    private fun reconcile() {
        val id = DexState.displayId
        val state = DesktopCallState.state
        val enabled = DexPrefs(app).callControls
        val content = CallOverlayPolicy.content(state, controls.offered(state, enabled), Settings.canDrawOverlays(app),
            DexState.running && CarLifeState.running, id, EmbeddedSessionRegistry.ownsParentDisplay(id))
        if (content == null) { detach(); if (id != failedDisplay) failedDisplay = -1; return }
        if (id == failedDisplay) return
        if (displayId != id) {
            detach()
            val display = app.getSystemService(DisplayManager::class.java).getDisplay(id)
            if (display == null || !display.isValid) return
            try {
                val ctx = app.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
                manager = ctx.getSystemService(WindowManager::class.java)
                density = ctx.resources.displayMetrics.density.coerceAtLeast(0.5f)
                displayId = id
            } catch (error: RuntimeException) {
                AppLog.i("calls: overlay unavailable: ${error.javaClass.simpleName}", false)
                failedDisplay = id
                detach()
                return
            }
        }
        if (content != shown || bar == null) render(content)
    }

    private fun render(content: CallOverlayContent) {
        val wm = manager ?: return
        val display = app.getSystemService(DisplayManager::class.java).getDisplay(displayId) ?: return
        val ctx = app.createDisplayContext(display)
        bar?.let { runCatching { wm.removeViewImmediate(it) } }
        val root = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Color.rgb(23, 32, 46)) }
            elevation = dp(8).toFloat()
            setPadding(dp(14), dp(6), dp(8), dp(6))
        }
        root.addView(TextView(ctx).apply {
            text = content.title
            textSize = 20f
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(12) })
        for (action in content.actions) {
            root.addView(Button(ctx).apply {
                text = CallOverlayPolicy.label(action)
                isAllCaps = false
                textSize = 18f
                setTextColor(Color.WHITE)
                minWidth = dp(112)
                backgroundTintList = android.content.res.ColorStateList.valueOf(
                    if (action == CallAction.ACCEPT) Color.rgb(31, 122, 76) else Color.rgb(170, 48, 48))
                setOnClickListener {
                    if (EmbeddedSessionRegistry.ownsParentDisplay(displayId))
                        controls.perform(action, DesktopCallState.state, DexPrefs(app).callControls)
                }
            }, LinearLayout.LayoutParams(-2, dp(56)).apply { marginStart = dp(6) })
        }
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(6)
            title = "DriveBridge call controls"
        }
        try {
            wm.addView(root, params)
            bar = root
            shown = content
        } catch (error: RuntimeException) {
            AppLog.i("calls: overlay view failed: ${error.javaClass.simpleName}", false)
            failedDisplay = displayId
            detach()
        }
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()

    private fun detach() {
        bar?.let { view -> runCatching { manager?.removeViewImmediate(view) } }
        bar = null
        shown = null
        manager = null
        displayId = -1
    }

    override fun close() {
        closed = true
        main.removeCallbacks(tick)
        detach()
    }
}
