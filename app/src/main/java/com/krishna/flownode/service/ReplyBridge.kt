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
    val remoteInput: RemoteInput,
    val timestamp: Long = System.currentTimeMillis()
)

object ReplyBridge {
    private val handles = ConcurrentHashMap<String, ReplyHandle>()

    fun put(handle: ReplyHandle) {
        handles[handle.key] = handle
        // Keep map bounded
        if (handles.size > 40) {
            val oldest = handles.values.minByOrNull { it.timestamp }?.key
            if (oldest != null) handles.remove(oldest)
        }
    }

    fun sendDirectReply(context: Context, key: String, replyText: String): Boolean {
        val handle = handles[key] ?: return false
        if (replyText.isBlank()) return false
        return runCatching {
            val fillIn = Intent()
            val bundle = Bundle().apply {
                putCharSequence(handle.remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(handle.remoteInput), fillIn, bundle)
            handle.pendingIntent.send(context, 0, fillIn)
            true
        }.getOrDefault(false)
    }
}
