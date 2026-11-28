@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.krishna.flownode.model.NodeCatalog
import com.krishna.flownode.model.NodeCategory
import com.krishna.flownode.model.NodeOrigin
import com.krishna.flownode.model.NodeSpec
import com.krishna.flownode.ui.theme.FlowColors
import com.krishna.flownode.ui.theme.accentColor

@Composable
fun NodePickerSheet(
    onDismiss: () -> Unit,
    onSelectSpec: (NodeSpec) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<NodeCategory?>(null) }
    var selectedOrigin by remember { mutableStateOf<NodeOrigin?>(null) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val filtered = remember(query, selectedCategory, selectedOrigin) {
        NodeCatalog.all.filter { spec ->
            val catOk = selectedCategory == null || spec.category == selectedCategory
            val originOk = selectedOrigin == null || spec.origin == selectedOrigin
            val q = query.trim()
            val qOk = q.isEmpty() ||
                spec.name.contains(q, ignoreCase = true) ||
                spec.description.contains(q, ignoreCase = true) ||
                spec.category.label.contains(q, ignoreCase = true) ||
                spec.origin.badge.contains(q, ignoreCase = true) ||
                spec.id.contains(q, ignoreCase = true)
            catOk && originOk && qOk
        }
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
                // Swipe-down header handle
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FlowColors.Surface)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragAccum > 110f) onDismiss()
                                    dragAccum = 0f
                                },
                                onDragCancel = { dragAccum = 0f }
                            ) { _, dragAmount ->
                                if (dragAmount > 0f) dragAccum += dragAmount
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(FlowColors.Border)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Node Library", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = FlowColors.TextPrimary)
                            Text("Swipe down to close · Showing ${filtered.size} of ${NodeCatalog.all.size} non-root nodes", fontSize = 11.sp, color = FlowColors.AccentCoral)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = FlowColors.TextPrimary)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = FlowColors.TextSecondary) },
                        placeholder = { Text("Search WhatsApp, SMS, Gemini, Torch, Lock, HTTP, Crypto...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = FlowColors.CanvasBg,
                            unfocusedContainerColor = FlowColors.CanvasBg,
                            focusedBorderColor = FlowColors.AccentCoral,
                            unfocusedBorderColor = FlowColors.Border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(8.dp))

                    // Source Origin Filter Row
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedOrigin == null,
                                onClick = { selectedOrigin = null },
                                label = { Text("All (${NodeCatalog.all.size})", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = FlowColors.AccentCoral, selectedLabelColor = Color.White)
                            )
                        }
                        items(NodeOrigin.entries) { orig ->
                            val cnt = NodeCatalog.all.count { it.origin == orig }
                            FilterChip(
                                selected = selectedOrigin == orig,
                                onClick = { selectedOrigin = if (selectedOrigin == orig) null else orig },
                                label = { Text("${orig.badge} ($cnt)", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = FlowColors.AccentCoral, selectedLabelColor = Color.White)
                            )
                        }
                    }

                    // All 7 Categories Filter Row
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("All Categories", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = FlowColors.DeviceCyan, selectedLabelColor = Color.Black)
                            )
                        }
                        items(NodeCategory.entries) { cat ->
                            val cnt = NodeCatalog.all.count { it.category == cat }
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text("${cat.label} ($cnt)", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cat.accentColor(), selectedLabelColor = Color.White)
                            )
                        }
                    }
                }

                // Full-screen scrollable node list
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    items(filtered, key = { it.id }) { spec ->
                        val accent = spec.category.accentColor()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(FlowColors.SurfaceElevated)
                                .border(1.dp, FlowColors.Border, RoundedCornerShape(14.dp))
                                .clickable { onSelectSpec(spec) }
                                .padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(spec.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = FlowColors.TextPrimary)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(accent.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(spec.origin.badge, fontSize = 9.sp, color = accent, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(spec.description, fontSize = 11.sp, color = FlowColors.TextSecondary, lineHeight = 15.sp)
                                if (spec.requiredPermission != null) {
                                    Spacer(Modifier.height(3.dp))
                                    Text("Requires: ${spec.requiredPermission}", fontSize = 10.sp, color = FlowColors.TriggerAmber, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(28.dp)) }
                }
            }
        }
    }
}
