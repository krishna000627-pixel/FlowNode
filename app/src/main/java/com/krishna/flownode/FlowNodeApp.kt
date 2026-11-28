package com.krishna.flownode

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class FlowNodeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "FlowNode Automations",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Alerts and automation outputs from FlowNode" }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    ENGINE_CHANNEL_ID,
                    "FlowNode 24/7 Engine",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Keeps non-root background triggers active" }
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "flownode_automations"
        const val ENGINE_CHANNEL_ID = "flownode_engine_service"
    }
}
