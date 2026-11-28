package com.krishna.flownode

import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.WorkflowEngine
import com.krishna.flownode.permissions.PermissionManager
import com.krishna.flownode.service.FlowNotificationListenerService
import com.krishna.flownode.util.ShortcutHelper
import android.widget.Toast
import com.krishna.flownode.ui.FlowNodeRoot
import com.krishna.flownode.ui.theme.FlowNodeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShortcutIntent(intent)
        handleNfcIntent(intent)
        setContent {
            FlowNodeTheme {
                FlowNodeRoot()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (PermissionManager.isNotificationListenerEnabled(this) && FlowNotificationListenerService.instance == null) {
            FlowNotificationListenerService.requestRebindSafe(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcutIntent(intent)
        handleShortcutIntent(intent)
        handleNfcIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        val wfId = intent?.getStringExtra(ShortcutHelper.EXTRA_RUN_WORKFLOW_ID) ?: return
        intent.removeExtra(ShortcutHelper.EXTRA_RUN_WORKFLOW_ID)
        CoroutineScope(Dispatchers.IO).launch {
            val repo = WorkflowRepository(applicationContext)
            val wf = repo.loadWorkflows().firstOrNull { it.id == wfId } ?: return@launch
            CoroutineScope(Dispatchers.Main).launch {
                Toast.makeText(applicationContext, "Running ${wf.name}...", Toast.LENGTH_SHORT).show()
            }
            WorkflowEngine(applicationContext, repo).execute(wf, triggerSource = "Home Shortcut")
        }
    }

    private fun handleNfcIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != NfcAdapter.ACTION_TAG_DISCOVERED && action != NfcAdapter.ACTION_NDEF_DISCOVERED) return

        val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }
        val tagId = tag?.id?.joinToString("") { "%02X".format(it) }.orEmpty()

        @Suppress("DEPRECATION")
        val rawMsgs = intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
        val ndefText = rawMsgs?.firstOrNull()?.let { it as? NdefMessage }
            ?.records?.firstOrNull()?.payload?.let { String(it, Charsets.UTF_8) }.orEmpty()

        val payload = JsonObject(
            mapOf(
                "tagId" to JsonPrimitive(tagId),
                "ndefText" to JsonPrimitive(ndefText),
                "timestamp" to JsonPrimitive(System.currentTimeMillis())
            )
        ).toString()

        CoroutineScope(Dispatchers.IO).launch {
            val repo = WorkflowRepository(applicationContext)
            val engine = WorkflowEngine(applicationContext, repo)
            repo.loadWorkflows().filter { it.isActive }.forEach { wf ->
                val matches = wf.nodes.any { n ->
                    n.typeId == "trigger_nfc_tag" &&
                        (n.params["tagId"].isNullOrBlank() || n.params["tagId"].equals(tagId, ignoreCase = true))
                }
                if (matches) {
                    engine.execute(wf, triggerSource = "NFC ($tagId)", overrideInputJson = payload)
                }
            }
        }
    }
}
