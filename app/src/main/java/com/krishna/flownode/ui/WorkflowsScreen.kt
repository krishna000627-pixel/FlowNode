@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.model.NodeCatalog
import com.krishna.flownode.model.Workflow
import com.krishna.flownode.ui.components.FlowToggle
import com.krishna.flownode.ui.theme.FlowColors

@Composable
fun WorkflowsScreen(state: MainUiState, vm: MainViewModel) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJsonImportPage by remember { mutableStateOf(false) }
    var exportJsonPageContent by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeOnly by remember { mutableStateOf(false) }

    val grantedCount = state.permissions.count { it.granted }
    val totalPerms = state.permissions.size
    val allPermsGranted = totalPerms > 0 && grantedCount == totalPerms

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
            windowInsets = WindowInsets(0.dp),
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
                    if (!allPermsGranted) {
                        IconButton(onClick = { vm.selectTab(MainTab.SETTINGS) }) {
                            Icon(Icons.Rounded.Shield, contentDescription = "Permissions", tint = FlowColors.TriggerAmber)
                        }
                    }
                    IconButton(onClick = { showJsonImportPage = true }) {
                        Icon(Icons.Rounded.Code, contentDescription = "JSON Prompt to Workflow", tint = FlowColors.AccentCoral)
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
                // Hide permission banner completely once all 17/17 permissions are granted
                if (!allPermsGranted) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(FlowColors.SurfaceElevated)
                                .border(1.dp, FlowColors.TriggerAmber.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .clickable { vm.selectTab(MainTab.SETTINGS) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Permissions: $grantedCount / $totalPerms granted",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FlowColors.TextPrimary
                                )
                                Text(
                                    "Tap to grant remaining non-root permissions",
                                    fontSize = 11.sp,
                                    color = FlowColors.TextSecondary
                                )
                            }
                            Text("Setup →", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FlowColors.AccentCoral)
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = FlowColors.TextSecondary, modifier = Modifier.size(18.dp)) },
                            placeholder = { Text("Search workflows...", fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (activeOnly) FlowColors.SuccessGreen.copy(alpha = 0.2f) else FlowColors.SurfaceElevated)
                                .border(1.dp, if (activeOnly) FlowColors.SuccessGreen else FlowColors.Border, RoundedCornerShape(12.dp))
                                .clickable { activeOnly = !activeOnly }
                                .padding(horizontal = 12.dp, vertical = 14.dp)
                        ) {
                            Text(if (activeOnly) "Active" else "All", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (activeOnly) FlowColors.SuccessGreen else FlowColors.TextSecondary)
                        }
                    }
                }

                val shownWfs = state.workflows.filter { wf ->
                    (!activeOnly || wf.isActive) &&
                        (searchQuery.isBlank() || wf.name.contains(searchQuery, true) || wf.description.contains(searchQuery, true))
                }
                items(shownWfs, key = { it.id }) { wf ->
                    WorkflowCard(
                        workflow = wf,
                        isRunning = state.isRunning,
                        onOpen = { vm.openWorkflowInCanvas(wf.id) },
                        onRun = { vm.runWorkflow(wf) },
                        onToggleActive = { vm.toggleWorkflowActive(wf.id) },
                        onDuplicate = { vm.duplicateWorkflow(wf) },
                        onExport = { exportJsonPageContent = vm.exportWorkflowJson(wf) },
                        onPinHome = { vm.pinWorkflowToHome(wf) },
                        onDelete = { vm.deleteWorkflow(wf.id) }
                    )
                }
                item { Spacer(Modifier.height(76.dp)) }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = FlowColors.AccentCoral,
            contentColor = Color.White,
            shape = RoundedCornerShape(18.dp),
            icon = { Icon(Icons.Rounded.Add, contentDescription = "New Workflow") },
            text = { Text("New Flow", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = FlowColors.SurfaceElevated,
            title = { Text("New Workflow", color = FlowColors.TextPrimary, fontWeight = FontWeight.Bold) },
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
                ) { Text("Create", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }

    if (showJsonImportPage) {
        JsonWorkflowFullScreen(
            isExportMode = false,
            savedApiKey = vm.getAiBuilderApiKey(),
            onSaveApiKey = { vm.saveAiBuilderApiKey(it) },
            onDismiss = { showJsonImportPage = false },
            onImportJson = { raw -> vm.importWorkflowJson(raw) },
            onImportCustomTrigger = { raw -> vm.importCustomTriggerJson(raw) }
        )
    }

    if (exportJsonPageContent != null) {
        JsonWorkflowFullScreen(
            initialJson = exportJsonPageContent!!,
            isExportMode = true,
            onDismiss = { exportJsonPageContent = null },
            onImportJson = {}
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
    onPinHome: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FlowColors.Surface)
            .border(1.dp, if (workflow.isActive) FlowColors.SuccessGreen.copy(alpha = 0.35f) else FlowColors.Border, RoundedCornerShape(16.dp))
            .clickable { onOpen() }
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(workflow.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = FlowColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(workflow.description, fontSize = 12.sp, color = FlowColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            FlowToggle(
                checked = workflow.isActive,
                onCheckedChange = { onToggleActive() },
                activeLabel = "ACTIVE",
                inactiveLabel = "OFF"
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillBadge("${workflow.nodes.size} nodes", FlowColors.DeviceCyan)
                PillBadge("${workflow.edges.size} wires", FlowColors.LogicViolet)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRun, enabled = !isRunning, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Run", tint = FlowColors.AccentCoral)
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", tint = FlowColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onPinHome, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.PushPin, contentDescription = "Pin to Home", tint = FlowColors.TriggerAmber, modifier = Modifier.size(17.dp))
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
        Text(text, fontSize = 11.sp, color = color, fontWeight = FontWeight.SemiBold)
    }
}
