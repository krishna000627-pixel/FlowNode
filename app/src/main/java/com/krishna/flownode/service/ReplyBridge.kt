package com.krishna.flownode.service

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import java.util.concurrent.ConcurrentHashMap

data class ReplyHandle(
    val key: String,
    val packageName: String,
    val sender: String,
    val pendingIntent: PendingIntent,
    val remoteInputs: Array<RemoteInput>,
    val primaryInput: RemoteInput,
    val timestamp: Long = System.currentTimeMillis()
)

object ReplyBridge {
    private val handles = ConcurrentHashMap<String, ReplyHandle>()

    fun put(handle: ReplyHandle) {
        handles[handle.key] = handle
        if (handles.size > 40) {
            val oldest = handles.values.minByOrNull { it.timestamp }?.key
            if (oldest != null) handles.remove(oldest)
        }
    }

    fun sendDirectReply(context: Context, key: String, replyText: String): Pair<Boolean, String> {
        val handle = handles[key] ?: return false to "No reply handle found (enable Notification Listener or ensure notification has Reply action)"
        if (replyText.isBlank()) return false to "Reply text is empty"
        return runCatching {
            val fillIn = Intent().apply {
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            }
            val bundle = Bundle().apply {
                putCharSequence(handle.primaryInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(handle.remoteInputs, fillIn, bundle)
            handle.pendingIntent.send(context, 0, fillIn)
            true to "Sent direct reply to ${handle.sender}"
        }.getOrElse { e ->
            false to "Direct reply error: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
