@file:OptIn(ExperimentalMaterial3Api::class)

package com.krishna.flownode.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Webhook
import androidx.compose.material.icons.rounded.Wifi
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.model.NodeCategory
import com.krishna.flownode.model.NodeRunStatus
import com.krishna.flownode.model.Workflow
import com.krishna.flownode.model.WorkflowNode
import com.krishna.flownode.ui.theme.FlowColors
import com.krishna.flownode.ui.theme.accentColor
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private const val TILE_SIZE_DP = 76f
private const val NODE_BOX_W_DP = 144f
private const val NODE_BOX_H_DP = 136f

@Composable
fun CanvasScreen(state: MainUiState, vm: MainViewModel) {
    val workflow = state.activeWorkflow
    val density = LocalDensity.current.density

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var panX by remember(workflow?.id) { mutableFloatStateOf(40f) }
    var panY by remember(workflow?.id) { mutableFloatStateOf(80f) }
    var zoom by remember(workflow?.id) { mutableFloatStateOf(0.85f) }

    var showNodePicker by remember { mutableStateOf(false) }
    var showWfMenu by remember { mutableStateOf(false) }
    var showMinimap by remember { mutableStateOf(true) }
    val infiniteTransition = rememberInfiniteTransition(label = "wirePulse")
    val pulseT by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "pulseT"
    )
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    var connectFromNodeId by remember { mutableStateOf<String?>(null) }
    var connectBranch by remember { mutableStateOf("main") }

    fun fitToScreen(wf: Workflow?) {
        if (wf == null || wf.nodes.isEmpty() || viewportSize.width <= 0 || viewportSize.height <= 0) return
        val minX = wf.nodes.minOf { it.x }
        val maxX = wf.nodes.maxOf { it.x + NODE_BOX_W_DP }
        val minY = wf.nodes.minOf { it.y }
        val maxY = wf.nodes.maxOf { it.y + NODE_BOX_H_DP }

        val contentW = (maxX - minX).coerceAtLeast(160f) * density
        val contentH = (maxY - minY).coerceAtLeast(140f) * density
        val pad = 44f * density

        val zx = (viewportSize.width - pad * 2f) / contentW
        val zy = (viewportSize.height - pad * 2f) / contentH
        val targetZoom = min(zx, zy).coerceIn(0.45f, 1.15f)

        zoom = targetZoom
        panX = (viewportSize.width - contentW * targetZoom) / 2f - minX * density * targetZoom
        panY = (viewportSize.height - contentH * targetZoom) / 2f - minY * density * targetZoom
    }

    LaunchedEffect(workflow?.id, viewportSize) {
        if (viewportSize.width > 0 && workflow != null) {
            fitToScreen(workflow)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0.dp),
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
                                "${workflow?.nodes?.size ?: 0} nodes · ${workflow?.edges?.size ?: 0} wires"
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

        // n8n Toolbar: Workflow Switcher + Tidy Auto-Arrange + Fit + Zoom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF13161F))
                .border(1.dp, Color(0xFF242938))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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

            SmallToolbarIconChip(Icons.Rounded.AutoFixHigh, "Tidy") {
                vm.autoArrangeActiveWorkflow()
            }
            if (state.canUndo) SmallToolbarIconChip(Icons.Rounded.Undo, "") { vm.undo() }
            if (state.canRedo) SmallToolbarIconChip(Icons.Rounded.Redo, "") { vm.redo() }
            SmallToolbarChip("Fit") { fitToScreen(workflow) }
            SmallToolbarChip("−") { zoom = (zoom - 0.12f).coerceAtLeast(0.40f) }
            SmallToolbarChip("+") { zoom = (zoom + 0.12f).coerceAtMost(1.6f) }
        }

        if (workflow == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Select or create a workflow first", color = FlowColors.TextSecondary)
            }
            return
        }

        // Dot-Grid n8n Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(FlowColors.CanvasBg)
                .clipToBounds()
                .onSizeChanged { viewportSize = it }
                .pointerInput(workflow.id) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.40f, 1.6f)
                        panX += pan.x
                        panY += pan.y
                    }
                }
        ) {
            // 1. Dot Grid + n8n Smooth Rounded-Bend Wires
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 24f * density * zoom
                if (step >= 8f) {
                    val startX = ((panX % step) + step) % step
                    val startY = ((panY % step) + step) % step
                    var gx = startX
                    while (gx < size.width) {
                        var gy = startY
                        while (gy < size.height) {
                            drawCircle(FlowColors.GridDot, (1.4f * density * zoom).coerceAtLeast(1f), Offset(gx, gy))
                            gy += step
                        }
                        gx += step
                    }
                }

                val nodeMap = workflow.nodes.associateBy { it.id }
                val tileCenterOffsetX = (NODE_BOX_W_DP / 2f) * density
                val tileHalfW = (TILE_SIZE_DP / 2f) * density
                val portYOffset = (TILE_SIZE_DP / 2f) * density

                workflow.edges.forEach { edge ->
                    val from = nodeMap[edge.fromNodeId] ?: return@forEach
                    val to = nodeMap[edge.toNodeId] ?: return@forEach

                    val startPt = Offset(
                        x = (from.x * density + tileCenterOffsetX + tileHalfW) * zoom + panX,
                        y = (from.y * density + portYOffset) * zoom + panY
                    )
                    val endPt = Offset(
                        x = (to.x * density + tileCenterOffsetX - tileHalfW) * zoom + panX,
                        y = (to.y * density + portYOffset) * zoom + panY
                    )

                    val obstacles = workflow.nodes
                        .filter { it.id != from.id && it.id != to.id }
                        .map { obs ->
                            val tileLeft = (obs.x + (NODE_BOX_W_DP - TILE_SIZE_DP) / 2f) * density * zoom + panX
                            val tileTop = obs.y * density * zoom + panY
                            val pad = 6f * density * zoom
                            Rect(
                                left = tileLeft - pad,
                                top = tileTop - pad,
                                right = tileLeft + TILE_SIZE_DP * density * zoom + pad,
                                bottom = tileTop + TILE_SIZE_DP * density * zoom + pad
                            )
                        }
                    val wirePath = buildN8nBendPath(startPt, endPt, density * zoom, obstacles)
                    val isExecuted = state.nodeStatuses[from.id] == NodeRunStatus.SUCCESS &&
                        state.nodeStatuses[to.id] == NodeRunStatus.SUCCESS
                    val edgeColor = when {
                        isExecuted -> FlowColors.SuccessGreen
                        edge.branch == "true" -> FlowColors.SuccessGreen.copy(alpha = 0.9f)
                        edge.branch == "false" -> FlowColors.ErrorRed.copy(alpha = 0.9f)
                        else -> Color(0xFF7B849B)
                    }

                    drawPath(
                        path = wirePath,
                        color = edgeColor,
                        style = Stroke(
                            width = 2.4f * density * zoom,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    // Input arrow dot + animated pulse when running
                    drawCircle(color = edgeColor, radius = 4.2f * density * zoom, center = endPt)
                    drawCircle(color = FlowColors.CanvasBg, radius = 1.8f * density * zoom, center = endPt)
                    if (state.isRunning) {
                        val px = startPt.x + (endPt.x - startPt.x) * pulseT
                        val py = startPt.y + (endPt.y - startPt.y) * pulseT
                        drawCircle(color = FlowColors.AccentCoral, radius = 4.5f * density * zoom, center = Offset(px, py))
                    }
                }
            }

            // 2. Authentic n8n Squircle Icon Nodes (zero clutter!)
            workflow.nodes.forEach { node ->
                val screenX = (node.x * density * zoom + panX).roundToInt()
                val screenY = (node.y * density * zoom + panY).roundToInt()
                val status = state.nodeStatuses[node.id] ?: NodeRunStatus.IDLE
                val isSource = connectFromNodeId == node.id

                N8nNodeTile(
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
                        .width(NODE_BOX_W_DP.dp)
                        .height(NODE_BOX_H_DP.dp)
                        .pointerInput(node.id, zoom) {
                            detectDragGestures(onDragEnd = { vm.commitWorkflowToDisk() }) { change, dragAmount ->
                                change.consume()
                                vm.moveNode(node.id, dragAmount.x / (density * zoom), dragAmount.y / (density * zoom))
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

            // Corner Minimap (tap to toggle)
            if (showMinimap && workflow.nodes.size > 1) {
                val minX = workflow.nodes.minOf { it.x }
                val maxX = workflow.nodes.maxOf { it.x + NODE_BOX_W_DP }.coerceAtLeast(minX + 100f)
                val minY = workflow.nodes.minOf { it.y }
                val maxY = workflow.nodes.maxOf { it.y + NODE_BOX_H_DP }.coerceAtLeast(minY + 100f)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                        .width(104.dp)
                        .height(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(FlowColors.Surface.copy(alpha = 0.88f))
                        .border(1.dp, FlowColors.Border, RoundedCornerShape(10.dp))
                        .clickable { showMinimap = false }
                        .padding(6.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        workflow.nodes.forEach { n ->
                            val nx = ((n.x - minX) / (maxX - minX)) * (size.width - 8f) + 4f
                            val ny = ((n.y - minY) / (maxY - minY)) * (size.height - 8f) + 4f
                            drawCircle(color = n.spec().category.accentColor(), radius = 4f, center = Offset(nx, ny))
                        }
                    }
                }
            }

            // 3. Extended Coral "+ Add Node" Pill FAB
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

        // 4. Bottom Live Output Bar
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
                        rec == null -> "Ready · Drag tiles, tap to edit, or tap Tidy"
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
        val lastStepOut = state.lastRunRecord?.steps?.lastOrNull { it.nodeId == editingNode.id }?.outputJson
        NodeConfigSheet(
            node = editingNode,
            outgoingEdges = workflow.edges.filter { it.fromNodeId == editingNode.id },
            allNodes = workflow.nodes,
            lastOutputJson = lastStepOut,
            onDismiss = { selectedNodeId = null },
            onSave = { updated -> vm.updateNode(updated); selectedNodeId = null },
            onDelete = { vm.deleteNode(editingNode.id); selectedNodeId = null },
            onDuplicate = { vm.duplicateNode(editingNode.id); selectedNodeId = null },
            onPinOutput = { jsonStr -> vm.pinNodeOutput(editingNode.id, jsonStr); selectedNodeId = null },
            onStartConnect = { branch -> connectFromNodeId = editingNode.id; connectBranch = branch; selectedNodeId = null },
            onDeleteEdge = { edgeId -> vm.deleteEdge(edgeId) },
            onOpenPermissions = { selectedNodeId = null; vm.selectTab(MainTab.SETTINGS) }
        )
    }
}

/**
 * Builds an n8n-style smooth orthogonal/S-bend wire with horizontal port stubs and rounded 90-degree bends.
 */
private fun segmentHitsRect(x1: Float, y1: Float, x2: Float, y2: Float, rect: Rect): Boolean {
    val minX = min(x1, x2)
    val maxX = maxOf(x1, x2)
    val minY = min(y1, y2)
    val maxY = maxOf(y1, y2)
    return maxX >= rect.left && minX <= rect.right && maxY >= rect.top && minY <= rect.bottom
}

private fun addRoundedPolyline(path: Path, points: List<Offset>, cornerRadius: Float) {
    if (points.size < 2) return
    path.moveTo(points.first().x, points.first().y)
    for (i in 1 until points.lastIndex) {
        val prev = points[i - 1]
        val curr = points[i]
        val next = points[i + 1]
        val dx1 = curr.x - prev.x
        val dy1 = curr.y - prev.y
        val dx2 = next.x - curr.x
        val dy2 = next.y - curr.y
        val len1 = kotlin.math.hypot(dx1.toDouble(), dy1.toDouble()).toFloat()
        val len2 = kotlin.math.hypot(dx2.toDouble(), dy2.toDouble()).toFloat()
        if (len1 < 1f || len2 < 1f) {
            path.lineTo(curr.x, curr.y)
            continue
        }
        val r = min(cornerRadius, min(len1 * 0.45f, len2 * 0.45f))
        val before = Offset(curr.x - (dx1 / len1) * r, curr.y - (dy1 / len1) * r)
        val after = Offset(curr.x + (dx2 / len2) * r, curr.y + (dy2 / len2) * r)
        path.lineTo(before.x, before.y)
        path.quadraticTo(curr.x, curr.y, after.x, after.y)
    }
    path.lineTo(points.last().x, points.last().y)
}

/**
 * Builds an obstacle-avoiding n8n-style rounded orthogonal wire that bends cleanly around any node block
 * instead of ever passing underneath a node.
 */
private fun buildN8nBendPath(start: Offset, end: Offset, scale: Float, obstacles: List<Rect>): Path {
    val path = Path()
    val dx = end.x - start.x
    val dy = end.y - start.y
    val stub = 24f * scale
    val radius = 16f * scale

    // Check if standard forward orthogonal S-bend is completely clear of all node blocks
    if (dx >= 36f * scale) {
        val midX = start.x + dx * 0.5f
        val blocked = obstacles.any { rect ->
            segmentHitsRect(start.x, start.y, midX, start.y, rect) ||
                segmentHitsRect(midX, start.y, midX, end.y, rect) ||
                segmentHitsRect(midX, end.y, end.x, end.y, rect)
        }
        if (!blocked) {
            if (abs(dy) < 4f * scale) {
                path.moveTo(start.x, start.y)
                path.lineTo(end.x, end.y)
            } else {
                addRoundedPolyline(
                    path,
                    listOf(start, Offset(midX, start.y), Offset(midX, end.y), end),
                    radius
                )
            }
            return path
        }
    }

    // Obstacle detected OR backward loop: route cleanly ABOVE or BELOW all intervening blocks!
    val spanMinX = min(start.x, end.x) - stub
    val spanMaxX = maxOf(start.x, end.x) + stub
    val inCorridor = obstacles.filter { it.right >= spanMinX && it.left <= spanMaxX }

    val topLaneY = (inCorridor.minOfOrNull { it.top } ?: min(start.y, end.y)) - 14f * scale
    val bottomLaneY = (inCorridor.maxOfOrNull { it.bottom } ?: maxOf(start.y, end.y)) + 14f * scale
    val costTop = abs(start.y - topLaneY) + abs(end.y - topLaneY)
    val costBottom = abs(start.y - bottomLaneY) + abs(end.y - bottomLaneY)
    val detourY = if (costTop <= costBottom) topLaneY else bottomLaneY

    val outX = start.x + stub
    val inX = end.x - stub
    addRoundedPolyline(
        path,
        listOf(
            start,
            Offset(outX, start.y),
            Offset(outX, detourY),
            Offset(inX, detourY),
            Offset(inX, end.y),
            end
        ),
        radius
    )
    return path
}

@Composable
private fun SmallToolbarChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(FlowColors.SurfaceElevated)
            .border(1.dp, FlowColors.Border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FlowColors.TextPrimary)
    }
}

@Composable
private fun SmallToolbarIconChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(FlowColors.AccentCoral.copy(alpha = 0.16f))
            .border(1.dp, FlowColors.AccentCoral.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = FlowColors.AccentCoral, modifier = Modifier.size(13.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FlowColors.AccentCoral)
    }
}

@Composable
private fun N8nNodeTile(
    node: WorkflowNode,
    status: NodeRunStatus,
    isConnectSource: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    onStartConnect: () -> Unit
) {
    val spec = node.spec()
    if (node.typeId == "canvas_sticky_note") {
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF332A14))
                .border(1.5.dp, FlowColors.TriggerAmber.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                .clickable { onTap() }
                .padding(10.dp)
        ) {
            Text(node.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FlowColors.TriggerAmber, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(node.params["note"].orEmpty(), fontSize = 10.sp, color = FlowColors.TextPrimary, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    val isTrigger = spec.category == NodeCategory.TRIGGER
    val accent = spec.category.accentColor()
    val tileShape = if (isTrigger) {
        RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 14.dp, bottomEnd = 14.dp)
    } else {
        RoundedCornerShape(16.dp)
    }

    val borderColor = when {
        isConnectSource -> FlowColors.AccentCoral
        status == NodeRunStatus.RUNNING -> FlowColors.TriggerAmber
        status == NodeRunStatus.SUCCESS -> FlowColors.SuccessGreen
        status == NodeRunStatus.ERROR -> FlowColors.ErrorRed
        else -> FlowColors.Border
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Icon Tile + Left Input Port + Right Output Port
        Box(
            modifier = Modifier
                .width(96.dp)
                .height(TILE_SIZE_DP.dp),
            contentAlignment = Alignment.Center
        ) {
            // Main n8n Squircle Tile
            Box(
                modifier = Modifier
                    .size(TILE_SIZE_DP.dp)
                    .shadow(8.dp, tileShape)
                    .clip(tileShape)
                    .background(Color(0xFF1B1F2C))
                    .border(if (isConnectSource || status != NodeRunStatus.IDLE) 2.2.dp else 1.5.dp, borderColor, tileShape)
                    .clickable { onTap() },
                contentAlignment = Alignment.Center
            ) {
                // Soft colored radial glow behind icon
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = nodeIconFor(node.typeId, spec.category),
                        contentDescription = spec.name,
                        tint = accent,
                        modifier = Modifier.size(28.dp)
                    )
                }

                if (!node.pinnedOutputJson.isNullOrBlank()) {
                    Icon(
                        Icons.Rounded.PushPin, null, tint = FlowColors.TriggerAmber,
                        modifier = Modifier.align(Alignment.TopStart).padding(5.dp).size(13.dp)
                    )
                }
                // Corner Execution Status Badge
                when (status) {
                    NodeRunStatus.SUCCESS -> Icon(
                        Icons.Rounded.CheckCircle, null, tint = FlowColors.SuccessGreen,
                        modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(15.dp)
                    )
                    NodeRunStatus.ERROR -> Icon(
                        Icons.Rounded.Error, null, tint = FlowColors.ErrorRed,
                        modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(15.dp)
                    )
                    NodeRunStatus.RUNNING -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(13.dp),
                        strokeWidth = 2.dp, color = FlowColors.TriggerAmber
                    )
                    else -> {}
                }
            }

            // Left Input Port Dot (omitted on Trigger nodes just like real n8n!)
            if (!isTrigger) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = 5.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(FlowColors.CanvasBg)
                        .border(2.dp, Color(0xFF7B849B), CircleShape)
                )
            }

            // Right Output Port Handle (tap to wire to another node!)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = (-3).dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (isConnectSource) FlowColors.AccentCoral else FlowColors.SurfaceElevated)
                    .border(1.8.dp, if (isConnectSource) FlowColors.AccentCoral else Color(0xFF8E98B3), CircleShape)
                    .clickable { onStartConnect() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Wire", tint = Color.White, modifier = Modifier.size(10.dp))
            }
        }

        Spacer(Modifier.height(6.dp))

        // Clean Below-Tile Node Name & Type (exact n8n style!)
        Text(
            text = node.name,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = FlowColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        )
        Text(
            text = spec.name,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            color = FlowColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        )
    }
}

private fun nodeIconFor(typeId: String, category: NodeCategory): ImageVector = when {
    typeId.contains("whatsapp") || typeId.contains("direct_reply") -> Icons.Rounded.Chat
    typeId.contains("sms") -> Icons.Rounded.Sms
    typeId.contains("gemini") || typeId.contains("openai") || typeId.contains("ai_") -> Icons.Rounded.AutoAwesome
    typeId.contains("webhook") -> Icons.Rounded.Webhook
    typeId.contains("schedule") -> Icons.Rounded.Schedule
    typeId.contains("http") || typeId.contains("graphql") || typeId.contains("rss") || typeId.contains("ping") -> Icons.Rounded.Http
    typeId.contains("if") || typeId.contains("switch") || typeId.contains("constraint") -> Icons.Rounded.AltRoute
    typeId.contains("torch") || typeId.contains("ring_finder") -> Icons.Rounded.FlashlightOn
    typeId.contains("notif") -> Icons.Rounded.Notifications
    typeId.contains("volume") || typeId.contains("dnd") -> Icons.Rounded.VolumeUp
    typeId.contains("battery") -> Icons.Rounded.BatteryChargingFull
    typeId.contains("wifi") -> Icons.Rounded.Wifi
    typeId.contains("bluetooth") -> Icons.Rounded.Bluetooth
    typeId.contains("clipboard") -> Icons.Rounded.ContentCopy
    typeId.contains("file") -> Icons.Rounded.Folder
    typeId.contains("kv_storage") -> Icons.Rounded.Storage
    typeId.contains("crypto") || typeId.contains("jwt") || typeId.contains("totp") -> Icons.Rounded.Security
    typeId.contains("json") -> Icons.Rounded.DataObject
    typeId.contains("code") -> Icons.Rounded.Code
    typeId.contains("lock") -> Icons.Rounded.Lock
    category == NodeCategory.TRIGGER -> Icons.Rounded.Bolt
    category == NodeCategory.LOGIC -> Icons.Rounded.AltRoute
    category == NodeCategory.DATA -> Icons.Rounded.DataObject
    category == NodeCategory.MESSAGING_AI -> Icons.Rounded.Chat
    category == NodeCategory.DEVICE -> Icons.Rounded.Smartphone
    category == NodeCategory.UI_ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
    else -> Icons.Rounded.Http
}
