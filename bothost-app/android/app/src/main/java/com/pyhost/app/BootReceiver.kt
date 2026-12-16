package com.pyhost.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (c.getSharedPreferences("pyhost", Context.MODE_PRIVATE).getString("mode", "") == "local") c.startForegroundService(Intent(c, BotService::class.java))
        }
    }
}
