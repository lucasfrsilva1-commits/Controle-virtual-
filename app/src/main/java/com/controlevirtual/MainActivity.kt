package com.controlevirtual

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

class LockScroll(c: android.content.Context) : ScrollView(c) {
    var locked = false
    override fun onInterceptTouchEvent(e: MotionEvent) = if (locked) false else super.onInterceptTouchEvent(e)
    override fun onTouchEvent(e: MotionEvent) = if (locked) false else super.onTouchEvent(e)
}

@SuppressLint("MissingPermission", "ClickableViewAccessibility")
class MainActivity : Activity() {

    private lateinit var hid: HidController
    private lateinit var status: TextView
    private val sv by lazy { LockScroll(this) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: String, r: Int = 12): GradientDrawable =
        GradientDrawable().apply { setColor(Color.parseColor(color)); cornerRadius = dp(r).toFloat() }

    /** Botão que "segura" enquanto o dedo está em cima (igual tecla de verdade). */
    private fun key(text: String, color: String = "#37474F", down: () -> Unit, up: () -> Unit = {}): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 18f
        t.setTextColor(Color.WHITE)
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        t.gravity = Gravity.CENTER
        t.background = shape(color)
        t.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { v.parent.requestDisallowInterceptTouchEvent(true); v.alpha = 0.6f; down() }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.alpha = 1f; up() }
            }
            true
        }
        return t
    }

    private fun tapKeyBtn(text: String, color: String = "#37474F", action: () -> Unit) =
        key(text, color, { action() })

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun dpadBtn(text: String, usage: Int, color: String = "#3F51B5"): TextView {
        var repeat: Runnable? = null
        return key(text, color, {
            hid.tapConsumer(usage)
            val r = object : Runnable {
                override fun run() { hid.tapConsumer(usage); handler.postDelayed(this, 130) }
            }
            repeat = r
            handler.postDelayed(r, 450)
        }, {
            repeat?.let { handler.removeCallbacks(it) }
            repeat = null
        })
    }

    private fun okBtn(): TextView = tapKeyBtn("OK", "#2E7D32") {
        // 0 = Enter (padrão), 1 = Selecionar (controle remoto), 2 = Enter do teclado numérico
        when (getSharedPreferences("ctrl", MODE_PRIVATE).getInt("okMode", 0)) {
            1 -> hid.tapConsumer(0x41)
            2 -> hid.tapKey(0x58)
            else -> hid.tapKey(0x28)
        }
    }

    private fun holdMedia(text: String, usage: Int) =
        key(text, "#37474F", { hid.consumerDown(usage) }, { hid.consumerUp() })

    private fun row(vararg items: View, h: Int = 60): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        for (i in items) {
            val lp = LinearLayout.LayoutParams(0, dp(h), 1f)
            lp.setMargins(dp(4), dp(4), dp(4), dp(4))
            r.addView(i, lp)
        }
        return r
    }

    private fun spacer(): View = View(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#101820")

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), dp(16), dp(12), dp(24))
        col.setBackgroundColor(Color.parseColor("#101820"))

        status = TextView(this)
        status.textSize = 16f
        status.setTextColor(Color.WHITE)
        status.setTypeface(null, android.graphics.Typeface.BOLD)
        status.text = "Iniciando..."
        status.setPadding(dp(4), 0, dp(4), dp(6))
        col.addView(status)

        // conexão
        val bConn = Button(this); bConn.text = "Escolher projetor"; bConn.isAllCaps = false
        bConn.setOnClickListener { chooseHost() }
        val bVis = Button(this); bVis.text = "Parear (ficar visível)"; bVis.isAllCaps = false
        bVis.setOnClickListener {
            startActivity(
                Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 180)
            )
        }
        val bLock = Button(this); bLock.text = "🔓 Rolar"; bLock.isAllCaps = false
        bLock.setOnClickListener {
            sv.locked = !sv.locked
            bLock.text = if (sv.locked) "🔒 Travada" else "🔓 Rolar"
        }
        col.addView(row(bConn, bVis, bLock, h = 52))

        // energia: liga/desliga
        col.addView(row(
            tapKeyBtn("⏻ Ligar / Desligar", "#C62828") { hid.tapConsumer(0x30) },
            tapKeyBtn("⏻ Power (sistema)", "#8E0000") { hid.tapPower() },
            h = 64
        ))

        // setas + OK
        col.addView(row(spacer(), dpadBtn("▲", 0x42), spacer(), h = 72))
        col.addView(row(dpadBtn("◀", 0x44), okBtn(), dpadBtn("▶", 0x45), h = 72))
        col.addView(row(spacer(), dpadBtn("▼", 0x43), spacer(), h = 72))
        val bOk = Button(this); bOk.isAllCaps = false
        val sp0 = getSharedPreferences("ctrl", MODE_PRIVATE)
        val okNames = arrayOf("Enter", "Selecionar", "Enter numérico")
        fun okText() = "OK usa: " + okNames[sp0.getInt("okMode", 0)] + " (toque para trocar)"
        bOk.text = okText()
        bOk.setOnClickListener {
            sp0.edit().putInt("okMode", (sp0.getInt("okMode", 0) + 1) % okNames.size).apply()
            bOk.text = okText()
        }
        col.addView(bOk)

        // navegação
        col.addView(row(
            tapKeyBtn("Voltar") { hid.tapConsumer(0x224) },
            tapKeyBtn("Início") { hid.tapConsumer(0x223) },
            tapKeyBtn("Menu") { hid.tapConsumer(0x40) }
        ))

        // volume
        col.addView(row(
            holdMedia("Vol −", 0xEA),
            tapKeyBtn("Mudo") { hid.tapConsumer(0xE2) },
            holdMedia("Vol +", 0xE9)
        ))

        // mídia + energia
        col.addView(row(
            tapKeyBtn("⏮") { hid.tapConsumer(0xB6) },
            tapKeyBtn("⏯") { hid.tapConsumer(0xCD) },
            tapKeyBtn("⏭") { hid.tapConsumer(0xB5) }
        ))

        // mouse
        col.addView(label("Mouse (arraste = mover, toque = clicar)"))
        val pad = LinearLayout(this)
        pad.orientation = LinearLayout.HORIZONTAL
        val touchpad = View(this)
        touchpad.background = shape("#1C2833", 14)
        val scroll = TextView(this)
        scroll.text = "↕"
        scroll.textSize = 20f
        scroll.setTextColor(Color.WHITE)
        scroll.gravity = Gravity.CENTER
        scroll.background = shape("#263238", 14)
        pad.addView(touchpad, LinearLayout.LayoutParams(0, dp(260), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        pad.addView(scroll, LinearLayout.LayoutParams(dp(56), dp(260)).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        col.addView(pad)
        setupTouchpad(touchpad)
        setupScroll(scroll)
        col.addView(row(
            tapKeyBtn("Clique") { hid.click(1) },
            tapKeyBtn("Clique direito") { hid.click(2) }
        ))

        // texto
        col.addView(label("Digitar no projetor"))
        val et = EditText(this)
        et.setTextColor(Color.WHITE)
        et.setHintTextColor(Color.GRAY)
        et.hint = "Escreva aqui"
        et.background = shape("#1C2833", 10)
        et.setPadding(dp(12), dp(10), dp(12), dp(10))
        col.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        col.addView(row(
            tapKeyBtn("Enviar texto", "#2E7D32") { hid.typeText(et.text.toString()); et.setText("") },
            tapKeyBtn("Apagar") { hid.tapKey(0x2A) },
            tapKeyBtn("Esc") { hid.tapKey(0x29) },
            tapKeyBtn("Tab") { hid.tapKey(0x2B) }
        ))

        sv.setBackgroundColor(Color.parseColor("#101820"))
        sv.addView(col)
        setContentView(sv)

        hid = HidController(this) { msg -> runOnUiThread { status.text = msg } }
        hid.onReady = { runOnUiThread { autoConnect() } }
        ensurePermissions()
    }

    private fun label(t: String) = TextView(this).apply {
        text = t
        textSize = 13f
        setTextColor(Color.parseColor("#B0BEC5"))
        setPadding(dp(4), dp(10), dp(4), dp(2))
    }

    // ---- touchpad ----
    private fun setupTouchpad(v: View) {
        var lx = 0f; var ly = 0f; var sx = 0f; var sy = 0f; var t0 = 0L; var moved = false
        var remX = 0f; var remY = 0f
        var vx = 0f; var vy = 0f; var lt = 0L
        var glide: Runnable? = null

        fun move(dx: Float, dy: Float) {
            val sp = kotlin.math.sqrt(dx * dx + dy * dy)
            val k = 2.2f + minOf(sp / 6f, 5f)          // quanto mais rápido, mais longe vai
            remX += dx * k; remY += dy * k
            val ix = remX.toInt(); val iy = remY.toInt()
            remX -= ix; remY -= iy
            if (ix != 0 || iy != 0) hid.mouse(0, ix, iy)
        }

        v.setOnTouchListener { vv, e ->
            if (e.action == MotionEvent.ACTION_DOWN) vv.parent.requestDisallowInterceptTouchEvent(true)
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    glide?.let { handler.removeCallbacks(it) }
                    lx = e.x; ly = e.y; sx = e.x; sy = e.y; t0 = e.eventTime; lt = e.eventTime
                    moved = false; vx = 0f; vy = 0f
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.x - lx; val dy = e.y - ly
                    val dt = maxOf(1L, e.eventTime - lt).toFloat()
                    vx = dx / dt * 16f; vy = dy / dt * 16f   // movimento por "quadro"
                    move(dx, dy)
                    lx = e.x; ly = e.y; lt = e.eventTime
                    if (abs(e.x - sx) > dp(8) || abs(e.y - sy) > dp(8)) moved = true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && e.eventTime - t0 < 250) hid.click(1)
                    else if (abs(vx) + abs(vy) > 4f) {
                        // deslize: o cursor continua andando e vai freando
                        var gx = vx; var gy = vy
                        val g = object : Runnable {
                            override fun run() {
                                move(gx, gy)
                                gx *= 0.92f; gy *= 0.92f
                                if (abs(gx) + abs(gy) > 0.8f) handler.postDelayed(this, 16)
                            }
                        }
                        glide = g
                        handler.post(g)
                    }
                }
            }
            true
        }
    }

    private fun setupScroll(v: View) {
        var ly = 0f
        v.setOnTouchListener { vv, e ->
            if (e.action == MotionEvent.ACTION_DOWN) vv.parent.requestDisallowInterceptTouchEvent(true)
            when (e.action) {
                MotionEvent.ACTION_DOWN -> ly = e.y
                MotionEvent.ACTION_MOVE -> {
                    val d = e.y - ly
                    if (abs(d) > dp(14)) {
                        hid.mouse(0, 0, 0, if (d > 0) -1 else 1)
                        ly = e.y
                    }
                }
            }
            true
        }
    }

    // ---- conexão ----
    private fun ensurePermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            val need = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
                .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (need.isNotEmpty()) {
                requestPermissions(need.toTypedArray(), 1)
                return
            }
        }
        hid.start()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res.all { it == PackageManager.PERMISSION_GRANTED }) hid.start()
        else status.text = "Precisa da permissão de Bluetooth"
    }

    private fun autoConnect() {
        val last = getSharedPreferences("ctrl", MODE_PRIVATE).getString("host", null) ?: return
        val d = hid.adapter?.bondedDevices?.firstOrNull { it.address == last } ?: return
        hid.connect(d)
    }

    private fun chooseHost() {
        val list = hid.adapter?.bondedDevices?.toList() ?: emptyList()
        if (list.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Nenhum aparelho pareado")
                .setMessage("Toque em \"Parear (ficar visível)\" e, no projetor, procure o Bluetooth e escolha este celular.")
                .setPositiveButton("OK", null).show()
            return
        }
        val names = list.map { (it.name ?: "Sem nome") + "\n" + it.address }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Escolha o projetor")
            .setItems(names) { _, i ->
                getSharedPreferences("ctrl", MODE_PRIVATE).edit().putString("host", list[i].address).apply()
                hid.connect(list[i])
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun onDestroy() {
        hid.stop()
        super.onDestroy()
    }
}
