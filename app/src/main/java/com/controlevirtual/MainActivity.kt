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

        col.addView(label("Como ativar:", 18f, true))
        col.addView(
            label(
                "1) Toque em \"Abrir Acessibilidade\" abaixo.\n" +
                        "2) Procure \"Controle Flutuante\" e abra.\n" +
                        "3) Ligue a chave e confirme.\n" +
                        "4) Pronto: aparece uma bolinha na tela. Arraste para onde quiser e toque nela para abrir o painel."
            )
        )

        val open = Button(this)
        open.text = "Abrir Acessibilidade"
        open.isAllCaps = false
        open.setOnClickListener { openAccessibility() }
        col.addView(open)

        col.addView(label("O que o painel faz", 18f, true))
        col.addView(
            label(
                "• Vol − / Vol + / Mudo\n" +
                        "• Voltar, Início e Recentes\n" +
                        "• Setas ▲ ▼ ◀ ▶: rolam a tela (não são teclas de verdade)\n" +
                        "• Energia: abre o menu de desligar/reiniciar, se o aparelho tiver\n" +
                        "• Avisos e Print\n\n" +
                        "Para desligar: volte em Acessibilidade e desligue \"Controle Flutuante\".", 15f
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
        status.text = if (on) "✔ ATIVO" else "✖ Desligado"
        status.setTextColor(Color.parseColor(if (on) "#2E7D32" else "#C62828"))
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
