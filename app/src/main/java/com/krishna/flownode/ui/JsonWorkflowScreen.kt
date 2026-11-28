@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.krishna.flownode.ui.theme.FlowColors

@Composable
fun JsonWorkflowFullScreen(
    initialJson: String = "",
    isExportMode: Boolean = false,
    onDismiss: () -> Unit,
    onImportJson: (String) -> Unit
) {
    val context = LocalContext.current
    var text by remember(initialJson) { mutableStateOf(initialJson) }
    var statusText by remember { mutableStateOf(if (isExportMode) "Ready to copy or share JSON" else "Paste FlowNode JSON or load a sample template") }

    val sampleJson = remember {
        """{
  "id": "wf_prompt_sample",
  "name": "Quick HTTP + Notify",
  "description": "Created from JSON prompt",
  "isActive": false,
  "nodes": [
    {
      "id": "n1",
      "typeId": "trigger_manual",
      "name": "Start",
      "x": 60.0,
      "y": 140.0,
      "params": { "payload": "{\"message\": \"Hello from JSON!\"}" }
    },
    {
      "id": "n2",
      "typeId": "dev_notification",
      "name": "Notify",
      "x": 360.0,
      "y": 140.0,
      "params": { "title": "FlowNode JSON", "message": "{{ ${'$'}json.message }}" }
    }
  ],
  "edges": [
    { "id": "e1", "fromNodeId": "n1", "toNodeId": "n2", "branch": "main" }
  ]
}"""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = FlowColors.CanvasBg
        ) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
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
                                text = if (isExportMode) "Export Workflow JSON" else "JSON Prompt → Workflow",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                            Text(statusText, fontSize = 11.sp, color = FlowColors.TextSecondary)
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                Icon(Icons.Rounded.ContentPaste, null, tint = FlowColors.DeviceCyan)
                                Text(" Paste", fontSize = 12.sp, color = FlowColors.TextPrimary)
                            }
                            OutlinedButton(
                                onClick = {
                                    text = sampleJson
                                    statusText = "Loaded sample JSON workflow"
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = FlowColors.AccentCoral)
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
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = Color.White)
                                Text(" Copy Full JSON", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (!isExportMode) text = it },
                        readOnly = isExportMode,
                        placeholder = { Text("Paste complete FlowNode JSON here...", color = FlowColors.TextSecondary) },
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    if (!isExportMode) {
                        Button(
                            onClick = {
                                if (text.isBlank()) {
                                    statusText = "Paste valid JSON first"
                                } else {
                                    onImportJson(text)
                                    onDismiss()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("Build Workflow from JSON", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    } else {
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
