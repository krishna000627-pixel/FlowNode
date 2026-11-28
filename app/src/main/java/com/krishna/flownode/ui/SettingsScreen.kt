@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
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
import com.krishna.flownode.service.FlowNotificationListenerService
import com.krishna.flownode.ui.components.FlowToggle
import com.krishna.flownode.ui.theme.FlowColors

@Composable
fun SettingsScreen(state: MainUiState, vm: MainViewModel) {
    val context = LocalContext.current
    var portText by remember(state.webhookPort) { mutableStateOf(state.webhookPort.toString()) }
    var credName by remember { mutableStateOf("") }
    var credVal by remember { mutableStateOf("") }

    val multiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.refreshPermissions() }

    val grantedCount = state.permissions.count { it.granted }
    val totalCount = state.permissions.size
    val allGranted = totalCount > 0 && grantedCount == totalCount

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0.dp),
            title = { Text("Settings", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = FlowColors.Surface, titleContentColor = FlowColors.TextPrimary)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. 24/7 Background Trigger Engine Card with sleek FlowToggle
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("24/7 Background Engine", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                        Text(
                            if (state.keepAliveRunning) "Running · Shake, Wi-Fi, BT, Calls, Clipboard, Files & Geofence" else "Stopped · Enable for real-time triggers",
                            fontSize = 11.sp,
                            color = if (state.keepAliveRunning) FlowColors.SuccessGreen else FlowColors.TextSecondary
                        )
                    }
                    FlowToggle(
                        checked = state.keepAliveRunning,
                        onCheckedChange = { vm.toggleKeepAliveEngine() }
                    )
                }
                Text(
                    "Includes Quick Settings Tile (FlowNode Trigger) + NFC Tag Dispatch + Auto Error Trigger",
                    fontSize = 11.sp,
                    color = FlowColors.DeviceCyan
                )
            }

            // Live Trigger Diagnostics Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val bound = FlowNotificationListenerService.instance != null
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Live Trigger Diagnostics", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                        Text(
                            text = if (bound) "Notification Listener: CONNECTED" else "Notification Listener: NOT BOUND (tap Rebind)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (bound) FlowColors.SuccessGreen else FlowColors.ErrorRed
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            FlowNotificationListenerService.requestRebindSafe(context)
                            vm.refreshPermissions()
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Rebind", fontSize = 11.sp, color = FlowColors.AccentCoral, fontWeight = FontWeight.Bold) }
                }
                Text("Last Captured: ${FlowNotificationListenerService.lastCaptured}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = FlowColors.DeviceCyan)
                Text("Status: ${FlowNotificationListenerService.lastStatus}", fontSize = 11.sp, color = FlowColors.TextSecondary)
            }

            // 1. Non-Root Permission Hub — automatically hidden once all 17/17 are granted!
            if (!allGranted) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(FlowColors.Surface)
                        .border(1.dp, FlowColors.Border, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Non-Root Permission Hub", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                            Text("$grantedCount of $totalCount granted · Zero root / Zero ADB", fontSize = 12.sp, color = FlowColors.TriggerAmber)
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
                            colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("Grant Runtime", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }
                    }

                    state.permissions.filter { !it.granted }.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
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
                            OutlinedButton(
                                onClick = {
                                    if (item.isSpecial) {
                                        PermissionManager.openSpecialPermissionSettings(context, item.id)
                                    } else if (item.runtimePermissions.isNotEmpty()) {
                                        multiPermLauncher.launch(item.runtimePermissions.toTypedArray())
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Enable", fontSize = 11.sp, color = FlowColors.AccentCoral, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Floating Quick-Launch Edge Overlay Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Floating Edge Quick-Launcher", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                        Text(
                            if (state.overlayRunning) "Active · Tap the ⚡ Flow pill from any app" else "Stopped · Run workflows over any app",
                            fontSize = 11.sp,
                            color = if (state.overlayRunning) FlowColors.SuccessGreen else FlowColors.TextSecondary
                        )
                    }
                    FlowToggle(checked = state.overlayRunning, onCheckedChange = { vm.toggleOverlayBubble() })
                }
            }

            // Encrypted Credentials Vault Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Credentials Vault ({{ \$cred.name }})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                Text("Keys saved here stay out of exported JSON. Reference as {{ \$cred.gemini }}", fontSize = 11.sp, color = FlowColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = credName, onValueChange = { credName = it }, label = { Text("Name (e.g. gemini)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = credVal, onValueChange = { credVal = it }, label = { Text("Secret Key") }, singleLine = true, modifier = Modifier.weight(1.2f))
                }
                Button(
                    onClick = {
                        vm.saveCredential(credName, credVal)
                        credName = ""; credVal = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save to Vault", color = Color.White, fontWeight = FontWeight.Bold) }

                state.credentialsMasked.forEach { (k, masked) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(FlowColors.SurfaceElevated).padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$k = $masked", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = FlowColors.DataEmerald)
                        Text("Remove", fontSize = 11.sp, color = FlowColors.ErrorRed, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.deleteCredential(k) })
                    }
                }
            }

            // 1-Tap Subsystem Self-Tester Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Subsystem Self-Tester", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                        Text("Verifies Network, Listeners, RPA, Overlay, Torch & Storage", fontSize = 11.sp, color = FlowColors.TextSecondary)
                    }
                    Button(
                        onClick = { vm.runSelfTest() },
                        enabled = !state.isSelfTesting,
                        colors = ButtonDefaults.buttonColors(containerColor = FlowColors.DeviceCyan),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text(if (state.isSelfTesting) "Testing..." else "Run Test", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold) }
                }
                state.selfTestResults.forEach { chk ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(FlowColors.SurfaceElevated).padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(chk.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = FlowColors.TextPrimary)
                            Text(chk.detail, fontSize = 10.sp, color = FlowColors.TextSecondary)
                        }
                        Text(if (chk.passed) "PASS" else "FAIL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (chk.passed) FlowColors.SuccessGreen else FlowColors.ErrorRed)
                    }
                }
            }

            // 2. Webhook Server Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("On-Device Webhook Server", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                        Text(
                            if (state.webhookRunning) "LAN Console: http://${state.lanIp}:${state.webhookPort}" else "Stopped",
                            fontSize = 12.sp,
                            color = if (state.webhookRunning) FlowColors.SuccessGreen else FlowColors.TextSecondary
                        )
                    }
                    FlowToggle(
                        checked = state.webhookRunning,
                        onCheckedChange = { vm.toggleWebhookServer() }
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
                        colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Set", color = Color.White, fontWeight = FontWeight.Bold) }
                }

                val curlCmd = "curl -X POST http://127.0.0.1:${state.webhookPort}/clip -d '{\"text\":\"Hello\",\"sender\":\"Termux\"}'"
                Text(
                    text = curlCmd,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = FlowColors.DeviceCyan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FlowColors.CanvasBg)
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Webhook curl", curlCmd))
                        }
                        .padding(10.dp)
                )
            }

            // 3. Global Variables / KV Store
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Global Variables / KV Store", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FlowColors.TextPrimary)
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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Copy All Workflows JSON Backup", color = FlowColors.TextPrimary)
            }

            Spacer(Modifier.height(8.dp))
            Text("FlowNode v3.0.1 · com.krishna.flownode · 110 Non-Root Nodes · App Hub Ready", fontSize = 11.sp, color = FlowColors.TextSecondary)
        }
    }
}
