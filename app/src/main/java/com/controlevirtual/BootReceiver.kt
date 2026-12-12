package com.controlevirtual

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        val on = c.getSharedPreferences("ctrl", Context.MODE_PRIVATE).getBoolean("simple", false)
        if (on && Settings.canDrawOverlays(c)) {
            try { c.startForegroundService(Intent(c, SimpleService::class.java)) } catch (_: Exception) {}
        }
    }
}
