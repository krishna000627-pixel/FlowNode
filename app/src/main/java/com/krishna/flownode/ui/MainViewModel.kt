package com.krishna.flownode.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.ScheduleWorker
import com.krishna.flownode.engine.WebhookServer
import com.krishna.flownode.engine.FlowEventBus
import com.krishna.flownode.engine.WorkflowEngine
import com.krishna.flownode.engine.WorkflowLayoutEngine
import com.krishna.flownode.model.ExecutionRecord
import com.krishna.flownode.model.NodeCategory
import com.krishna.flownode.model.NodeSpec
import com.krishna.flownode.model.NodeRunStatus
import com.krishna.flownode.model.Workflow
import com.krishna.flownode.model.WorkflowEdge
import com.krishna.flownode.model.CustomTriggerDef
import com.krishna.flownode.model.WorkflowNode
import com.krishna.flownode.permissions.PermissionItem
import com.krishna.flownode.permissions.PermissionManager
import com.krishna.flownode.service.FlowKeepAliveService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab(val title: String) {
    WORKFLOWS("Workflows"),
    CANVAS("Canvas"),
    EXECUTIONS("Executions"),
    SETTINGS("Settings")
}

data class MainUiState(
    val currentTab: MainTab = MainTab.WORKFLOWS,
    val workflows: List<Workflow> = emptyList(),
    val activeWorkflowId: String? = null,
    val executions: List<ExecutionRecord> = emptyList(),
    val nodeStatuses: Map<String, NodeRunStatus> = emptyMap(),
    val isRunning: Boolean = false,
    val lastRunRecord: ExecutionRecord? = null,
    val webhookRunning: Boolean = false,
    val keepAliveRunning: Boolean = false,
    val webhookPort: Int = 8787,
    val kvStore: Map<String, String> = emptyMap(),
    val permissions: List<PermissionItem> = emptyList(),
    val customTriggers: List<CustomTriggerDef> = emptyList(),
    val snackbarMessage: String? = null
) {
    val activeWorkflow: Workflow?
        get() = workflows.firstOrNull { it.id == activeWorkflowId } ?: workflows.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = WorkflowRepository(application)
    private val engine = WorkflowEngine(application, repo)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val webhookServer = WebhookServer(viewModelScope) { path, body ->
        val matching = _uiState.value.workflows.firstOrNull { wf ->
            wf.nodes.any { it.typeId == "trigger_webhook" && (it.params["path"] ?: "hook") == path }
        } ?: _uiState.value.activeWorkflow

        if (matching != null) {
            val rec = engine.execute(matching, triggerSource = "Webhook /$path", overrideInputJson = body.ifBlank { null })
            refreshExecutionsAndKv()
            "{\"status\": \"ok\", \"workflow\": \"${matching.name}\", \"executionId\": \"${rec.id}\"}"
        } else {
            "{\"status\": \"not_found\", \"path\": \"$path\"}"
        }
    }

    init {
        val loadedCustom = repo.loadCustomTriggers()
        val loaded = repo.loadWorkflows()
        _uiState.value = MainUiState(
            workflows = loaded,
            activeWorkflowId = loaded.firstOrNull()?.id,
            executions = repo.loadExecutions(),
            webhookPort = repo.webhookPort,
            keepAliveRunning = FlowKeepAliveService.isRunning,
            kvStore = repo.kvAll(),
            permissions = PermissionManager.getAllStatuses(application),
            customTriggers = loadedCustom
        )
        viewModelScope.launch {
            FlowEventBus.executions.collect { rec ->
                refreshExecutionsAndKv()
                _uiState.update { it.copy(lastRunRecord = rec) }
            }
        }
    }

    fun toggleKeepAliveEngine() {
        val app = getApplication<Application>()
        if (FlowKeepAliveService.isRunning) {
            FlowKeepAliveService.stop(app)
            repo.keepAliveEnabled = false
            _uiState.update { it.copy(keepAliveRunning = false, snackbarMessage = "24/7 Background Engine stopped") }
        } else {
            FlowKeepAliveService.start(app)
            repo.keepAliveEnabled = true
            _uiState.update { it.copy(keepAliveRunning = true, snackbarMessage = "24/7 Background Engine started") }
        }
    }

    fun refreshPermissions() {
        _uiState.update { it.copy(permissions = PermissionManager.getAllStatuses(getApplication()), keepAliveRunning = FlowKeepAliveService.isRunning) }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(currentTab = tab) }
        if (tab == MainTab.EXECUTIONS || tab == MainTab.SETTINGS) {
            refreshExecutionsAndKv()
            refreshPermissions()
        }
    }

    fun openWorkflowInCanvas(workflowId: String) {
        _uiState.update {
            it.copy(
                activeWorkflowId = workflowId,
                currentTab = MainTab.CANVAS,
                nodeStatuses = emptyMap(),
                lastRunRecord = null
            )
        }
    }

    fun createNewWorkflow(name: String, description: String) {
        val id = "wf_${System.currentTimeMillis()}"
        val starter = WorkflowNode(
            id = "n_${System.currentTimeMillis()}",
            typeId = "trigger_manual",
            name = "Manual Trigger",
            x = 120f,
            y = 260f
        )
        val wf = Workflow(
            id = id,
            name = name.ifBlank { "Untitled Workflow" },
            description = description.ifBlank { "Custom non-root mobile automation" },
            nodes = listOf(starter),
            edges = emptyList()
        )
        persistWorkflows(listOf(wf) + _uiState.value.workflows)
        openWorkflowInCanvas(id)
        showMessage("Created \"${wf.name}\"")
    }

    fun duplicateWorkflow(workflow: Workflow) {
        val copy = workflow.copy(
            id = "wf_${System.currentTimeMillis()}",
            name = "${workflow.name} (Copy)",
            isActive = false,
            updatedAt = System.currentTimeMillis()
        )
        persistWorkflows(listOf(copy) + _uiState.value.workflows)
        showMessage("Duplicated \"${workflow.name}\"")
    }

    fun deleteWorkflow(workflowId: String) {
        val target = _uiState.value.workflows.firstOrNull { it.id == workflowId }
        if (target != null) ScheduleWorker.syncSchedule(getApplication(), target.copy(isActive = false))
        val remaining = _uiState.value.workflows.filterNot { it.id == workflowId }
        persistWorkflows(remaining)
        if (_uiState.value.activeWorkflowId == workflowId) {
            _uiState.update { it.copy(activeWorkflowId = remaining.firstOrNull()?.id) }
        }
        showMessage("Workflow deleted")
    }

    fun toggleWorkflowActive(workflowId: String) {
        val updated = _uiState.value.workflows.map { wf ->
            if (wf.id == workflowId) {
                val toggled = wf.copy(isActive = !wf.isActive, updatedAt = System.currentTimeMillis())
                ScheduleWorker.syncSchedule(getApplication(), toggled)
                toggled
            } else wf
        }
        persistWorkflows(updated)
    }

    fun addNode(spec: NodeSpec) {
        val wf = _uiState.value.activeWorkflow ?: return
        val maxX = wf.nodes.maxOfOrNull { it.x } ?: 60f
        val avgY = if (wf.nodes.isEmpty()) 260f else wf.nodes.map { it.y }.average().toFloat()
        val newNode = WorkflowNode(
            id = "n_${System.currentTimeMillis()}",
            typeId = spec.id,
            name = spec.name,
            x = maxX + 210f,
            y = avgY,
            params = spec.defaultParams
        )
        val lastNode = wf.nodes.maxByOrNull { it.x }
        val newEdges = if (lastNode != null && spec.category != NodeCategory.TRIGGER) {
            val isBranching = lastNode.typeId in listOf(
                "logic_if", "logic_switch", "logic_filter", "logic_remove_duplicates",
                "constraint_battery", "constraint_time_window", "constraint_network",
                "constraint_screen_lock", "ai_prompt_guard"
            )
            wf.edges + WorkflowEdge("e_${System.currentTimeMillis()}", lastNode.id, newNode.id, if (isBranching) "true" else "main")
        } else wf.edges

        updateActiveWorkflow(wf.copy(nodes = wf.nodes + newNode, edges = newEdges))
    }

    fun autoArrangeActiveWorkflow() {
        val wf = _uiState.value.activeWorkflow ?: return
        val arranged = WorkflowLayoutEngine.autoArrange(wf)
        updateActiveWorkflow(arranged)
        showMessage("Workflow arranged cleanly")
    }

    fun moveNode(nodeId: String, dx: Float, dy: Float) {
        val wf = _uiState.value.activeWorkflow ?: return
        val nodes = wf.nodes.map { n -> if (n.id == nodeId) n.copy(x = n.x + dx, y = n.y + dy) else n }
        updateActiveWorkflow(wf.copy(nodes = nodes), saveDisk = false)
    }

    fun resolveNodeOverlap(movedNodeId: String) {
        val wf = _uiState.value.activeWorkflow ?: return
        val minW = 156f
        val minH = 142f
        val nodes = wf.nodes.toMutableList()
        val idx = nodes.indexOfFirst { it.id == movedNodeId }
        if (idx < 0) return

        var cur = nodes[idx]
        repeat(12) {
            val blocker = nodes.firstOrNull { other ->
                other.id != cur.id &&
                    kotlin.math.abs(cur.x - other.x) < minW &&
                    kotlin.math.abs(cur.y - other.y) < minH
            } ?: return@repeat

            val dx = cur.x - blocker.x
            val dy = cur.y - blocker.y
            val pushX = minW - kotlin.math.abs(dx)
            val pushY = minH - kotlin.math.abs(dy)
            cur = if (pushY <= pushX) {
                cur.copy(y = if (dy >= 0f) blocker.y + minH else blocker.y - minH)
            } else {
                cur.copy(x = if (dx >= 0f) blocker.x + minW else blocker.x - minW)
            }
        }
        nodes[idx] = cur
        updateActiveWorkflow(wf.copy(nodes = nodes), saveDisk = true)
    }

    fun commitWorkflowToDisk() {
        repo.saveWorkflows(_uiState.value.workflows)
    }

    fun updateNode(updatedNode: WorkflowNode) {
        val wf = _uiState.value.activeWorkflow ?: return
        val newWf = wf.copy(nodes = wf.nodes.map { if (it.id == updatedNode.id) updatedNode else it })
        updateActiveWorkflow(newWf)
        ScheduleWorker.syncSchedule(getApplication(), newWf)
    }

    fun deleteNode(nodeId: String) {
        val wf = _uiState.value.activeWorkflow ?: return
        updateActiveWorkflow(
            wf.copy(
                nodes = wf.nodes.filterNot { it.id == nodeId },
                edges = wf.edges.filterNot { it.fromNodeId == nodeId || it.toNodeId == nodeId }
            )
        )
    }

    fun connectNodes(fromId: String, toId: String, branch: String = "main") {
        val wf = _uiState.value.activeWorkflow ?: return
        if (fromId == toId) return
        if (wf.edges.any { it.fromNodeId == fromId && it.toNodeId == toId && it.branch == branch }) return
        updateActiveWorkflow(wf.copy(edges = wf.edges + WorkflowEdge("e_${System.currentTimeMillis()}", fromId, toId, branch)))
        showMessage("Connected nodes ($branch)")
    }

    fun deleteEdge(edgeId: String) {
        val wf = _uiState.value.activeWorkflow ?: return
        updateActiveWorkflow(wf.copy(edges = wf.edges.filterNot { it.id == edgeId }))
    }

    fun runActiveWorkflow() {
        val wf = _uiState.value.activeWorkflow ?: return
        runWorkflow(wf)
    }

    fun runWorkflow(workflow: Workflow) {
        if (_uiState.value.isRunning) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRunning = true,
                    nodeStatuses = workflow.nodes.associate { n -> n.id to NodeRunStatus.IDLE }
                )
            }
            val record = engine.execute(workflow, triggerSource = "Manual") { nodeId, status ->
                _uiState.update { state -> state.copy(nodeStatuses = state.nodeStatuses + (nodeId to status)) }
            }
            refreshExecutionsAndKv()
            _uiState.update {
                it.copy(
                    isRunning = false,
                    lastRunRecord = record,
                    snackbarMessage = if (record.success) {
                        "Executed in ${record.durationMs}ms (${record.steps.size} steps)"
                    } else {
                        "Execution finished with errors"
                    }
                )
            }
        }
    }

    fun exportWorkflowJson(workflow: Workflow): String = repo.exportWorkflowJson(workflow)
    fun exportAllWorkflowsJson(): String = repo.exportAllJson()

    fun getAiBuilderApiKey(): String = repo.aiBuilderApiKey
    fun saveAiBuilderApiKey(key: String) { repo.aiBuilderApiKey = key }

    fun importCustomTriggerJson(raw: String) {
        repo.addCustomTriggerJson(raw)
            .onSuccess { ct ->
                _uiState.update { it.copy(customTriggers = repo.loadCustomTriggers()) }
                showMessage("Added custom trigger \"${ct.name}\" to Node Library!")
            }
            .onFailure { showMessage("Invalid Trigger JSON: ${it.message}") }
    }

    fun importWorkflowJson(raw: String) {
        repo.importWorkflowJson(raw)
            .onSuccess { wf ->
                persistWorkflows(listOf(wf) + _uiState.value.workflows)
                openWorkflowInCanvas(wf.id)
                showMessage("Imported \"${wf.name}\"")
            }
            .onFailure { showMessage("Invalid JSON: ${it.message}") }
    }

    fun toggleWebhookServer() {
        if (webhookServer.isRunning) {
            webhookServer.stop()
            _uiState.update { it.copy(webhookRunning = false, snackbarMessage = "Webhook server stopped") }
        } else {
            val port = _uiState.value.webhookPort
            webhookServer.start(port)
            _uiState.update { it.copy(webhookRunning = true, snackbarMessage = "Webhook listening on :$port") }
        }
    }

    fun updateWebhookPort(port: Int) {
        val safePort = port.coerceIn(1024, 65535)
        repo.webhookPort = safePort
        _uiState.update { it.copy(webhookPort = safePort) }
        if (webhookServer.isRunning) webhookServer.start(safePort)
    }

    fun clearExecutions() {
        repo.clearExecutions()
        _uiState.update { it.copy(executions = emptyList(), lastRunRecord = null, snackbarMessage = "History cleared") }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    private fun refreshExecutionsAndKv() {
        _uiState.update { it.copy(executions = repo.loadExecutions(), kvStore = repo.kvAll()) }
    }

    private fun updateActiveWorkflow(updatedWf: Workflow, saveDisk: Boolean = true) {
        val list = _uiState.value.workflows.map {
            if (it.id == updatedWf.id) updatedWf.copy(updatedAt = System.currentTimeMillis()) else it
        }
        _uiState.update { it.copy(workflows = list) }
        if (saveDisk) repo.saveWorkflows(list)
    }

    private fun persistWorkflows(list: List<Workflow>) {
        _uiState.update { it.copy(workflows = list) }
        repo.saveWorkflows(list)
    }

    override fun onCleared() {
        super.onCleared()
        webhookServer.stop()
    }
}
