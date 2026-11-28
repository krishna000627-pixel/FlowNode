package com.krishna.flownode.data

import android.content.Context
import com.krishna.flownode.model.ExecutionRecord
import com.krishna.flownode.engine.WorkflowLayoutEngine
import com.krishna.flownode.model.CustomTriggerDef
import com.krishna.flownode.model.NodeCatalog
import com.krishna.flownode.model.Workflow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class WorkflowRepository(private val context: Context) {

    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val workflowsFile: File
        get() = File(context.filesDir, "flownode_workflows_v1.json")

    private val executionsFile: File
        get() = File(context.filesDir, "flownode_executions_v1.json")

    private val customTriggersFile: File
        get() = File(context.filesDir, "flownode_custom_triggers_v1.json")

    private val kvPrefs by lazy {
        context.getSharedPreferences("flownode_kv_store", Context.MODE_PRIVATE)
    }

    private val settingsPrefs by lazy {
        context.getSharedPreferences("flownode_settings", Context.MODE_PRIVATE)
    }

    fun loadWorkflows(): List<Workflow> {
        val loaded = if (!workflowsFile.exists()) {
            StarterTemplates.defaultWorkflows()
        } else {
            runCatching {
                json.decodeFromString<List<Workflow>>(workflowsFile.readText())
            }.getOrElse {
                StarterTemplates.defaultWorkflows()
            }
        }

        val layoutVer = settingsPrefs.getInt("layout_version", 1)
        return if (layoutVer < 2) {
            val arranged = loaded.map { WorkflowLayoutEngine.autoArrange(it) }
            saveWorkflows(arranged)
            settingsPrefs.edit().putInt("layout_version", 2).apply()
            arranged
        } else {
            loaded
        }
    }

    fun saveWorkflows(workflows: List<Workflow>) {
        workflowsFile.writeText(json.encodeToString(workflows))
    }

    fun loadExecutions(): List<ExecutionRecord> {
        if (!executionsFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ExecutionRecord>>(executionsFile.readText())
        }.getOrDefault(emptyList())
    }

    fun appendExecution(record: ExecutionRecord) {
        val current = loadExecutions().toMutableList()
        current.add(0, record)
        executionsFile.writeText(json.encodeToString(current.take(60)))
    }

    fun clearExecutions() {
        if (executionsFile.exists()) executionsFile.delete()
    }

    fun exportWorkflowJson(workflow: Workflow, redactSecrets: Boolean = true): String {
        val safe = if (!redactSecrets) workflow else workflow.copy(
            nodes = workflow.nodes.map { n ->
                n.copy(
                    params = n.params.mapValues { (k, v) ->
                        val isSecretKey = k.contains("key", true) || k.contains("token", true) || k.contains("secret", true)
                        if (isSecretKey && v.isNotBlank() && !v.contains("\$cred.")) "{{ \$cred.${k.lowercase()} }}" else v
                    }
                )
            }
        )
        return json.encodeToString(safe)
    }

    fun importWorkflowJson(raw: String): Result<Workflow> = runCatching {
        val parsed = json.decodeFromString<Workflow>(raw.trim())
        parsed.copy(
            id = "wf_${System.currentTimeMillis()}",
            updatedAt = System.currentTimeMillis()
        )
    }

    fun exportAllJson(): String = json.encodeToString(loadWorkflows())

    fun kvSet(key: String, value: String) {
        kvPrefs.edit().putString(key, value).apply()
    }

    fun kvGet(key: String): String = kvPrefs.getString(key, "") ?: ""

    fun kvAll(): Map<String, String> = kvPrefs.all.mapValues { it.value?.toString() ?: "" }

    var webhookPort: Int
        get() = settingsPrefs.getInt("webhook_port", 8787)
        set(value) = settingsPrefs.edit().putInt("webhook_port", value).apply()

    fun loadCustomTriggers(): List<CustomTriggerDef> {
        if (!customTriggersFile.exists()) return emptyList()
        val list = runCatching {
            json.decodeFromString<List<CustomTriggerDef>>(customTriggersFile.readText())
        }.getOrDefault(emptyList())
        NodeCatalog.registerCustomTriggers(list)
        return list
    }

    fun addCustomTriggerJson(raw: String): Result<CustomTriggerDef> = runCatching {
        val parsed = json.decodeFromString<CustomTriggerDef>(raw.trim())
        val safeId = if (parsed.id.startsWith("trigger_custom_")) parsed.id else "trigger_custom_${System.currentTimeMillis()}"
        val clean = parsed.copy(id = safeId)
        val updated = listOf(clean) + loadCustomTriggers().filterNot { it.id == clean.id }
        customTriggersFile.writeText(json.encodeToString(updated))
        NodeCatalog.registerCustomTriggers(updated)
        clean
    }

    var aiBuilderApiKey: String
        get() = settingsPrefs.getString("ai_builder_api_key", "") ?: ""
        set(value) = settingsPrefs.edit().putString("ai_builder_api_key", value).apply()

    var keepAliveEnabled: Boolean
        get() = settingsPrefs.getBoolean("keep_alive_enabled", false)
        set(value) = settingsPrefs.edit().putBoolean("keep_alive_enabled", value).apply()
}
