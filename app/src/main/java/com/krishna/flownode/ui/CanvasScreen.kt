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
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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

private const val NODE_WIDTH_PX = 216f
private const val NODE_HEIGHT_PX = 108f

@Composable
fun CanvasScreen(state: MainUiState, vm: MainViewModel) {
    val workflow = state.activeWorkflow
    var panX by remember(workflow?.id) { mutableFloatStateOf(40f) }
    var panY by remember(workflow?.id) { mutableFloatStateOf(80f) }
    var zoom by remember(workflow?.id) { mutableFloatStateOf(0.85f) }

    var showNodePicker by remember { mutableStateOf(false) }
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    var connectFromNodeId by remember { mutableStateOf<String?>(null) }
    var connectBranch by remember { mutableStateOf("main") }

    val density = LocalDensity.current

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = workflow?.name ?: "No Workflow Selected",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (connectFromNodeId != null) {
                            "Tap target node to wire ($connectBranch)"
                        } else {
                            "${workflow?.nodes?.size ?: 0} nodes · ${(zoom * 100).roundToInt()}%"
                        },
                        fontSize = 11.sp,
                        color = if (connectFromNodeId != null) FlowColors.AccentCoral else FlowColors.TextSecondary
                    )
                }
            },
            actions = {
                IconButton(onClick = { panX = 40f; panY = 80f; zoom = 0.85f }) {
                    Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Reset View", tint = FlowColors.TextSecondary)
                }
                IconButton(onClick = { vm.runActiveWorkflow() }, enabled = workflow != null && !state.isRunning) {
                    if (state.isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = FlowColors.AccentCoral)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Run Workflow", tint = FlowColors.AccentCoral)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = FlowColors.Surface, titleContentColor = FlowColors.TextPrimary)
        )

        if (workflow == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Select or create a workflow first", color = FlowColors.TextSecondary)
            }
            return
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(FlowColors.CanvasBg)
                .pointerInput(workflow.id) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.45f, 1.8f)
                        panX += pan.x
                        panY += pan.y
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 36f * zoom
                val startX = ((panX % step) + step) % step
                val startY = ((panY % step) + step) % step
                var gx = startX
                while (gx < size.width) {
                    var gy = startY
                    while (gy < size.height) {
                        drawCircle(FlowColors.GridDot, (1.8f * zoom).coerceAtLeast(1f), Offset(gx, gy))
                        gy += step
                    }
                    gx += step
                }

                val nodeMap = workflow.nodes.associateBy { it.id }
                workflow.edges.forEach { edge ->
                    val from = nodeMap[edge.fromNodeId] ?: return@forEach
                    val to = nodeMap[edge.toNodeId] ?: return@forEach
                    val startPt = Offset((from.x + NODE_WIDTH_PX) * zoom + panX, (from.y + NODE_HEIGHT_PX / 2f) * zoom + panY)
                    val endPt = Offset(to.x * zoom + panX, (to.y + NODE_HEIGHT_PX / 2f) * zoom + panY)
                    val dx = ((endPt.x - startPt.x) * 0.5f).coerceAtLeast(60f * zoom)
                    val path = Path().apply {
                        moveTo(startPt.x, startPt.y)
                        cubicTo(startPt.x + dx, startPt.y, endPt.x - dx, endPt.y, endPt.x, endPt.y)
                    }
                    val edgeColor = when {
                        state.nodeStatuses[from.id] == NodeRunStatus.SUCCESS && state.nodeStatuses[to.id] == NodeRunStatus.SUCCESS -> FlowColors.SuccessGreen
                        edge.branch == "true" -> FlowColors.SuccessGreen.copy(alpha = 0.85f)
                        edge.branch == "false" -> FlowColors.ErrorRed.copy(alpha = 0.85f)
                        else -> FlowColors.TextSecondary.copy(alpha = 0.7f)
                    }
                    drawPath(path, edgeColor, style = Stroke(width = 3f * zoom, cap = StrokeCap.Round))
                    drawCircle(edgeColor, 4.5f * zoom, endPt)
                }
            }

            workflow.nodes.forEach { node ->
                val screenX = (node.x * zoom + panX).roundToInt()
                val screenY = (node.y * zoom + panY).roundToInt()
                val cardW = with(density) { (NODE_WIDTH_PX * zoom).toDp() }
                val cardH = with(density) { (NODE_HEIGHT_PX * zoom).toDp() }
                val status = state.nodeStatuses[node.id] ?: NodeRunStatus.IDLE
                val isSource = connectFromNodeId == node.id

                NodeCanvasCard(
                    node = node,
                    status = status,
                    isConnectSource = isSource,
                    modifier = Modifier
                        .offset { IntOffset(screenX, screenY) }
                        .width(cardW)
                        .height(cardH)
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

            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallFloatingActionButton(
                        onClick = { zoom = (zoom - 0.15f).coerceAtLeast(0.45f) },
                        containerColor = FlowColors.SurfaceElevated,
                        contentColor = FlowColors.TextPrimary
                    ) { Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom Out") }
                    SmallFloatingActionButton(
                        onClick = { zoom = (zoom + 0.15f).coerceAtMost(1.8f) },
                        containerColor = FlowColors.SurfaceElevated,
                        contentColor = FlowColors.TextPrimary
                    ) { Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom In") }
                }
                FloatingActionButton(
                    onClick = { showNodePicker = true },
                    containerColor = FlowColors.AccentCoral,
                    contentColor = Color.White
                ) { Icon(Icons.Rounded.Add, contentDescription = "Add Node") }
            }
        }

        state.lastRunRecord?.let { rec ->
            val lastStep = rec.steps.lastOrNull()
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (rec.success) "Run Passed · ${rec.durationMs}ms" else "Run Failed · ${rec.durationMs}ms",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (rec.success) FlowColors.SuccessGreen else FlowColors.ErrorRed
                    )
                    Text(
                        text = lastStep?.errorMessage ?: lastStep?.outputJson ?: "No output",
                        fontSize = 11.sp,
                        color = FlowColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text("Inspect →", fontSize = 12.sp, color = FlowColors.AccentCoral, fontWeight = FontWeight.Medium)
            }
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
private fun NodeCanvasCard(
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
            .clip(RoundedCornerShape(12.dp))
            .background(FlowColors.SurfaceElevated)
            .border(if (isConnectSource || status != NodeRunStatus.IDLE) 2.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable { onTap() }
    ) {
        Box(modifier = Modifier.width(5.dp).fillMaxSize().background(accent))
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 11.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${spec.origin.badge} · ${spec.category.label}".uppercase(), fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                when (status) {
                    NodeRunStatus.SUCCESS -> Icon(Icons.Rounded.CheckCircle, null, tint = FlowColors.SuccessGreen, modifier = Modifier.size(13.dp))
                    NodeRunStatus.ERROR -> Icon(Icons.Rounded.Error, null, tint = FlowColors.ErrorRed, modifier = Modifier.size(13.dp))
                    NodeRunStatus.RUNNING -> CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = FlowColors.TriggerAmber)
                    else -> {}
                }
            }
            Text(node.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = FlowColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(spec.name, fontSize = 9.sp, color = FlowColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier.size(20.dp).clip(CircleShape).background(if (isConnectSource) FlowColors.AccentCoral else FlowColors.Border).clickable { onStartConnect() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = "Connect", tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}
