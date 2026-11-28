@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    onDismiss: () -> Unit,
    onSave: (WorkflowNode) -> Unit,
    onDelete: () -> Unit,
    onStartConnect: (branch: String) -> Unit,
    onDeleteEdge: (edgeId: String) -> Unit,
    onOpenPermissions: () -> Unit
) {
    val spec = node.spec()
    var name by remember(node.id) { mutableStateOf(node.name) }
    val paramMap = remember(node.id) {
        mutableStateMapOf<String, String>().apply {
            putAll(spec.defaultParams)
            putAll(node.params)
        }
    }

    val isBranching = node.typeId in listOf(
        "logic_if", "logic_switch", "logic_filter", "logic_remove_duplicates",
        "constraint_battery", "constraint_time_window", "constraint_network",
        "constraint_screen_lock", "ai_prompt_guard"
    )

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = FlowColors.Surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${spec.origin.badge} · ${spec.category.label}".uppercase(), fontSize = 10.sp, color = spec.category.accentColor(), fontWeight = FontWeight.Bold)
                    Text(spec.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = FlowColors.TextPrimary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete Node", tint = FlowColors.ErrorRed)
                }
            }

            if (spec.requiredPermission != null) {
                OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
                    Text("Needs Permission: ${spec.requiredPermission} — Open Permission Hub", fontSize = 12.sp, color = FlowColors.TriggerAmber)
                }
            }

            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Node Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Text("Expressions: {{ \$json.key }}, {{ \$node["Name"].key }}, {{ \$now }}, {{ \$battery }}", fontSize = 11.sp, color = FlowColors.TextSecondary)

            paramMap.keys.toList().forEach { key ->
                val value = paramMap[key] ?: ""
                OutlinedTextField(
                    value = value,
                    onValueChange = { paramMap[key] = it },
                    label = { Text(key) },
                    maxLines = if (key in listOf("body", "payload", "testPayload", "headers", "message", "prompt", "systemPrompt", "content")) 4 else 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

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

            if (outgoingEdges.isNotEmpty()) {
                Text("Outgoing Wires", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = FlowColors.TextSecondary)
                outgoingEdges.forEach { edge ->
                    val targetName = allNodes.firstOrNull { it.id == edge.toNodeId }?.name ?: edge.toNodeId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(FlowColors.SurfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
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

            Button(
                onClick = { onSave(node.copy(name = name.ifBlank { spec.name }, params = paramMap.toMap())) },
                colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Changes", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}
