@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.engine.ExpressionEvaluator
import com.krishna.flownode.ui.theme.FlowColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun JsonWorkflowFullScreen(
    initialJson: String = "",
    isExportMode: Boolean = false,
    savedApiKey: String = "",
    onSaveApiKey: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onImportJson: (String) -> Unit,
    onImportCustomTrigger: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 0 = AI Prompt, 1 = Workflow JSON, 2 = New Custom Trigger JSON
    var activeMode by remember { mutableIntStateOf(if (isExportMode) 1 else 1) }
    var text by remember(initialJson) { mutableStateOf(initialJson) }
    var promptInput by remember { mutableStateOf("") }
    var apiKey by remember(savedApiKey) { mutableStateOf(savedApiKey) }
    var generating by remember { mutableStateOf(false) }
    var statusText by remember {
        mutableStateOf(
            if (isExportMode) "Ready to copy or share JSON"
            else "Build workflows from AI prompts, JSON, or create custom triggers"
        )
    }

    val sampleWorkflowJson = remember {
        val d = "$"
        """{
  "id": "wf_btc_drawer",
  "name": "BTC Price + Slide Drawer",
  "description": "Fetches BTC price from Coinbase (no rate limit), notifies, and pulls down drawer.",
  "isActive": false,
  "nodes": [
    { "id": "n1", "typeId": "trigger_manual", "name": "Tap to Run", "x": 40.0, "y": 220.0, "params": { "payload": "{}" } },
    { "id": "n2", "typeId": "net_http_request", "name": "Coinbase BTC", "x": 250.0, "y": 220.0, "params": { "method": "GET", "url": "https://api.coinbase.com/v2/prices/BTC-USD/spot", "headers": "Accept: application/json", "body": "" } },
    { "id": "n3", "typeId": "data_json_extract", "name": "Extract USD", "x": 460.0, "y": 220.0, "params": { "sourcePath": "data.amount", "outputKey": "btcUsd" } },
    { "id": "n4", "typeId": "dev_notification", "name": "Post BTC Price", "x": 670.0, "y": 220.0, "params": { "title": "Bitcoin Live Price", "message": "BTC: ${d}{{ ${d}json.btcUsd }} USD" } },
    { "id": "n5", "typeId": "ui_notifications_shade", "name": "Slide Drawer", "x": 880.0, "y": 220.0, "params": { "panel": "notifications" } }
  ],
  "edges": [
    { "id": "e1", "fromNodeId": "n1", "toNodeId": "n2", "branch": "main" },
    { "id": "e2", "fromNodeId": "n2", "toNodeId": "n3", "branch": "main" },
    { "id": "e3", "fromNodeId": "n3", "toNodeId": "n4", "branch": "main" },
    { "id": "e4", "fromNodeId": "n4", "toNodeId": "n5", "branch": "main" }
  ]
}"""
    }

    val sampleTriggerJson = remember {
        """{
  "id": "trigger_custom_vip_alert",
  "name": "VIP Keyword Trigger",
  "description": "Fires whenever a notification contains a VIP keyword",
  "eventSource": "notification",
  "matchPackage": "com.whatsapp",
  "matchContains": "urgent",
  "defaultPayload": "{\"priority\": \"high\"}"
}"""
    }

    val externalAiPromptTemplate = remember(promptInput) {
        val goal = promptInput.ifBlank { "<describe what you want the automation to do>" }
        """Generate ONLY valid FlowNode Android JSON (no markdown fences) for this automation:
$goal

Schema:
{ "id": "wf_custom", "name": "...", "description": "...", "isActive": false, "nodes": [ { "id": "n1", "typeId": "trigger_manual|trigger_whatsapp_msg|trigger_sms_received|trigger_quick_tile|net_http_request|data_json_extract|logic_if|ai_gemini_chat|msg_direct_reply|dev_notification|dev_torch|ui_notifications_shade", "name": "...", "x": 40.0, "y": 220.0, "params": {} } ], "edges": [ { "id": "e1", "fromNodeId": "n1", "toNodeId": "n2", "branch": "main" } ] }"""
    }

    // Rendered directly in the Activity root Box (never clipped by Dialog insets!)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowColors.CanvasBg)
            .imePadding()
    ) {
        TopAppBar(
            windowInsets = WindowInsets(0.dp),
            navigationIcon = {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = FlowColors.TextPrimary)
                }
            },
            title = {
                Column {
                    Text(
                        text = if (isExportMode) "Export Workflow JSON" else "Code & Prompt Studio",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Text(statusText, fontSize = 11.sp, color = FlowColors.TextSecondary, maxLines = 1)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = FlowColors.Surface,
                titleContentColor = FlowColors.TextPrimary
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Segmented Pill Tabs (Notally-style!)
            if (!isExportMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(FlowColors.Surface)
                        .border(1.dp, FlowColors.Border, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("AI Prompt", "Workflow JSON", "New Trigger").forEachIndexed { idx, label ->
                        val selected = activeMode == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) FlowColors.AccentCoral else Color.Transparent)
                                .clickable {
                                    activeMode = idx
                                    if (idx == 2 && text.isBlank()) text = sampleTriggerJson
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else FlowColors.TextSecondary
                            )
                        }
                    }
                }
            }

            if (activeMode == 0 && !isExportMode) {
                // ===== TAB 0: AI PROMPT TO WORKFLOW =====
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it; onSaveApiKey(it) },
                    label = { Text("Gemini API Key (optional — or copy prompt for any AI)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    placeholder = { Text("Describe any automation, e.g. 'Fetch BTC price from Coinbase, post notification, and slide down notification drawer'") },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = FlowColors.Surface,
                        unfocusedContainerColor = FlowColors.Surface,
                        focusedBorderColor = FlowColors.AccentCoral,
                        unfocusedBorderColor = FlowColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("FlowNode AI Prompt", externalAiPromptTemplate))
                            statusText = "Copied schema prompt — paste into any AI!"
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = FlowColors.DeviceCyan, modifier = Modifier.size(16.dp))
                        Text(" Copy Prompt", fontSize = 12.sp, color = FlowColors.TextPrimary)
                    }

                    Button(
                        onClick = {
                            if (promptInput.isBlank()) { statusText = "Describe your workflow first"; return@Button }
                            if (apiKey.isBlank()) { statusText = "Add Gemini API key above or tap Copy Prompt"; return@Button }
                            generating = true
                            statusText = "Generating workflow JSON with Gemini..."
                            scope.launch {
                                val res = generateWorkflowWithGemini(apiKey.trim(), externalAiPromptTemplate)
                                generating = false
                                res.onSuccess { generatedJson ->
                                    text = generatedJson
                                    activeMode = 1
                                    statusText = "Generated JSON! Review and tap Build Workflow"
                                }.onFailure { err ->
                                    statusText = "AI error: ${err.message}"
                                }
                            }
                        },
                        enabled = !generating,
                        colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        if (generating) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(" Generate", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                // ===== TAB 1 (WORKFLOW JSON) OR TAB 2 (CUSTOM TRIGGER JSON) =====
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isExportMode) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                if (clip.isNotBlank()) {
                                    text = clip
                                    statusText = "Pasted ${clip.length} chars from clipboard"
                                } else {
                                    statusText = "Clipboard is empty"
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, null, tint = FlowColors.DeviceCyan, modifier = Modifier.size(16.dp))
                            Text(" Paste", fontSize = 12.sp, color = FlowColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                text = if (activeMode == 2) sampleTriggerJson else sampleWorkflowJson
                                statusText = if (activeMode == 2) "Loaded Custom Trigger JSON sample" else "Loaded BTC + Drawer JSON sample"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = FlowColors.AccentCoral, modifier = Modifier.size(16.dp))
                            Text(" Sample", fontSize = 12.sp, color = FlowColors.TextPrimary)
                        }
                    } else {
                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("FlowNode JSON", text))
                                statusText = "Copied JSON to clipboard!"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = Color.White)
                            Text(" Copy Full JSON", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { if (!isExportMode) text = it },
                    readOnly = isExportMode,
                    placeholder = {
                        Text(
                            if (activeMode == 2) "Paste Custom Trigger JSON here..." else "Paste complete FlowNode JSON here...",
                            color = FlowColors.TextSecondary
                        )
                    },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = FlowColors.TextPrimary,
                        lineHeight = 18.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = FlowColors.Surface,
                        unfocusedContainerColor = FlowColors.Surface,
                        focusedBorderColor = FlowColors.AccentCoral,
                        unfocusedBorderColor = FlowColors.Border
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )

                if (!isExportMode) {
                    Button(
                        onClick = {
                            if (text.isBlank()) {
                                statusText = "Paste valid JSON first"
                            } else if (activeMode == 2) {
                                onImportCustomTrigger(text)
                                onDismiss()
                            } else {
                                onImportJson(text)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text(
                            text = if (activeMode == 2) "Register Custom Trigger Node" else "Build Workflow from JSON",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

private suspend fun generateWorkflowWithGemini(apiKey: String, prompt: String): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val escaped = prompt.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
        val body = "{\"contents\":[{\"parts\":[{\"text\":\"$escaped\"}]}]}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(body) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        val raw = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        conn.disconnect()
        require(code in 200..299) { "HTTP $code" }
        val parsed = ExpressionEvaluator.parseJsonSafe(raw)
        val out = ExpressionEvaluator.extractPath(parsed, "candidates.0.content.parts.0.text") ?: raw
        out.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    }
}
