package com.krishna.flownode.engine

import com.krishna.flownode.model.NodeCategory
import com.krishna.flownode.model.Workflow

object WorkflowLayoutEngine {

    private const val COL_SPACING_DP = 210f
    private const val ROW_SPACING_DP = 152f
    private const val START_X_DP = 40f
    private const val CENTER_Y_DP = 220f

    fun autoArrange(workflow: Workflow): Workflow {
        if (workflow.nodes.isEmpty()) return workflow

        val incomingTargets = workflow.edges.map { it.toNodeId }.toSet()
        val roots = workflow.nodes.filter {
            it.spec().category == NodeCategory.TRIGGER || it.id !in incomingTargets
        }.ifEmpty { listOf(workflow.nodes.first()) }

        val outgoingMap = workflow.edges.groupBy { it.fromNodeId }
        val colOf = mutableMapOf<String, Int>()
        val queue = ArrayDeque<String>()

        roots.forEach { r ->
            colOf[r.id] = 0
            queue.add(r.id)
        }

        var safety = 0
        while (queue.isNotEmpty() && safety < 500) {
            safety++
            val curId = queue.removeFirst()
            val curCol = colOf[curId] ?: 0
            val edges = outgoingMap[curId].orEmpty()
            for (edge in edges) {
                val nextId = edge.toNodeId
                val nextCol = curCol + 1
                val prev = colOf[nextId]
                if (prev == null || (nextCol > prev && nextCol < workflow.nodes.size)) {
                    colOf[nextId] = nextCol
                    queue.add(nextId)
                }
            }
        }

        // Any disconnected nodes go into the next column after max
        val maxCol = colOf.values.maxOrNull() ?: 0
        workflow.nodes.forEach { n ->
            if (n.id !in colOf) {
                colOf[n.id] = maxCol + 1
            }
        }

        val byCol = workflow.nodes.groupBy { colOf[it.id] ?: 0 }
        val posMap = mutableMapOf<String, Pair<Float, Float>>()

        byCol.forEach { (col, nodesInCol) ->
            val count = nodesInCol.size
            val totalHeight = (count - 1) * ROW_SPACING_DP
            val topY = CENTER_Y_DP - totalHeight / 2f
            nodesInCol.forEachIndexed { idx, node ->
                val x = START_X_DP + col * COL_SPACING_DP
                val y = topY + idx * ROW_SPACING_DP
                posMap[node.id] = x to y
            }
        }

        val laidOut = workflow.nodes.map { node ->
            val (nx, ny) = posMap[node.id] ?: (node.x to node.y)
            node.copy(x = nx, y = ny)
        }
        return workflow.copy(nodes = laidOut)
    }
}
