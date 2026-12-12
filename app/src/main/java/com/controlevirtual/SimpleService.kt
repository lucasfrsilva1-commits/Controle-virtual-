package com.controlevirtual

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.view.WindowManager

/** Modo simples: não precisa de Acessibilidade, só da permissão "aparecer sobre outros apps". */
class SimpleService : Service() {

    private var ui: FloatingPanel? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel("ctrl", "Controle Virtual", NotificationManager.IMPORTANCE_MIN)
            )
            val n = Notification.Builder(this, "ctrl")
                .setContentTitle("Controle Virtual ligado")
                .setSmallIcon(R.drawable.ic_launcher)
                .build()
            startForeground(7, n)
        } catch (_: Exception) {}
        if (ui == null) {
            val p = FloatingPanel(this, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            if (p.show()) ui = p
        }
        return START_STICKY
    }

    override fun onDestroy() {
        ui?.hide(); ui = null
        super.onDestroy()
    }
}
