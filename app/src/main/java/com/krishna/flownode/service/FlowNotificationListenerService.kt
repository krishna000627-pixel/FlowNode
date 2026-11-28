package com.krishna.flownode.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.WorkflowEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class FlowNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == applicationContext.packageName) return

        val extras = sbn.notification.extras
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (text.isBlank()) return

        // Extract RemoteInput direct-reply handle if present (WhatsApp, Telegram, Instagram, SMS)
        var replyKey = ""
        sbn.notification.actions?.forEach { action ->
            val ri = action.remoteInputs?.firstOrNull()
            if (ri != null && action.actionIntent != null) {
                replyKey = "reply_${sbn.key}_${System.currentTimeMillis()}"
                ReplyBridge.put(
                    ReplyHandle(
                        key = replyKey,
                        packageName = pkg,
                        sender = sender,
                        pendingIntent = action.actionIntent,
                        remoteInput = ri
                    )
                )
            }
        }

        val payload = JsonObject(
            mapOf(
                "packageName" to JsonPrimitive(pkg),
                "sender" to JsonPrimitive(sender),
                "text" to JsonPrimitive(text),
                "replyKey" to JsonPrimitive(replyKey),
                "hasReplyAction" to JsonPrimitive(replyKey.isNotEmpty()),
                "timestamp" to JsonPrimitive(System.currentTimeMillis())
            )
        ).toString()

        scope.launch {
            val repo = WorkflowRepository(applicationContext)
            val engine = WorkflowEngine(applicationContext, repo)
            val activeWorkflows = repo.loadWorkflows().filter { it.isActive }

            for (wf in activeWorkflows) {
                val matched = wf.nodes.any { node ->
                    when (node.typeId) {
                        "trigger_whatsapp_msg" -> {
                            val pkgFilter = node.params["packageFilter"].orEmpty()
                            val senderFilter = node.params["senderFilter"].orEmpty()
                            val textFilter = node.params["containsText"].orEmpty()
                            val pkgOk = pkgFilter.isBlank() || pkg.contains(pkgFilter, ignoreCase = true) || pkg == "com.whatsapp.w4b"
                            val senderOk = senderFilter.isBlank() || sender.contains(senderFilter, ignoreCase = true)
                            val textOk = textFilter.isBlank() || text.contains(textFilter, ignoreCase = true)
                            pkgOk && senderOk && textOk
                        }
                        "trigger_notification" -> {
                            val pkgFilter = node.params["packageFilter"].orEmpty()
                            val titleFilter = node.params["titleContains"].orEmpty()
                            val textFilter = node.params["textContains"].orEmpty()
                            (pkgFilter.isBlank() || pkg.contains(pkgFilter, ignoreCase = true)) &&
                                (titleFilter.isBlank() || sender.contains(titleFilter, ignoreCase = true)) &&
                                (textFilter.isBlank() || text.contains(textFilter, ignoreCase = true))
                        }
                        else -> false
                    }
                }
                if (matched) {
                    engine.execute(wf, triggerSource = "Notification ($pkg)", overrideInputJson = payload)
                }
            }
        }
    }

    companion object {
        @Volatile
        var instance: FlowNotificationListenerService? = null
    }
}
