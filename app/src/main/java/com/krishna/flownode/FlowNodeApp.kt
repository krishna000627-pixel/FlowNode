package com.krishna.flownode

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class FlowNodeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FlowNode Automations",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts and automation outputs from FlowNode"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "flownode_automations"
    }
}
