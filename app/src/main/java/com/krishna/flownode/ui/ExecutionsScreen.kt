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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.model.ExecutionRecord
import com.krishna.flownode.model.NodeRunStatus
import com.krishna.flownode.ui.theme.FlowColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExecutionsScreen(state: MainUiState, vm: MainViewModel) {
    var filterMode by remember { mutableStateOf(0) } // 0=All, 1=Passed, 2=Failed
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0.dp),
            title = { Text("Executions", fontWeight = FontWeight.Bold) },
            actions = {
                if (state.executions.isNotEmpty()) {
                    IconButton(onClick = { vm.clearExecutions() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Logs", tint = FlowColors.TextSecondary)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = FlowColors.Surface, titleContentColor = FlowColors.TextPrimary)
        )

        if (state.executions.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No workflow runs yet. Tap Run on any workflow!", color = FlowColors.TextSecondary)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(FlowColors.Surface)
                    .border(1.dp, FlowColors.Border, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("All", "Passed", "Failed").forEachIndexed { idx, lbl ->
                    val sel = filterMode == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) FlowColors.AccentCoral else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { filterMode = idx }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (sel) androidx.compose.ui.graphics.Color.White else FlowColors.TextSecondary)
                    }
                }
            }

            val shown = state.executions.filter { rec ->
                when (filterMode) { 1 -> rec.success; 2 -> !rec.success; else -> true }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(shown, key = { it.id }) { record ->
                    ExecutionCard(record)
                }
            }
        }
    }
}

@Composable
private fun ExecutionCard(record: ExecutionRecord) {
    var expanded by remember(record.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val fmt = remember { SimpleDateFormat("dd MMM, HH:mm:ss", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FlowColors.Surface)
            .border(1.dp, FlowColors.Border, RoundedCornerShape(14.dp))
            .clickable { expanded = !expanded }
            .padding(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = if (record.success) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                    contentDescription = null,
                    tint = if (record.success) FlowColors.SuccessGreen else FlowColors.ErrorRed,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(record.workflowName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = FlowColors.TextPrimary)
                    Text("${record.triggerSource} · ${fmt.format(Date(record.startedAt))} · ${record.durationMs}ms", fontSize = 11.sp, color = FlowColors.TextSecondary)
                }
            }
            Text("${record.steps.size} steps", fontSize = 11.sp, color = FlowColors.AccentCoral, fontWeight = FontWeight.Medium)
        }

        if (expanded) {
            Spacer(Modifier.height(10.dp))
            record.steps.forEach { step ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(FlowColors.SurfaceElevated)
                        .padding(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${step.nodeName} (${step.durationMs}ms)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = if (step.status == NodeRunStatus.SUCCESS) FlowColors.SuccessGreen else FlowColors.ErrorRed
                        )
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Node Output", step.errorMessage ?: step.outputJson))
                            },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Output", tint = FlowColors.TextSecondary, modifier = Modifier.size(15.dp))
                        }
                    }
                    Text(step.errorMessage ?: step.outputJson, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = FlowColors.TextPrimary)
                }
            }
        }
    }
}
