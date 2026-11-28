package com.krishna.flownode.service

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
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
import java.util.concurrent.ConcurrentHashMap

class FlowNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentMessages = ConcurrentHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        lastStatus = "Listener connected & watching notifications"
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        instance = null
        lastStatus = "Listener disconnected — tap Rebind"
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == applicationContext.packageName) return

        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        // Collect actions from both standard notification.actions AND WearableExtender FIRST
        val allActions = mutableListOf<Notification.Action>()
        notif.actions?.let { allActions.addAll(it) }
        runCatching {
            val wearable = Notification.WearableExtender(notif)
            allActions.addAll(wearable.actions)
        }

        val replyAction = allActions.firstOrNull { act ->
            !act.remoteInputs.isNullOrEmpty() && act.actionIntent != null
        }

        // Only skip FLAG_GROUP_SUMMARY if it has NO RemoteInput reply action!
        val isGroupSummary = (notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (isGroupSummary && replyAction == null) return

        val extras = notif.extras ?: return
        val (sender, text) = extractMessage(extras)
        if (text.isBlank()) return

        // Ignore self-sent messages echoed by WhatsApp after Direct Reply
        if (sender.equals("You", ignoreCase = true) || sender.equals("Me", ignoreCase = true)) return

        // 5-second dedupe so WhatsApp notification updates don't double-fire
        val dedupeKey = "$pkg|$sender|$text"
        val now = System.currentTimeMillis()
        val prevTime = recentMessages[dedupeKey]
        if (prevTime != null && now - prevTime < 5_000L) return
        recentMessages[dedupeKey] = now
        if (recentMessages.size > 60) {
            recentMessages.entries.removeIf { now - it.value > 15_000L }
        }

        var replyKey = ""
        if (replyAction != null) {
            val ris = replyAction.remoteInputs
            val primary = ris?.firstOrNull()
            if (primary != null && replyAction.actionIntent != null) {
                replyKey = "reply_${sbn.key}_${now}"
                ReplyBridge.put(
                    ReplyHandle(
                        key = replyKey,
                        packageName = pkg,
                        sender = sender,
                        pendingIntent = replyAction.actionIntent,
                        remoteInputs = ris,
                        primaryInput = primary
                    )
                )
            }
        }

        lastCaptured = "$pkg · $sender: ${text.take(60)} (Reply=${if (replyKey.isNotEmpty()) "YES" else "NO"})"

        val payload = JsonObject(
            mapOf(
                "packageName" to JsonPrimitive(pkg),
                "sender" to JsonPrimitive(sender),
                "text" to JsonPrimitive(text),
                "replyKey" to JsonPrimitive(replyKey),
                "hasReplyAction" to JsonPrimitive(replyKey.isNotEmpty()),
                "timestamp" to JsonPrimitive(now)
            )
        ).toString()

        scope.launch {
            val repo = WorkflowRepository(applicationContext)
            val engine = WorkflowEngine(applicationContext, repo)
            val activeWorkflows = repo.loadWorkflows().filter { it.isActive }

            var triggeredCount = 0
            for (wf in activeWorkflows) {
                val matched = wf.nodes.any { node ->
                    when (node.typeId) {
                        "trigger_whatsapp_msg" -> {
                            val pkgFilter = node.params["packageFilter"].orEmpty()
                            val senderFilter = node.params["senderFilter"].orEmpty()
                            val textFilter = node.params["containsText"].orEmpty()
                            val isWa = pkg.contains("whatsapp", ignoreCase = true)
                            val pkgOk = pkgFilter.isBlank() || pkg.contains(pkgFilter, ignoreCase = true) || (pkgFilter.contains("whatsapp", true) && isWa)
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
                        else -> if (node.typeId.startsWith("trigger_custom_") && node.params["eventSource"].equals("notification", true)) {
                            val pkgF = node.params["matchPackage"].orEmpty()
                            val txtF = node.params["matchContains"].orEmpty()
                            (pkgF.isBlank() || pkg.contains(pkgF, true)) && (txtF.isBlank() || text.contains(txtF, true))
                        } else false
                    }
                }
                if (matched) {
                    triggeredCount++
                    lastStatus = "Triggered '${wf.name}' for $sender"
                    engine.execute(wf, triggerSource = "Notification ($pkg)", overrideInputJson = payload)
                }
            }

            if (triggeredCount == 0 && pkg.contains("whatsapp", ignoreCase = true)) {
                lastStatus = "WhatsApp seen from $sender, but no ACTIVE WhatsApp workflow (turn toggle ACTIVE in Workflows)"
            }
        }
    }

    private fun extractMessage(extras: Bundle): Pair<String, String> {
        val fallbackSender = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()

        @Suppress("DEPRECATION")
        val msgParcels: Array<Parcelable>? = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (!msgParcels.isNullOrEmpty()) {
            val lastBundle = msgParcels.lastOrNull() as? Bundle
            val msgText = lastBundle?.getCharSequence("text")?.toString().orEmpty()
            val personName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                (lastBundle?.getParcelable("sender_person") as? Person)?.name?.toString()
            } else null
            val msgSender = personName?.takeIf { it.isNotBlank() }
                ?: lastBundle?.getCharSequence("sender")?.toString()?.takeIf { it.isNotBlank() }
                ?: fallbackSender
            if (msgText.isNotBlank()) {
                return msgSender to msgText
            }
        }

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        return fallbackSender to (bigText.ifBlank { normalText })
    }

    companion object {
        @Volatile
        var instance: FlowNotificationListenerService? = null

        @Volatile
        var lastCaptured: String = "None yet"

        @Volatile
        var lastStatus: String = "Waiting for notifications..."

        fun requestRebindSafe(context: Context) {
            runCatching {
                requestRebind(ComponentName(context, FlowNotificationListenerService::class.java))
            }
        }
    }
}
