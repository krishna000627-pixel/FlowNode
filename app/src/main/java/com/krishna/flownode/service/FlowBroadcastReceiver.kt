package com.krishna.flownode.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.ScheduleWorker
import com.krishna.flownode.engine.WorkflowEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class FlowBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = WorkflowRepository(context.applicationContext)
                val engine = WorkflowEngine(context.applicationContext, repo)
                val active = repo.loadWorkflows().filter { it.isActive }

                when (action) {
                    Intent.ACTION_BOOT_COMPLETED -> {
                        if (repo.keepAliveEnabled) {
                            runCatching { FlowKeepAliveService.start(context.applicationContext) }
                        }
                        active.forEach { wf ->
                            ScheduleWorker.syncSchedule(context.applicationContext, wf)
                            if (wf.nodes.any { it.typeId == "trigger_power_boot" }) {
                                engine.execute(wf, triggerSource = "Boot")
                            }
                        }
                    }

                    Telephony.Sms.Intents.SMS_RECEIVED_ACTION -> {
                        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                        val sender = msgs.firstOrNull()?.displayOriginatingAddress.orEmpty()
                        val body = msgs.joinToString("") { it.displayMessageBody.orEmpty() }
                        val payload = JsonObject(
                            mapOf(
                                "sender" to JsonPrimitive(sender),
                                "text" to JsonPrimitive(body),
                                "timestamp" to JsonPrimitive(System.currentTimeMillis())
                            )
                        ).toString()

                        active.forEach { wf ->
                            val matches = wf.nodes.any { node ->
                                if (node.typeId != "trigger_sms_received") return@any false
                                val sf = node.params["senderFilter"].orEmpty()
                                val kw = node.params["keyword"].orEmpty()
                                (sf.isBlank() || sender.contains(sf, ignoreCase = true)) &&
                                    (kw.isBlank() || body.contains(kw, ignoreCase = true))
                            }
                            if (matches) {
                                engine.execute(wf, triggerSource = "SMS ($sender)", overrideInputJson = payload)
                            }
                        }
                    }

                    Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_POWER_DISCONNECTED,
                    Intent.ACTION_BATTERY_LOW -> {
                        val evt = when (action) {
                            Intent.ACTION_POWER_CONNECTED -> "power_connected"
                            Intent.ACTION_POWER_DISCONNECTED -> "power_disconnected"
                            else -> "battery_low"
                        }
                        val payload = JsonObject(mapOf("powerEvent" to JsonPrimitive(evt))).toString()
                        active.forEach { wf ->
                            if (wf.nodes.any { it.typeId == "trigger_battery_level" }) {
                                engine.execute(wf, triggerSource = "Power ($evt)", overrideInputJson = payload)
                            }
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
