@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.permissions.PermissionManager
import com.krishna.flownode.ui.theme.FlowColors

@Composable
fun SettingsScreen(state: MainUiState, vm: MainViewModel) {
    val context = LocalContext.current
    var portText by remember(state.webhookPort) { mutableStateOf(state.webhookPort.toString()) }

    val multiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.refreshPermissions() }

    val grantedCount = state.permissions.count { it.granted }
    val totalCount = state.permissions.size

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Settings & Permissions", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = FlowColors.Surface, titleContentColor = FlowColors.TextPrimary)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. 24/7 Background Trigger Engine Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("24/7 Background Trigger Engine", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                        Text(
                            if (state.keepAliveRunning) "Running · Shake, Screen, Wi-Fi, BT, Headset, Calls, Clipboard, Files & Geofence" else "Stopped · Enable for real-time sensor & connectivity triggers",
                            fontSize = 11.sp,
                            color = if (state.keepAliveRunning) FlowColors.SuccessGreen else FlowColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = state.keepAliveRunning,
                        onCheckedChange = { vm.toggleKeepAliveEngine() },
                        colors = SwitchDefaults.colors(checkedTrackColor = FlowColors.SuccessGreen)
                    )
                }
                Text(
                    "Also included: Native Quick Settings Tile (FlowNode Trigger) + NFC Tag Dispatch + Auto Error Trigger",
                    fontSize = 11.sp,
                    color = FlowColors.DeviceCyan
                )
            }

            // 1. 17-Permission Non-Root Reliability Hub
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Non-Root Permission Hub", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                        Text("$grantedCount of $totalCount granted · Zero root / Zero ADB", fontSize = 12.sp, color = FlowColors.SuccessGreen)
                    }
                    Button(
                        onClick = {
                            val missingRuntime = state.permissions
                                .filter { !it.isSpecial && !it.granted }
                                .flatMap { it.runtimePermissions }
                                .distinct()
                                .toTypedArray()
                            if (missingRuntime.isNotEmpty()) {
                                multiPermLauncher.launch(missingRuntime)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral)
                    ) { Text("Grant Runtime", fontSize = 11.sp, color = Color.White) }
                }

                state.permissions.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(FlowColors.SurfaceElevated)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = item.title + if (item.isSpecial) " (Special)" else "",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = FlowColors.TextPrimary
                            )
                            Text(item.description, fontSize = 11.sp, color = FlowColors.TextSecondary)
                        }
                        if (item.granted) {
                            Text("Granted", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FlowColors.SuccessGreen)
                        } else {
                            OutlinedButton(
                                onClick = {
                                    if (item.isSpecial) {
                                        PermissionManager.openSpecialPermissionSettings(context, item.id)
                                    } else if (item.runtimePermissions.isNotEmpty()) {
                                        multiPermLauncher.launch(item.runtimePermissions.toTypedArray())
                                    }
                                }
                            ) {
                                Text("Enable", fontSize = 11.sp, color = FlowColors.AccentCoral)
                            }
                        }
                    }
                }
            }

            // 2. Webhook Server Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("On-Device Webhook Server", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                        Text(
                            if (state.webhookRunning) "Listening on http://127.0.0.1:${state.webhookPort}" else "Stopped",
                            fontSize = 12.sp,
                            color = if (state.webhookRunning) FlowColors.SuccessGreen else FlowColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = state.webhookRunning,
                        onCheckedChange = { vm.toggleWebhookServer() },
                        colors = SwitchDefaults.colors(checkedTrackColor = FlowColors.SuccessGreen)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { portText.toIntOrNull()?.let { vm.updateWebhookPort(it) } },
                        colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral)
                    ) { Text("Set", color = Color.White) }
                }

                val curlCmd = "curl -X POST http://127.0.0.1:${state.webhookPort}/clip -d '{\"text\":\"Hello\",\"sender\":\"Termux\"}'"
                Text(
                    text = curlCmd,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = FlowColors.DeviceCyan,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(FlowColors.CanvasBg).padding(10.dp)
                )
            }

            // 3. Local KV Storage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Global Variables / KV Store", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                if (state.kvStore.isEmpty()) {
                    Text("No saved keys yet. Use the Global Variable / KV Store node to persist data.", fontSize = 12.sp, color = FlowColors.TextSecondary)
                } else {
                    state.kvStore.forEach { (k, v) ->
                        Text("$k = $v", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = FlowColors.DataEmerald)
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val raw = vm.exportAllWorkflowsJson()
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("FlowNode All Workflows", raw))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Copy All Workflows JSON Backup", color = FlowColors.TextPrimary)
            }

            Spacer(Modifier.height(8.dp))
            Text("FlowNode v2.0.0 · com.krishna.flownode · 110 Non-Root Nodes · App Hub Ready", fontSize = 11.sp, color = FlowColors.TextSecondary)
        }
    }
}
