@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.model.WorkflowEdge
import com.krishna.flownode.model.WorkflowNode
import com.krishna.flownode.ui.theme.FlowColors
import com.krishna.flownode.ui.theme.accentColor

@Composable
fun NodeConfigSheet(
    node: WorkflowNode,
    outgoingEdges: List<WorkflowEdge>,
    allNodes: List<WorkflowNode>,
    lastOutputJson: String? = null,
    onDismiss: () -> Unit,
    onSave: (WorkflowNode) -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit = {},
    onPinOutput: (String?) -> Unit = {},
    onStartConnect: (branch: String) -> Unit,
    onDeleteEdge: (edgeId: String) -> Unit,
    onOpenPermissions: () -> Unit
) {
    val spec = node.spec()
    var tab by remember(node.id) { mutableIntStateOf(0) } // 0=Config, 1=Data I/O, 2=Wires
    var name by remember(node.id) { mutableStateOf(node.name) }
    var focusedParamKey by remember(node.id) { mutableStateOf(spec.defaultParams.keys.firstOrNull() ?: "") }
    val paramMap = remember(node.id) {
        mutableStateMapOf<String, String>().apply {
            putAll(spec.defaultParams)
            putAll(node.params)
        }
    }
    var pinDraft by remember(node.id, lastOutputJson) {
        mutableStateOf(node.pinnedOutputJson ?: lastOutputJson ?: "{}")
    }

    val isBranching = node.typeId in listOf(
        "logic_if", "logic_switch", "logic_filter", "logic_remove_duplicates",
        "constraint_battery", "constraint_time_window", "constraint_network",
        "constraint_screen_lock", "ai_prompt_guard", "ui_wait_for_text"
    )

    val quickExprs = listOf(
        "{{ \$json.text }}",
        "{{ \$json.sender }}",
        "{{ \$json.value }}",
        "{{ \$cred.gemini }}",
        "{{ \$now }}",
        "{{ \$battery }}"
    )

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = FlowColors.Surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header with Duplicate & Delete actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${spec.origin.badge} · ${spec.category.label}".uppercase(), fontSize = 10.sp, color = spec.category.accentColor(), fontWeight = FontWeight.Bold)
                    Text(spec.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = FlowColors.TextPrimary)
                }
                Row {
                    IconButton(onClick = onDuplicate) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate Node", tint = FlowColors.DeviceCyan)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete Node", tint = FlowColors.ErrorRed)
                    }
                }
            }

            // Segmented Pill Tabs (Config | Data I/O | Wires)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(FlowColors.CanvasBg)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Config", "Data I/O", "Wires (${outgoingEdges.size})").forEachIndexed { idx, label ->
                    val sel = tab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) FlowColors.AccentCoral else Color.Transparent)
                            .clickable { tab = idx }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else FlowColors.TextSecondary)
                    }
                }
            }

            when (tab) {
                0 -> {
                    if (spec.requiredPermission != null) {
                        OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                            Text("Needs ${spec.requiredPermission} — Open Permission Hub", fontSize = 11.sp, color = FlowColors.TriggerAmber)
                        }
                    }

                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Node Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    // 1-Tap Expression Chip Inserter
                    Text("Tap to insert expression into '$focusedParamKey':", fontSize = 10.sp, color = FlowColors.TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickExprs) { expr ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(FlowColors.SurfaceElevated)
                                    .border(1.dp, FlowColors.Border, RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (focusedParamKey.isNotBlank()) {
                                            val cur = paramMap[focusedParamKey] ?: ""
                                            paramMap[focusedParamKey] = if (cur.isBlank()) expr else "$cur $expr"
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(expr, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = FlowColors.DeviceCyan)
                            }
                        }
                    }

                    paramMap.keys.toList().forEach { key ->
                        val value = paramMap[key] ?: ""
                        OutlinedTextField(
                            value = value,
                            onValueChange = {
                                focusedParamKey = key
                                paramMap[key] = it
                            },
                            label = { Text(key) },
                            maxLines = if (key in listOf("body", "payload", "testPayload", "headers", "message", "prompt", "systemPrompt", "content", "script", "note")) 4 else 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = { onSave(node.copy(name = name.ifBlank { spec.name }, params = paramMap.toMap())) },
                        colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text("Save Changes", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                1 -> {
                    Text(
                        text = if (node.pinnedOutputJson != null) "Output Data PINNED (uses mock JSON offline)" else "Last Run Output JSON",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (node.pinnedOutputJson != null) FlowColors.TriggerAmber else FlowColors.DataEmerald
                    )
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { pinDraft = it },
                        label = { Text("Node Output JSON (editable for pinning)") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onPinOutput(pinDraft.trim().ifBlank { "{}" }) },
                            colors = ButtonDefaults.buttonColors(containerColor = FlowColors.TriggerAmber),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.PushPin, null, tint = Color.Black)
                            Text(" Pin Data", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                        if (node.pinnedOutputJson != null) {
                            OutlinedButton(
                                onClick = { onPinOutput(null) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("Unpin", color = FlowColors.ErrorRed) }
                        }
                    }
                }

                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (isBranching) {
                            OutlinedButton(onClick = { onStartConnect("true") }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Link, null, tint = FlowColors.SuccessGreen)
                                Text(" Wire True", color = FlowColors.SuccessGreen)
                            }
                            OutlinedButton(onClick = { onStartConnect("false") }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Link, null, tint = FlowColors.ErrorRed)
                                Text(" Wire False", color = FlowColors.ErrorRed)
                            }
                        } else {
                            OutlinedButton(onClick = { onStartConnect("main") }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.Link, null, tint = FlowColors.AccentCoral)
                                Text(" Connect to Another Node", color = FlowColors.AccentCoral)
                            }
                        }
                    }

                    if (outgoingEdges.isEmpty()) {
                        Text("No outgoing wires yet.", fontSize = 12.sp, color = FlowColors.TextSecondary)
                    } else {
                        outgoingEdges.forEach { edge ->
                            val targetName = allNodes.firstOrNull { it.id == edge.toNodeId }?.name ?: edge.toNodeId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(FlowColors.SurfaceElevated)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("→ $targetName (${edge.branch})", fontSize = 12.sp, color = FlowColors.TextPrimary)
                                IconButton(onClick = { onDeleteEdge(edge.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove Wire", tint = FlowColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}
