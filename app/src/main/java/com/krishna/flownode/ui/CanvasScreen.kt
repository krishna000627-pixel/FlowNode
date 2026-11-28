@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.model.NodeRunStatus
import com.krishna.flownode.model.WorkflowNode
import com.krishna.flownode.ui.theme.FlowColors
import com.krishna.flownode.ui.theme.accentColor
import kotlin.math.roundToInt

private val CARD_WIDTH_DP = 196.dp
private val CARD_HEIGHT_DP = 92.dp

@Composable
fun CanvasScreen(state: MainUiState, vm: MainViewModel) {
    val workflow = state.activeWorkflow
    var panX by remember(workflow?.id) { mutableFloatStateOf(32f) }
    var panY by remember(workflow?.id) { mutableFloatStateOf(48f) }
    var zoom by remember(workflow?.id) { mutableFloatStateOf(0.90f) }

    var showNodePicker by remember { mutableStateOf(false) }
    var showWfMenu by remember { mutableStateOf(false) }
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    var connectFromNodeId by remember { mutableStateOf<String?>(null) }
    var connectBranch by remember { mutableStateOf("main") }

    val density = LocalDensity.current
    val cardWpx = with(density) { CARD_WIDTH_DP.toPx() }
    val cardHpx = with(density) { CARD_HEIGHT_DP.toPx() }

    Column(modifier = Modifier.fillMaxSize()) {
        // Preview-style Top App Bar with Coral Run Pill
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(FlowColors.AccentCoral))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = workflow?.name ?: "No Workflow Selected",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (connectFromNodeId != null) {
                                "Tap target node to connect ($connectBranch)"
                            } else {
                                "${workflow?.nodes?.size ?: 0} nodes · ${workflow?.edges?.size ?: 0} wires · v2.1.0"
                            },
                            fontSize = 11.sp,
                            color = if (connectFromNodeId != null) FlowColors.AccentCoral else FlowColors.TextSecondary
                        )
                    }
                }
            },
            actions = {
                Button(
                    onClick = { vm.runActiveWorkflow() },
                    enabled = workflow != null && !state.isRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = FlowColors.AccentCoral),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(end = 10.dp).height(34.dp)
                ) {
                    if (state.isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(" Run", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = FlowColors.Surface, titleContentColor = FlowColors.TextPrimary)
        )

        // Preview-style Workflow Quick Switcher & Zoom Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF13161F))
                .border(1.dp, Color(0xFF242938))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FlowColors.SurfaceElevated)
                        .border(1.dp, FlowColors.Border, RoundedCornerShape(10.dp))
                        .clickable { showWfMenu = true }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = workflow?.name ?: "Select workflow",
                        fontSize = 12.sp,
                        color = FlowColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = FlowColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = showWfMenu,
                    onDismissRequest = { showWfMenu = false },
                    modifier = Modifier.background(FlowColors.SurfaceElevated)
                ) {
                    state.workflows.forEach { wfItem ->
                        DropdownMenuItem(
                            text = { Text(wfItem.name, color = FlowColors.TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                vm.openWorkflowInCanvas(wfItem.id)
                                showWfMenu = false
                            }
                        )
                    }
                }
            }

            SmallToolbarChip("−") { zoom = (zoom - 0.1f).coerceAtLeast(0.50f) }
            Text("${(zoom * 100).roundToInt()}%", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = FlowColors.TextSecondary)
            SmallToolbarChip("+") { zoom = (zoom + 0.1f).coerceAtMost(1.5f) }
            SmallToolbarChip("Fit") { panX = 32f; panY = 48f; zoom = 0.90f }
        }

        if (workflow == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Select or create a workflow first", color = FlowColors.TextSecondary)
            }
            return
        }

        // Dot-Grid Interactive Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(FlowColors.CanvasBg)
                .pointerInput(workflow.id) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.50f, 1.5f)
                        panX += pan.x
                        panY += pan.y
                    }
                }
        ) {
            // 1. Dot Grid + Smooth Bezier Wires
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 28f * zoom
                val startX = ((panX % step) + step) % step
                val startY = ((panY % step) + step) % step
                var gx = startX
                while (gx < size.width) {
                    var gy = startY
                    while (gy < size.height) {
                        drawCircle(FlowColors.GridDot, (1.6f * zoom).coerceAtLeast(1f), Offset(gx, gy))
                        gy += step
                    }
                    gx += step
                }

                val nodeMap = workflow.nodes.associateBy { it.id }
                workflow.edges.forEach { edge ->
                    val from = nodeMap[edge.fromNodeId] ?: return@forEach
                    val to = nodeMap[edge.toNodeId] ?: return@forEach
                    val startPt = Offset(
                        x = (from.x + cardWpx) * zoom + panX,
                        y = (from.y + cardHpx / 2f) * zoom + panY
                    )
                    val endPt = Offset(
                        x = to.x * zoom + panX,
                        y = (to.y + cardHpx / 2f) * zoom + panY
                    )
                    val dx = ((endPt.x - startPt.x) * 0.5f).coerceAtLeast(64f * zoom)
                    val path = Path().apply {
                        moveTo(startPt.x, startPt.y)
                        cubicTo(startPt.x + dx, startPt.y, endPt.x - dx, endPt.y, endPt.x, endPt.y)
                    }
                    val edgeColor = when {
                        state.nodeStatuses[from.id] == NodeRunStatus.SUCCESS && state.nodeStatuses[to.id] == NodeRunStatus.SUCCESS -> FlowColors.SuccessGreen
                        edge.branch == "true" -> FlowColors.SuccessGreen
                        edge.branch == "false" -> FlowColors.ErrorRed
                        else -> Color(0xFF6B7280)
                    }
                    drawPath(path, edgeColor, style = Stroke(width = 2.8f * zoom, cap = StrokeCap.Round))
                    drawCircle(edgeColor, 4.5f * zoom, endPt)
                }
            }

            // 2. Crisp Preview-Grade Node Cards (scaled cleanly via graphicsLayer!)
            workflow.nodes.forEach { node ->
                val screenX = (node.x * zoom + panX).roundToInt()
                val screenY = (node.y * zoom + panY).roundToInt()
                val status = state.nodeStatuses[node.id] ?: NodeRunStatus.IDLE
                val isSource = connectFromNodeId == node.id

                PreviewGradeNodeCard(
                    node = node,
                    status = status,
                    isConnectSource = isSource,
                    modifier = Modifier
                        .offset { IntOffset(screenX, screenY) }
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                        .width(CARD_WIDTH_DP)
                        .height(CARD_HEIGHT_DP)
                        .pointerInput(node.id, zoom) {
                            detectDragGestures(onDragEnd = { vm.commitWorkflowToDisk() }) { change, dragAmount ->
                                change.consume()
                                vm.moveNode(node.id, dragAmount.x / zoom, dragAmount.y / zoom)
                            }
                        },
                    onTap = {
                        if (connectFromNodeId != null) {
                            vm.connectNodes(connectFromNodeId!!, node.id, connectBranch)
                            connectFromNodeId = null
                        } else {
                            selectedNodeId = node.id
                        }
                    },
                    onStartConnect = {
                        connectFromNodeId = if (connectFromNodeId == node.id) null else node.id
                        connectBranch = if (node.typeId.startsWith("logic_if") || node.typeId.startsWith("constraint_") || node.typeId == "ai_prompt_guard") "true" else "main"
                    }
                )
            }

            // 3. Preview-Style Extended Coral "+ Add Node" Pill FAB
            ExtendedFloatingActionButton(
                onClick = { showNodePicker = true },
                containerColor = FlowColors.AccentCoral,
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
                icon = { Icon(Icons.Rounded.Add, contentDescription = "Add Node") },
                text = { Text("Add Node", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }

        // 4. Preview-Style Bottom Live Output Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FlowColors.Surface)
                .border(1.dp, FlowColors.Border)
                .clickable { vm.selectTab(MainTab.EXECUTIONS) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val rec = state.lastRunRecord
            val lastStep = rec?.steps?.lastOrNull()
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        state.isRunning -> "Running ${workflow.name}..."
                        rec == null -> "Ready · Drag nodes, tap to edit, or press Run"
                        rec.success -> "Run Passed · ${rec.durationMs}ms (${rec.steps.size} steps)"
                        else -> "Run Failed · ${rec.durationMs}ms"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        state.isRunning -> FlowColors.TriggerAmber
                        rec == null || rec.success -> FlowColors.SuccessGreen
                        else -> FlowColors.ErrorRed
                    }
                )
                Text(
                    text = lastStep?.errorMessage ?: lastStep?.outputJson ?: "Tap Logs → to inspect execution payloads",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = FlowColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text("Logs →", fontSize = 12.sp, color = FlowColors.AccentCoral, fontWeight = FontWeight.Bold)
        }
    }

    if (showNodePicker) {
        NodePickerSheet(
            onDismiss = { showNodePicker = false },
            onSelectSpec = { spec ->
                vm.addNode(spec)
                showNodePicker = false
            }
        )
    }

    val editingNode = workflow?.nodes?.firstOrNull { it.id == selectedNodeId }
    if (workflow != null && editingNode != null) {
        NodeConfigSheet(
            node = editingNode,
            outgoingEdges = workflow.edges.filter { it.fromNodeId == editingNode.id },
            allNodes = workflow.nodes,
            onDismiss = { selectedNodeId = null },
            onSave = { updated -> vm.updateNode(updated); selectedNodeId = null },
            onDelete = { vm.deleteNode(editingNode.id); selectedNodeId = null },
            onStartConnect = { branch -> connectFromNodeId = editingNode.id; connectBranch = branch; selectedNodeId = null },
            onDeleteEdge = { edgeId -> vm.deleteEdge(edgeId) },
            onOpenPermissions = { selectedNodeId = null; vm.selectTab(MainTab.SETTINGS) }
        )
    }
}

@Composable
private fun SmallToolbarChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(FlowColors.SurfaceElevated)
            .border(1.dp, FlowColors.Border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FlowColors.TextPrimary)
    }
}

@Composable
private fun PreviewGradeNodeCard(
    node: WorkflowNode,
    status: NodeRunStatus,
    isConnectSource: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    onStartConnect: () -> Unit
) {
    val spec = node.spec()
    val accent = spec.category.accentColor()
    val borderColor = when {
        isConnectSource -> FlowColors.AccentCoral
        status == NodeRunStatus.RUNNING -> FlowColors.TriggerAmber
        status == NodeRunStatus.SUCCESS -> FlowColors.SuccessGreen
        status == NodeRunStatus.ERROR -> FlowColors.ErrorRed
        else -> FlowColors.Border
    }

    Box(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(FlowColors.SurfaceElevated)
            .border(if (isConnectSource || status != NodeRunStatus.IDLE) 2.dp else 1.5.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onTap() }
    ) {
        // Left vibrant category strip (identical to preview)
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(accent)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 13.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${spec.origin.badge} · ${spec.category.label}".uppercase(),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                when (status) {
                    NodeRunStatus.SUCCESS -> Icon(Icons.Rounded.CheckCircle, null, tint = FlowColors.SuccessGreen, modifier = Modifier.size(14.dp))
                    NodeRunStatus.ERROR -> Icon(Icons.Rounded.Error, null, tint = FlowColors.ErrorRed, modifier = Modifier.size(14.dp))
                    NodeRunStatus.RUNNING -> CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = FlowColors.TriggerAmber)
                    else -> Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF4B5563)))
                }
            }

            Text(
                text = node.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = FlowColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = spec.name,
                    fontSize = 10.sp,
                    color = FlowColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isConnectSource) FlowColors.AccentCoral else FlowColors.CanvasBg)
                        .border(1.dp, if (isConnectSource) FlowColors.AccentCoral else FlowColors.Border, CircleShape)
                        .clickable { onStartConnect() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = "Connect", tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}
