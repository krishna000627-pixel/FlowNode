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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    val filtered = NodeCatalog.all.filter { spec ->
        val catOk = selectedCategory == null || spec.category == selectedCategory
        val originOk = selectedOrigin == null || spec.origin == selectedOrigin
        val qOk = query.isBlank() ||
            spec.name.contains(query, ignoreCase = true) ||
            spec.description.contains(query, ignoreCase = true) ||
            spec.id.contains(query, ignoreCase = true)
        catOk && originOk && qOk
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = FlowColors.Surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Node Library", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = FlowColors.TextPrimary)
                Text("${filtered.size} / ${NodeCatalog.all.size} nodes", fontSize = 12.sp, color = FlowColors.AccentCoral)
            }
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search WhatsApp, SMS, Gemini, HTTP, Torch, Lock...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = selectedOrigin == null, onClick = { selectedOrigin = null }, label = { Text("All Sources") }) }
                items(NodeOrigin.entries) { orig ->
                    FilterChip(
                        selected = selectedOrigin == orig,
                        onClick = { selectedOrigin = if (selectedOrigin == orig) null else orig },
                        label = { Text(orig.badge) }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = selectedCategory == null, onClick = { selectedCategory = null }, label = { Text("All Categories") }) }
                items(NodeCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            LazyColumn(modifier = Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { spec ->
                    val accent = spec.category.accentColor()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FlowColors.SurfaceElevated)
                            .border(1.dp, FlowColors.Border, RoundedCornerShape(12.dp))
                            .clickable { onSelectSpec(spec) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accent))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(spec.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = FlowColors.TextPrimary)
                                Text(spec.origin.badge, fontSize = 10.sp, color = accent, fontWeight = FontWeight.Bold)
                            }
                            Text(spec.description, fontSize = 11.sp, color = FlowColors.TextSecondary)
                            if (spec.requiredPermission != null) {
                                Text("Requires: ${spec.requiredPermission}", fontSize = 10.sp, color = FlowColors.TriggerAmber)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}
