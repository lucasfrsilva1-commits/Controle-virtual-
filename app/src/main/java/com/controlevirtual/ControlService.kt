package com.controlevirtual

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/** Botão flutuante com um painel de controle, desenhado por cima de qualquer tela. */
class ControlService : AccessibilityService() {

    private var wm: WindowManager? = null
    private var box: LinearLayout? = null
    private var panel: View? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onServiceConnected() {
        super.onServiceConnected()
        show()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        hide()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hide()
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun show() {
        if (box != null) return
        try {
            val w = getSystemService(WINDOW_SERVICE) as WindowManager
            wm = w
            val sp = getSharedPreferences("ctrl", MODE_PRIVATE)

            val b = LinearLayout(this)
            b.orientation = LinearLayout.VERTICAL

            val bubble = TextView(this)
            bubble.text = "☰"
            bubble.textSize = 22f
            bubble.setTextColor(Color.WHITE)
            bubble.gravity = Gravity.CENTER
            val bg = GradientDrawable()
            bg.shape = GradientDrawable.OVAL
            bg.setColor(Color.parseColor("#B33F51B5"))
            bubble.background = bg
            b.addView(bubble, LinearLayout.LayoutParams(dp(52), dp(52)))

            val p = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            )
            p.gravity = Gravity.TOP or Gravity.START
            p.x = sp.getInt("x", dp(16))
            p.y = sp.getInt("y", dp(200))
            params = p

            var downX = 0f
            var downY = 0f
            var startX = 0
            var startY = 0
            var moved = false
            bubble.setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                        if (moved) {
                            p.x = startX + dx.toInt()
                            p.y = startY + dy.toInt()
                            try { w.updateViewLayout(b, p) } catch (_: Exception) {}
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) togglePanel()
                        else sp.edit().putInt("x", p.x).putInt("y", p.y).apply()
                    }
                }
                true
            }

            w.addView(b, p)
            box = b
        } catch (_: Exception) {
        }
    }

    private fun hide() {
        try {
            box?.let { wm?.removeView(it) }
        } catch (_: Exception) {
        }
        box = null
        panel = null
    }

    private fun togglePanel() {
        val b = box ?: return
        val existing = panel
        if (existing != null) {
            b.removeView(existing)
            panel = null
            return
        }
        val pn = buildPanel()
        panel = pn
        b.addView(pn)
        // garante que o painel caiba na tela
        b.post {
            val p = params ?: return@post
            val screenH = resources.displayMetrics.heightPixels
            val screenW = resources.displayMetrics.widthPixels
            if (p.y + b.height > screenH) p.y = maxOf(0, screenH - b.height)
            if (p.x + b.width > screenW) p.x = maxOf(0, screenW - b.width)
            try { wm?.updateViewLayout(b, p) } catch (_: Exception) {}
        }
    }

    private fun chip(text: String, onClick: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 14f
        t.setTextColor(Color.WHITE)
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        t.gravity = Gravity.CENTER
        t.minWidth = dp(64)
        t.minHeight = dp(44)
        t.setPadding(dp(8), dp(6), dp(8), dp(6))
        val cb = GradientDrawable()
        cb.setColor(Color.parseColor("#E637474F"))
        cb.cornerRadius = dp(10).toFloat()
        t.background = cb
        t.setOnClickListener { onClick() }
        return t
    }

    private fun row(vararg items: TextView): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        for (i in items) {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(dp(3), dp(3), dp(3), dp(3))
            r.addView(i, lp)
        }
        return r
    }

    private fun vol(dir: Int) {
        try {
            (getSystemService(AUDIO_SERVICE) as AudioManager)
                .adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
        } catch (_: Exception) {
        }
    }

    private fun swipe(fx1: Float, fy1: Float, fx2: Float, fy2: Float) {
        try {
            val dm = resources.displayMetrics
            val path = Path()
            path.moveTo(dm.widthPixels * fx1, dm.heightPixels * fy1)
            path.lineTo(dm.widthPixels * fx2, dm.heightPixels * fy2)
            val g = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 250))
                .build()
            dispatchGesture(g, null, null)
        } catch (_: Exception) {
        }
    }

    private fun buildPanel(): View {
        val pn = LinearLayout(this)
        pn.orientation = LinearLayout.VERTICAL
        pn.setPadding(dp(6), dp(6), dp(6), dp(6))
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#D9101820"))
        bg.cornerRadius = dp(14).toFloat()
        pn.background = bg

        pn.addView(row(
            chip("Vol −") { vol(AudioManager.ADJUST_LOWER) },
            chip("Vol +") { vol(AudioManager.ADJUST_RAISE) },
            chip("Mudo") { vol(AudioManager.ADJUST_TOGGLE_MUTE) }
        ))
        pn.addView(row(
            chip("Voltar") { performGlobalAction(GLOBAL_ACTION_BACK) },
            chip("Início") { performGlobalAction(GLOBAL_ACTION_HOME) },
            chip("Recentes") { performGlobalAction(GLOBAL_ACTION_RECENTS) }
        ))
        pn.addView(row(
            chip("▲") { swipe(0.5f, 0.35f, 0.5f, 0.7f) },
            chip("▼") { swipe(0.5f, 0.7f, 0.5f, 0.35f) },
            chip("◀") { swipe(0.3f, 0.5f, 0.7f, 0.5f) },
            chip("▶") { swipe(0.7f, 0.5f, 0.3f, 0.5f) }
        ))
        pn.addView(row(
            chip("Energia") { performGlobalAction(GLOBAL_ACTION_POWER_DIALOG) },
            chip("Avisos") { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) },
            chip("Print") { performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) }
        ))
        pn.addView(row(chip("Fechar painel") { togglePanel() }))
        return pn
    }
}
