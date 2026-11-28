package com.krishna.flownode.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.krishna.flownode.data.CredentialsVault
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.DiagnosticCheck
import com.krishna.flownode.engine.FlowEventBus
import com.krishna.flownode.engine.ScheduleWorker
import com.krishna.flownode.engine.SelfTester
import com.krishna.flownode.engine.WebhookServer
import com.krishna.flownode.engine.WorkflowEngine
import com.krishna.flownode.engine.WorkflowLayoutEngine
import com.krishna.flownode.model.CustomTriggerDef
import com.krishna.flownode.model.ExecutionRecord
import com.krishna.flownode.model.NodeCategory
import com.krishna.flownode.model.NodeRunStatus
import com.krishna.flownode.model.NodeSpec
import com.krishna.flownode.model.Workflow
import com.krishna.flownode.model.WorkflowEdge
import com.krishna.flownode.model.WorkflowNode
import com.krishna.flownode.permissions.PermissionItem
import com.krishna.flownode.permissions.PermissionManager
import com.krishna.flownode.service.FlowKeepAliveService
import com.krishna.flownode.service.FlowOverlayService
import com.krishna.flownode.util.ShortcutHelper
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
    val webhookPort: Int = 8787,
    val lanIp: String = "127.0.0.1",
    val keepAliveRunning: Boolean = false,
    val overlayRunning: Boolean = false,
    val kvStore: Map<String, String> = emptyMap(),
    val credentialsMasked: Map<String, String> = emptyMap(),
    val permissions: List<PermissionItem> = emptyList(),
    val customTriggers: List<CustomTriggerDef> = emptyList(),
    val selfTestResults: List<DiagnosticCheck> = emptyList(),
    val isSelfTesting: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val snackbarMessage: String? = null
) {
    val activeWorkflow: Workflow?
        get() = workflows.firstOrNull { it.id == activeWorkflowId } ?: workflows.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = WorkflowRepository(application)
    private val vault = CredentialsVault(application)
    private val engine = WorkflowEngine(application, repo)

    private val undoStack = ArrayDeque<Workflow>()
    private val redoStack = ArrayDeque<Workflow>()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val webhookServer = WebhookServer(viewModelScope) { method, path, body ->
        if (method == "GET" && (path.isBlank() || path == "index.html")) {
            "text/html" to buildLanDashboardHtml()
        } else if (path.startsWith("run/")) {
            val wfId = path.removePrefix("run/")
            val target = _uiState.value.workflows.firstOrNull { it.id == wfId }
            if (target != null) {
                val rec = engine.execute(target, triggerSource = "LAN Console", overrideInputJson = body.ifBlank { null })
                "application/json" to "{\"status\": \"ok\", \"workflow\": \"${target.name}\", \"success\": ${rec.success}, \"durationMs\": ${rec.durationMs}}"
            } else {
                "application/json" to "{\"status\": \"not_found\"}"
            }
        } else {
            val matching = _uiState.value.workflows.firstOrNull { wf ->
                wf.nodes.any { it.typeId == "trigger_webhook" && (it.params["path"] ?: "hook") == path }
            } ?: _uiState.value.activeWorkflow
            if (matching != null) {
                val rec = engine.execute(matching, triggerSource = "Webhook /$path", overrideInputJson = body.ifBlank { null })
                val respondStep = rec.steps.lastOrNull { it.typeId == "net_webhook_respond" }
                val out = respondStep?.outputJson ?: "{\"status\": \"ok\", \"workflow\": \"${matching.name}\", \"executionId\": \"${rec.id}\"}"
                "application/json" to out
            } else {
                "application/json" to "{\"status\": \"not_found\", \"path\": \"$path\"}"
            }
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
            lanIp = WebhookServer.localLanIp(),
            keepAliveRunning = FlowKeepAliveService.isRunning,
            overlayRunning = FlowOverlayService.isRunning,
            kvStore = repo.kvAll(),
            credentialsMasked = vault.listMasked(),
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

    private fun buildLanDashboardHtml(): String {
        val items = _uiState.value.workflows.joinToString("") { wf ->
            "<div style='background:#161922;border:1px solid #2c3245;border-radius:14px;padding:14px;margin:10px 0;display:flex;justify-content:space-between;align-items:center'>" +
                "<div><b>${wf.name}</b><div style='font-size:12px;color:#9ca3af'>${wf.nodes.size} nodes · ${if (wf.isActive) "ACTIVE" else "OFF"}</div></div>" +
                "<button onclick=\"fetch('/run/${wf.id}',{method:'POST'}).then(r=>r.text()).then(t=>alert(t))\" style='background:#ff6d5a;color:#fff;border:none;border-radius:10px;padding:8px 14px;font-weight:700;cursor:pointer'>▶ Run</button></div>"
        }
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><title>FlowNode LAN Console</title></head>" +
            "<body style='background:#0e1015;color:#f3f4f6;font-family:sans-serif;max-width:600px;margin:0 auto;padding:20px'>" +
            "<h2 style='color:#ff6d5a'>FlowNode v3.0.0 LAN Console</h2><p style='color:#9ca3af;font-size:13px'>Trigger any workflow on your phone over Wi-Fi</p>$items</body></html>"
    }

    private fun pushUndo(wf: Workflow) {
        undoStack.addLast(wf)
        if (undoStack.size > 25) undoStack.removeFirst()
        redoStack.clear()
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    fun undo() {
        val current = _uiState.value.activeWorkflow ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        updateActiveWorkflow(prev, recordUndo = false)
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    fun redo() {
        val current = _uiState.value.activeWorkflow ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        updateActiveWorkflow(next, recordUndo = false)
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    fun saveCredential(name: String, secret: String) {
        if (name.isBlank() || secret.isBlank()) return
        vault.set(name, secret)
        _uiState.update { it.copy(credentialsMasked = vault.listMasked(), snackbarMessage = "Saved credential {{ \$cred.${name.trim().lowercase()} }}") }
    }

    fun deleteCredential(name: String) {
        vault.remove(name)
        _uiState.update { it.copy(credentialsMasked = vault.listMasked(), snackbarMessage = "Removed credential $name") }
    }

    fun runSelfTest() {
        if (_uiState.value.isSelfTesting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSelfTesting = true) }
            val checks = SelfTester.runAll(getApplication(), _uiState.value.webhookRunning, _uiState.value.webhookPort)
            val passed = checks.count { it.passed }
            _uiState.update {
                it.copy(
                    isSelfTesting = false,
                    selfTestResults = checks,
                    snackbarMessage = "Self-Test: $passed / ${checks.size} checks passed"
                )
            }
        }
    }

    fun toggleOverlayBubble() {
        val app = getApplication<Application>()
        if (FlowOverlayService.isRunning) {
            FlowOverlayService.stop(app)
            _uiState.update { it.copy(overlayRunning = false, snackbarMessage = "Floating Overlay stopped") }
        } else {
            if (!android.provider.Settings.canDrawOverlays(app)) {
                PermissionManager.openSpecialPermissionSettings(app, "OVERLAY")
                showMessage("Grant 'Display over other apps' then tap again")
                return
            }
            FlowOverlayService.start(app)
            _uiState.update { it.copy(overlayRunning = true, snackbarMessage = "Floating Overlay active") }
        }
    }

    fun pinWorkflowToHome(workflow: Workflow) {
        val ok = ShortcutHelper.pinWorkflowShortcut(getApplication(), workflow)
        showMessage(if (ok) "Pinned \"${workflow.name}\" to Home Screen" else "Launcher doesn't support pinned shortcuts")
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
        _uiState.update {
            it.copy(
                permissions = PermissionManager.getAllStatuses(getApplication()),
                keepAliveRunning = FlowKeepAliveService.isRunning,
                overlayRunning = FlowOverlayService.isRunning,
                lanIp = WebhookServer.localLanIp()
            )
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(currentTab = tab) }
        if (tab == MainTab.EXECUTIONS || tab == MainTab.SETTINGS) {
            refreshExecutionsAndKv()
            refreshPermissions()
        }
    }

    fun openWorkflowInCanvas(workflowId: String) {
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                activeWorkflowId = workflowId,
                currentTab = MainTab.CANVAS,
                nodeStatuses = emptyMap(),
                canUndo = false,
                canRedo = false
            )
        }
    }

    fun createNewWorkflow(name: String, description: String) {
        val id = "wf_${System.currentTimeMillis()}"
        val starter = WorkflowNode("n_${System.currentTimeMillis()}", "trigger_manual", "Manual Trigger", 40f, 220f)
        val wf = Workflow(id, name.ifBlank { "Untitled Workflow" }, description.ifBlank { "Custom non-root mobile automation" }, nodes = listOf(starter))
        persistWorkflows(listOf(wf) + _uiState.value.workflows)
        openWorkflowInCanvas(id)
        showMessage("Created \"${wf.name}\"")
    }

    fun duplicateWorkflow(workflow: Workflow) {
        val copy = workflow.copy(id = "wf_${System.currentTimeMillis()}", name = "${workflow.name} (Copy)", isActive = false, updatedAt = System.currentTimeMillis())
        persistWorkflows(listOf(copy) + _uiState.value.workflows)
        showMessage("Duplicated \"${workflow.name}\"")
    }

    fun deleteWorkflow(workflowId: String) {
        val target = _uiState.value.workflows.firstOrNull { it.id == workflowId }
        if (target != null) ScheduleWorker.syncSchedule(getApplication(), target.copy(isActive = false))
        val remaining = _uiState.value.workflows.filterNot { it.id == workflowId }
        persistWorkflows(remaining)
        if (_uiState.value.activeWorkflowId == workflowId) _uiState.update { it.copy(activeWorkflowId = remaining.firstOrNull()?.id) }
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
        val maxX = wf.nodes.maxOfOrNull { it.x } ?: 40f
        val avgY = if (wf.nodes.isEmpty()) 220f else wf.nodes.map { it.y }.average().toFloat()
        val newNode = WorkflowNode("n_${System.currentTimeMillis()}", spec.id, spec.name, maxX + 210f, avgY, spec.defaultParams)
        val lastNode = wf.nodes.maxByOrNull { it.x }
        val newEdges = if (lastNode != null && spec.category != NodeCategory.TRIGGER && spec.id != "canvas_sticky_note") {
            val isBranching = lastNode.typeId in listOf(
                "logic_if", "logic_switch", "logic_filter", "logic_remove_duplicates",
                "constraint_battery", "constraint_time_window", "constraint_network",
                "constraint_screen_lock", "ai_prompt_guard", "ui_wait_for_text"
            )
            wf.edges + WorkflowEdge("e_${System.currentTimeMillis()}", lastNode.id, newNode.id, if (isBranching) "true" else "main")
        } else wf.edges
        updateActiveWorkflow(wf.copy(nodes = wf.nodes + newNode, edges = newEdges))
    }

    fun duplicateNode(nodeId: String) {
        val wf = _uiState.value.activeWorkflow ?: return
        val orig = wf.nodes.firstOrNull { it.id == nodeId } ?: return
        val copy = orig.copy(id = "n_${System.currentTimeMillis()}", name = "${orig.name} (Copy)", x = orig.x + 40f, y = orig.y + 150f)
        updateActiveWorkflow(wf.copy(nodes = wf.nodes + copy))
        showMessage("Duplicated \"${orig.name}\"")
    }

    fun pinNodeOutput(nodeId: String, jsonOrNull: String?) {
        val wf = _uiState.value.activeWorkflow ?: return
        val updated = wf.nodes.map { if (it.id == nodeId) it.copy(pinnedOutputJson = jsonOrNull) else it }
        updateActiveWorkflow(wf.copy(nodes = updated))
        showMessage(if (jsonOrNull != null) "Pinned output data for offline testing" else "Unpinned node data")
    }

    fun autoArrangeActiveWorkflow() {
        val wf = _uiState.value.activeWorkflow ?: return
        updateActiveWorkflow(WorkflowLayoutEngine.autoArrange(wf))
        showMessage("Workflow arranged cleanly")
    }

    fun moveNode(nodeId: String, dx: Float, dy: Float) {
        val wf = _uiState.value.activeWorkflow ?: return
        val nodes = wf.nodes.map { n -> if (n.id == nodeId) n.copy(x = n.x + dx, y = n.y + dy) else n }
        updateActiveWorkflow(wf.copy(nodes = nodes), saveDisk = false, recordUndo = false)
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
                    snackbarMessage = if (record.success) "Executed in ${record.durationMs}ms (${record.steps.size} steps)" else "Execution finished with errors"
                )
            }
        }
    }

    fun exportWorkflowJson(workflow: Workflow): String = repo.exportWorkflowJson(workflow, redactSecrets = true)
    fun exportAllWorkflowsJson(): String = repo.exportAllJson()
    fun getAiBuilderApiKey(): String = repo.aiBuilderApiKey.ifBlank { vault.get("gemini") }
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
                val arranged = WorkflowLayoutEngine.autoArrange(wf)
                persistWorkflows(listOf(arranged) + _uiState.value.workflows)
                openWorkflowInCanvas(arranged.id)
                showMessage("Imported \"${arranged.name}\"")
            }
            .onFailure { showMessage("Invalid JSON: ${it.message}") }
    }

    fun toggleWebhookServer() {
        if (webhookServer.isRunning) {
            webhookServer.stop()
            _uiState.update { it.copy(webhookRunning = false, snackbarMessage = "LAN Console & Webhook stopped") }
        } else {
            val port = _uiState.value.webhookPort
            webhookServer.start(port)
            _uiState.update { it.copy(webhookRunning = true, lanIp = WebhookServer.localLanIp(), snackbarMessage = "LAN Console live on :$port") }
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

    fun clearSnackbar() { _uiState.update { it.copy(snackbarMessage = null) } }
    private fun showMessage(msg: String) { _uiState.update { it.copy(snackbarMessage = msg) } }
    private fun refreshExecutionsAndKv() { _uiState.update { it.copy(executions = repo.loadExecutions(), kvStore = repo.kvAll()) } }

    private fun updateActiveWorkflow(updatedWf: Workflow, saveDisk: Boolean = true, recordUndo: Boolean = true) {
        val cur = _uiState.value.activeWorkflow
        if (recordUndo && cur != null && cur.id == updatedWf.id) pushUndo(cur)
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
