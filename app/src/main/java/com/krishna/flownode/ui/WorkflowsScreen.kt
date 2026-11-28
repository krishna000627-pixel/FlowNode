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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.model.NodeCatalog
import com.krishna.flownode.model.Workflow
import com.krishna.flownode.ui.theme.FlowColors

@Composable
fun WorkflowsScreen(state: MainUiState, vm: MainViewModel) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var exportPreviewJson by remember { mutableStateOf<String?>(null) }

    val grantedCount = state.permissions.count { it.granted }
    val totalPerms = state.permissions.size

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(FlowColors.AccentCoral))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("FlowNode", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                            Text("${NodeCatalog.all.size} non-root nodes · n8n + Tasker + MacroDroid", fontSize = 11.sp, color = FlowColors.TextSecondary)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { vm.selectTab(MainTab.SETTINGS) }) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = "Permissions",
                            tint = if (grantedCount == totalPerms && totalPerms > 0) FlowColors.SuccessGreen else FlowColors.TriggerAmber
                        )
                    }
                    IconButton(onClick = { showImportDialog = true }) {
                        Icon(Icons.Rounded.Download, contentDescription = "Import JSON", tint = FlowColors.TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FlowColors.Surface,
                    titleContentColor = FlowColors.TextPrimary
                )
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick Permission Readiness Banner
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FlowColors.SurfaceElevated)
                            .border(1.dp, FlowColors.Border, RoundedCornerShape(12.dp))
                            .clickable { vm.selectTab(MainTab.SETTINGS) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Non-Root Permission Reliability: $grantedCount / $totalPerms",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = FlowColors.TextPrimary
                            )
                            Text(
                                "Tap to grant Notification Listener, Accessibility, SMS & special accesses",
                                fontSize = 11.sp,
                                color = FlowColors.TextSecondary
                            )
                        }
                        Text("Setup →", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = FlowColors.AccentCoral)
                    }
                }

                items(state.workflows, key = { it.id }) { wf ->
                    WorkflowCard(
                        workflow = wf,
                        isRunning = state.isRunning,
                        onOpen = { vm.openWorkflowInCanvas(wf.id) },
                        onRun = { vm.runWorkflow(wf) },
                        onToggleActive = { vm.toggleWorkflowActive(wf.id) },
                        onDuplicate = { vm.duplicateWorkflow(wf) },
                        onExport = { exportPreviewJson = vm.exportWorkflowJson(wf) },
                        onDelete = { vm.deleteWorkflow(wf.id) }
                    )
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = FlowColors.AccentCoral,
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New Workflow")
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = FlowColors.SurfaceElevated,
            title = { Text("New Workflow", color = FlowColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Workflow Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = { vm.createNewWorkflow(name, desc); showCreateDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral)
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = FlowColors.SurfaceElevated,
            title = { Text("Import Workflow JSON", color = FlowColors.TextPrimary) },
            text = {
                OutlinedTextField(value = jsonInput, onValueChange = { jsonInput = it }, label = { Text("Paste FlowNode JSON") }, minLines = 5, maxLines = 8, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(
                    onClick = { vm.importWorkflowJson(jsonInput); showImportDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral)
                ) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text("Cancel") } }
        )
    }

    if (exportPreviewJson != null) {
        val raw = exportPreviewJson!!
        AlertDialog(
            onDismissRequest = { exportPreviewJson = null },
            containerColor = FlowColors.SurfaceElevated,
            title = { Text("Export Workflow JSON", color = FlowColors.TextPrimary) },
            text = { OutlinedTextField(value = raw, onValueChange = {}, readOnly = true, maxLines = 10, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("FlowNode JSON", raw))
                        exportPreviewJson = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral)
                ) { Text("Copy JSON") }
            },
            dismissButton = { TextButton(onClick = { exportPreviewJson = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun WorkflowCard(
    workflow: Workflow,
    isRunning: Boolean,
    onOpen: () -> Unit,
    onRun: () -> Unit,
    onToggleActive: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FlowColors.Surface)
            .border(1.dp, FlowColors.Border, RoundedCornerShape(14.dp))
            .clickable { onOpen() }
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(workflow.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = FlowColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(workflow.description, fontSize = 12.sp, color = FlowColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = workflow.isActive,
                onCheckedChange = { onToggleActive() },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = FlowColors.SuccessGreen)
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillBadge("${workflow.nodes.size} nodes", FlowColors.DeviceCyan)
                PillBadge("${workflow.edges.size} wires", FlowColors.LogicViolet)
                if (workflow.isActive) PillBadge("Active", FlowColors.SuccessGreen)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRun, enabled = !isRunning, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Run", tint = FlowColors.AccentCoral)
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", tint = FlowColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onExport, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Upload, contentDescription = "Export JSON", tint = FlowColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = FlowColors.ErrorRed.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PillBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 11.sp, color = color, fontWeight = FontWeight.Medium)
    }
}
