package com.controlevirtual

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var hist: TextView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float = 16f, bold: Boolean = false, color: String = "#222222") =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(Color.parseColor(color))
            if (bold) setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(4))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(24), dp(20), dp(24))

        col.addView(label("Controle Virtual", 28f, true))
        status = label("", 20f, true)
        col.addView(status)
        hist = label("", 12f)
        col.addView(hist)

        col.addView(label("Opção 1 — Modo simples (recomendado)", 18f, true))
        col.addView(
            label(
                "1) Toque em \"Ligar modo simples\".\n" +
                        "2) Se pedir, ligue \"Permitir sobre outros apps\" para o Controle Virtual e volte.\n" +
                        "3) Toque de novo em \"Ligar modo simples\". Aparece a bolinha."
            )
        )
        val simple = Button(this)
        simple.text = "Ligar modo simples"
        simple.isAllCaps = false
        simple.setOnClickListener { startSimple() }
        col.addView(simple)
        val stop = Button(this)
        stop.text = "Desligar modo simples"
        stop.isAllCaps = false
        stop.setOnClickListener {
            getSharedPreferences("ctrl", MODE_PRIVATE).edit().putBoolean("simple", false).apply()
            stopService(Intent(this, SimpleService::class.java))
            onResume()
        }
        col.addView(stop)

        col.addView(label("Opção 2 — Modo completo (só se o aparelho tiver Acessibilidade)", 18f, true))
        col.addView(
            label(
                "Toque em \"Abrir Acessibilidade\", procure \"Controle Flutuante\" e ligue a chave. " +
                        "Libera também Voltar, Recentes, setas e Energia."
            )
        )
        val open = Button(this)
        open.text = "Abrir Acessibilidade"
        open.isAllCaps = false
        open.setOnClickListener { openAccessibility() }
        col.addView(open)

        col.addView(label("Teste de ADB pela rede", 18f, true))
        val adbRes = label("Toque para ver se o projetor aceita ADB pelo Wi-Fi (porta 5555).", 14f)
        val adb = Button(this)
        adb.text = "Testar ADB pela rede"
        adb.isAllCaps = false
        adb.setOnClickListener {
            adbRes.text = "Testando..."
            Thread {
                val sb = StringBuilder()
                val hosts = mutableListOf("127.0.0.1")
                try {
                    for (ni in java.net.NetworkInterface.getNetworkInterfaces()) for (a in ni.inetAddresses)
                        if (!a.isLoopbackAddress && a is java.net.Inet4Address) hosts.add(a.hostAddress!!)
                } catch (_: Exception) {}
                for (h in hosts) {
                    var ok = false
                    try {
                        java.net.Socket().use { it.connect(java.net.InetSocketAddress(h, 5555), 1500); ok = true }
                    } catch (_: Exception) {}
                    sb.append(if (ok) "✔ ABERTA em $h:5555\n" else "✖ fechada em $h:5555\n")
                }
                runOnUiThread { adbRes.text = sb.toString() }
            }.start()
        }
        col.addView(adb)
        col.addView(adbRes)

        col.addView(label("O que o painel faz", 18f, true))
        col.addView(
            label(
                "• Vol − / Vol + / Mudo\n" +
                        "• Início e lista de Apps (nos dois modos)\n" +
                        "• Só no modo completo: Voltar, Recentes,\n" +
                        "• Setas ▲ ▼ ◀ ▶: rolam a tela (não são teclas de verdade)\n" +
                        "• Energia: abre o menu de desligar/reiniciar, se o aparelho tiver\n" +
                        "• Avisos e Print\n\n" +
                        "Para desligar: use \"Desligar modo simples\" ou desligue na Acessibilidade.", 15f
            )
        )

        val sv = ScrollView(this)
        sv.addView(col)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        val cn = ComponentName(this, ControlService::class.java).flattenToString()
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.contains(cn) == true
        val sOn = getSharedPreferences("ctrl", MODE_PRIVATE).getBoolean("simple", false)
        val ok = on || sOn
        status.text = if (on) "✔ ATIVO (modo completo)" else if (sOn) "✔ ATIVO (modo simples)" else "✖ Desligado"
        status.setTextColor(Color.parseColor(if (ok) "#2E7D32" else "#C62828"))
        try {
            val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
            val last = am.getHistoricalProcessExitReasons(packageName, 0, 3)
            val names = mapOf(
                1 to "saiu sozinho", 2 to "fechado pelo sistema", 3 to "erro (sinal)", 4 to "erro (crash)",
                5 to "erro (travou)", 6 to "sistema (sem memória)", 7 to "Android matou (permissão)",
                8 to "memória baixa", 9 to "app fechado pelo usuário", 10 to "mudou permissão",
                11 to "usuário parou", 12 to "dependência", 13 to "outros", 14 to "erro (zigoto)",
                15 to "interrompido"
            )
            hist.text = if (last.isEmpty()) "Último fechamento do app: nenhum registro"
            else "Últimos fechamentos do app:\n" + last.joinToString("\n") {
                "• " + (names[it.reason] ?: "motivo ${it.reason}") + " — " + (it.description ?: "")
            }
        } catch (_: Exception) {
            hist.text = ""
        }
    }

    private fun startSimple() {
        if (!Settings.canDrawOverlays(this)) {
            val tries = listOf(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS),
                Intent(Settings.ACTION_APPLICATION_SETTINGS)
            )
            for (i in tries) {
                try {
                    startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    Toast.makeText(this, "Ligue a permissão para o Controle Virtual e volte.", Toast.LENGTH_LONG).show()
                    return
                } catch (_: Exception) {
                }
            }
            Toast.makeText(this, "Este aparelho não tem a tela dessa permissão.", Toast.LENGTH_LONG).show()
            return
        }
        getSharedPreferences("ctrl", MODE_PRIVATE).edit().putBoolean("simple", true).apply()
        try {
            val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        } catch (_: Exception) {}
        try { startForegroundService(Intent(this, SimpleService::class.java)) } catch (_: Exception) {}
        onResume()
        Toast.makeText(this, "Bolinha ligada!", Toast.LENGTH_SHORT).show()
    }

    private fun openAccessibility() {
        val tries = listOf(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.accessibility.AccessibilitySettings")),
            Intent().setComponent(ComponentName("com.android.tv.settings", "com.android.tv.settings.accessibility.AccessibilityActivity")),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (i in tries) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, "Não consegui abrir as configurações.", Toast.LENGTH_LONG).show()
    }
}
