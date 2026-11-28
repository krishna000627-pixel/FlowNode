package com.krishna.flownode.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.WorkflowEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class FlowQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "FlowNode"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            updateTile()
        }

        val payload = JsonObject(
            mapOf(
                "tileSlot" to JsonPrimitive("1"),
                "timestamp" to JsonPrimitive(System.currentTimeMillis())
            )
        ).toString()

        CoroutineScope(Dispatchers.IO).launch {
            val repo = WorkflowRepository(applicationContext)
            val engine = WorkflowEngine(applicationContext, repo)
            val matching = repo.loadWorkflows().filter { wf ->
                wf.isActive && wf.nodes.any { it.typeId == "trigger_quick_tile" }
            }
            matching.forEach { wf ->
                engine.execute(wf, triggerSource = "Quick Tile", overrideInputJson = payload)
            }
            CoroutineScope(Dispatchers.Main).launch {
                val msg = if (matching.isEmpty()) "No active Quick Tile workflow" else "Triggered ${matching.size} workflow(s)"
                Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
                qsTile?.apply {
                    state = Tile.STATE_INACTIVE
                    updateTile()
                }
            }
        }
    }
}
