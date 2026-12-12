package com.controlevirtual

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

/**
 * Bolinha flutuante + painel. Serve para os dois modos:
 * - com Acessibilidade (a11y != null): tem Voltar, Recentes, setas, Energia etc.
 * - modo simples (a11y == null): só volume, Início e lista de apps.
 */
class FloatingPanel(
    private val ctx: Context,
    private val windowType: Int,
    private val a11y: AccessibilityService?
) {
    private var wm: WindowManager? = null
    private var box: LinearLayout? = null
    private var panel: View? = null
    private var params: WindowManager.LayoutParams? = null

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun show(): Boolean {
        if (box != null) return true
        try {
            val w = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm = w
            val sp = ctx.getSharedPreferences("ctrl", Context.MODE_PRIVATE)

            val b = LinearLayout(ctx)
            b.orientation = LinearLayout.VERTICAL

            val bubble = TextView(ctx)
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
                windowType,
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
            return true
        } catch (_: Exception) {
            box = null
            return false
        }
    }

    fun hide() {
        try { box?.let { wm?.removeView(it) } } catch (_: Exception) {}
        box = null
        panel = null
    }

    private var savedX = 0
    private var savedY = 0

    private fun togglePanel(content: (() -> View)? = null) {
        val b = box ?: return
        val p = params ?: return
        val wasOpen = panel != null
        panel?.let { b.removeView(it) }
        panel = null
        if (wasOpen && content == null) {
            // fechou: volta a bolinha para onde estava
            p.x = savedX; p.y = savedY
            try { wm?.updateViewLayout(b, p) } catch (_: Exception) {}
            return
        }
        if (!wasOpen) { savedX = p.x; savedY = p.y }
        // antes de abrir, afasta da borda para o painel caber inteiro
        val dm = ctx.resources.displayMetrics
        p.x = minOf(p.x, maxOf(0, dm.widthPixels - dp(310)))
        p.y = minOf(p.y, maxOf(0, dm.heightPixels - dp(330)))
        try { wm?.updateViewLayout(b, p) } catch (_: Exception) {}
        val pn = (content ?: { buildPanel() })()
        panel = pn
        b.addView(pn)
    }

    private fun chip(text: String, onClick: () -> Unit): TextView {
        val t = TextView(ctx)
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
        val r = LinearLayout(ctx)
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
            (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                .adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
        } catch (_: Exception) {}
    }

    private fun home() {
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }

    private fun swipe(fx1: Float, fy1: Float, fx2: Float, fy2: Float) {
        val s = a11y ?: return
        try {
            val dm = ctx.resources.displayMetrics
            val path = Path()
            path.moveTo(dm.widthPixels * fx1, dm.heightPixels * fy1)
            path.lineTo(dm.widthPixels * fx2, dm.heightPixels * fy2)
            val g = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 250))
                .build()
            s.dispatchGesture(g, null, null)
        } catch (_: Exception) {}
    }

    private fun global(action: Int) { a11y?.performGlobalAction(action) }

    private fun buildApps(): View {
        val pm = ctx.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(q, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        for (a in apps) {
            col.addView(chip(a.loadLabel(pm).toString()) {
                try {
                    val i = pm.getLaunchIntentForPackage(a.activityInfo.packageName)
                    if (i != null) ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
                togglePanel()
            }, LinearLayout.LayoutParams(dp(220), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
        }
        val sv = ScrollView(ctx)
        sv.addView(col)

        val wrap = LinearLayout(ctx)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.setPadding(dp(6), dp(6), dp(6), dp(6))
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#D9101820"))
        bg.cornerRadius = dp(14).toFloat()
        wrap.background = bg
        wrap.addView(sv, LinearLayout.LayoutParams(dp(236), dp(250)))
        wrap.addView(row(chip("← Painel") { togglePanel { buildPanel() } }))
        return wrap
    }

    private fun buildPanel(): View {
        val pn = LinearLayout(ctx)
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
        if (a11y != null) {
            pn.addView(row(
                chip("Voltar") { global(AccessibilityService.GLOBAL_ACTION_BACK) },
                chip("Início") { global(AccessibilityService.GLOBAL_ACTION_HOME) },
                chip("Recentes") { global(AccessibilityService.GLOBAL_ACTION_RECENTS) }
            ))
            pn.addView(row(
                chip("▲") { swipe(0.5f, 0.35f, 0.5f, 0.7f) },
                chip("▼") { swipe(0.5f, 0.7f, 0.5f, 0.35f) },
                chip("◀") { swipe(0.3f, 0.5f, 0.7f, 0.5f) },
                chip("▶") { swipe(0.7f, 0.5f, 0.3f, 0.5f) }
            ))
            pn.addView(row(
                chip("Energia") { global(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG) },
                chip("Avisos") { global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) },
                chip("Print") { global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) }
            ))
            pn.addView(row(chip("Apps") { togglePanel { buildApps() } }, chip("Fechar") { togglePanel() }))
        } else {
            pn.addView(row(
                chip("Início") { home() },
                chip("Apps") { togglePanel { buildApps() } },
                chip("Fechar") { togglePanel() }
            ))
        }
        return pn
    }
}
