package com.krishna.flownode.model

import kotlinx.serialization.Serializable

@Serializable
enum class NodeCategory(val label: String) {
    TRIGGER("Triggers"),
    LOGIC("Logic & Constraints"),
    DATA("Data, Files & Crypto"),
    MESSAGING_AI("Messaging & AI"),
    DEVICE("Device & Hardware"),
    UI_ACCESSIBILITY("UI & Accessibility"),
    WEB_INTEGRATIONS("Web & n8n Apps")
}

@Serializable
enum class NodeOrigin(val badge: String) {
    N8N("n8n"),
    TASKER("Tasker"),
    MACRODROID("MacroDroid"),
    UNIFIED("Unified"),
    CUSTOM("Custom")
}

data class NodeSpec(
    val id: String,
    val name: String,
    val category: NodeCategory,
    val origin: NodeOrigin,
    val description: String,
    val requiredPermission: String? = null,
    val defaultParams: Map<String, String> = emptyMap()
)

@Serializable
data class WorkflowNode(
    val id: String,
    val typeId: String,
    val name: String,
    val x: Float = 120f,
    val y: Float = 220f,
    val params: Map<String, String> = emptyMap(),
    val pinnedOutputJson: String? = null
) {
    fun spec(): NodeSpec = NodeCatalog.byId(typeId)
}

@Serializable
data class WorkflowEdge(
    val id: String,
    val fromNodeId: String,
    val toNodeId: String,
    val branch: String = "main"
)

@Serializable
data class Workflow(
    val id: String,
    val name: String,
    val description: String = "",
    val isActive: Boolean = false,
    val nodes: List<WorkflowNode> = emptyList(),
    val edges: List<WorkflowEdge> = emptyList(),
    val cooldownSeconds: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
enum class NodeRunStatus {
    IDLE, RUNNING, SUCCESS, ERROR, SKIPPED
}

@Serializable
data class NodeExecutionStep(
    val nodeId: String,
    val nodeName: String,
    val typeId: String,
    val status: NodeRunStatus,
    val durationMs: Long,
    val outputJson: String,
    val errorMessage: String? = null
)

@Serializable
data class ExecutionRecord(
    val id: String,
    val workflowId: String,
    val workflowName: String,
    val triggerSource: String,
    val startedAt: Long,
    val durationMs: Long,
    val success: Boolean,
    val steps: List<NodeExecutionStep>
)

@Serializable
data class CustomTriggerDef(
    val id: String,
    val name: String,
    val description: String = "User-defined custom JSON trigger",
    val eventSource: String = "manual", // "manual", "notification", "sms", "webhook"
    val matchPackage: String = "",
    val matchContains: String = "",
    val defaultPayload: String = "{}"
) {
    fun toNodeSpec(): NodeSpec = NodeSpec(
        id = id,
        name = name,
        category = NodeCategory.TRIGGER,
        origin = NodeOrigin.CUSTOM,
        description = "$description [$eventSource]",
        requiredPermission = when (eventSource.lowercase()) {
            "notification" -> "NOTIFICATION_LISTENER"
            "sms" -> "SMS"
            else -> null
        },
        defaultParams = mapOf(
            "eventSource" to eventSource,
            "matchPackage" to matchPackage,
            "matchContains" to matchContains,
            "payload" to defaultPayload
        )
    )
}
