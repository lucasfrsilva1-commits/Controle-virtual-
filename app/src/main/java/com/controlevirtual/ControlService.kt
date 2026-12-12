package com.controlevirtual

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/** Modo completo (precisa da Acessibilidade ligada). */
class ControlService : AccessibilityService() {

    private var ui: FloatingPanel? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onServiceConnected() {
        super.onServiceConnected()
        // se o modo simples estava ligado, desliga para não ter duas bolinhas
        stopService(Intent(this, SimpleService::class.java))
        getSharedPreferences("ctrl", MODE_PRIVATE).edit().putBoolean("simple", false).apply()
        val p = FloatingPanel(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, this)
        p.show()
        ui = p
    }

    override fun onUnbind(intent: Intent?): Boolean {
        ui?.hide(); ui = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ui?.hide(); ui = null
        super.onDestroy()
    }
}
