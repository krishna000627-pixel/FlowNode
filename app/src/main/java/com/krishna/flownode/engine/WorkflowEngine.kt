package com.krishna.flownode.engine

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.WallpaperManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.telephony.SmsManager
import android.util.Base64
import android.view.KeyEvent
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.krishna.flownode.FlowNodeApp
import com.krishna.flownode.R
import com.krishna.flownode.data.CredentialsVault
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.model.ExecutionRecord
import com.krishna.flownode.model.NodeCategory
import com.krishna.flownode.model.NodeExecutionStep
import com.krishna.flownode.model.NodeRunStatus
import com.krishna.flownode.model.Workflow
import com.krishna.flownode.model.WorkflowNode
import com.krishna.flownode.service.FlowAccessibilityService
import com.krishna.flownode.service.FlowNotificationListenerService
import com.krishna.flownode.service.ReplyBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class WorkflowEngine(
    private val context: Context,
    private val repository: WorkflowRepository
) {

    private var torchState = false
    private val vault by lazy { CredentialsVault(context) }

    suspend fun execute(
        workflow: Workflow,
        triggerSource: String = "Manual",
        overrideInputJson: String? = null,
        depth: Int = 0,
        onNodeStatus: (nodeId: String, status: NodeRunStatus) -> Unit = { _, _ -> }
    ): ExecutionRecord = withContext(Dispatchers.IO) {
        val startAll = System.currentTimeMillis()
        if (workflow.cooldownSeconds > 0 && triggerSource != "Manual" && triggerSource != "Home Shortcut") {
            val lastRunKey = "_cooldown_${workflow.id}"
            val lastMs = repository.kvGet(lastRunKey).toLongOrNull() ?: 0L
            if (startAll - lastMs < workflow.cooldownSeconds * 1000L) {
                return@withContext ExecutionRecord(
                    id = "exec_$startAll",
                    workflowId = workflow.id,
                    workflowName = workflow.name,
                    triggerSource = "$triggerSource (Cooldown)",
                    startedAt = startAll,
                    durationMs = 0L,
                    success = true,
                    steps = emptyList()
                )
            }
            repository.kvSet(lastRunKey, startAll.toString())
        }
        val steps = mutableListOf<NodeExecutionStep>()
        val nodeOutputsByName = mutableMapOf<String, JsonElement>()
        val nodeMap = workflow.nodes.associateBy { it.id }

        val incomingTargets = workflow.edges.map { it.toNodeId }.toSet()
        val startNodes = workflow.nodes.filter {
            it.spec().category == NodeCategory.TRIGGER || it.id !in incomingTargets
        }.ifEmpty { workflow.nodes.take(1) }

        var allSuccess = true
        val queue = ArrayDeque<Pair<WorkflowNode, JsonElement>>()
        val initialPayload = overrideInputJson?.let { ExpressionEvaluator.parseJsonSafe(it) }
            ?: JsonObject(emptyMap())

        for (sn in startNodes) {
            queue.add(sn to initialPayload)
        }

        val visitedCount = mutableMapOf<String, Int>()
        val maxSteps = 60

        while (queue.isNotEmpty() && steps.size < maxSteps) {
            val (node, inputData) = queue.removeFirst()
            val count = visitedCount.getOrDefault(node.id, 0)
            if (count >= 1) continue
            visitedCount[node.id] = count + 1

            onNodeStatus(node.id, NodeRunStatus.RUNNING)
            val nodeStart = System.currentTimeMillis()
            val battery = readBatteryPercent()

            try {
                val (output, activeBranch) = if (!node.pinnedOutputJson.isNullOrBlank()) {
                    ExpressionEvaluator.parseJsonSafe(node.pinnedOutputJson) to "main"
                } else {
                    runNode(node, inputData, nodeOutputsByName, battery, overrideInputJson, depth)
                }
                val duration = System.currentTimeMillis() - nodeStart
                nodeOutputsByName[node.name] = output
                onNodeStatus(node.id, NodeRunStatus.SUCCESS)

                steps.add(
                    NodeExecutionStep(
                        nodeId = node.id,
                        nodeName = node.name,
                        typeId = node.typeId,
                        status = NodeRunStatus.SUCCESS,
                        durationMs = duration,
                        outputJson = output.toString()
                    )
                )

                val outgoing = workflow.edges.filter { edge ->
                    edge.fromNodeId == node.id && (
                        activeBranch == null ||
                            edge.branch == activeBranch ||
                            (activeBranch == "main" && edge.branch == "main")
                        )
                }

                for (edge in outgoing) {
                    val nextNode = nodeMap[edge.toNodeId]
                    if (nextNode != null) {
                        queue.add(nextNode to output)
                    }
                }
            } catch (e: Exception) {
                val duration = System.currentTimeMillis() - nodeStart
                allSuccess = false
                onNodeStatus(node.id, NodeRunStatus.ERROR)
                steps.add(
                    NodeExecutionStep(
                        nodeId = node.id,
                        nodeName = node.name,
                        typeId = node.typeId,
                        status = NodeRunStatus.ERROR,
                        durationMs = duration,
                        outputJson = "{}",
                        errorMessage = e.message ?: e.javaClass.simpleName
                    )
                )
            }
        }

        val record = ExecutionRecord(
            id = "exec_${System.currentTimeMillis()}",
            workflowId = workflow.id,
            workflowName = workflow.name,
            triggerSource = triggerSource,
            startedAt = startAll,
            durationMs = System.currentTimeMillis() - startAll,
            success = allSuccess,
            steps = steps
        )
        repository.appendExecution(record)
        FlowEventBus.emitExecution(record)
        if (!allSuccess && depth == 0) {
            val errMsg = steps.firstOrNull { it.errorMessage != null }?.errorMessage ?: "Unknown error"
            val errPayload = JsonObject(
                mapOf(
                    "failedWorkflowId" to JsonPrimitive(workflow.id),
                    "failedWorkflowName" to JsonPrimitive(workflow.name),
                    "errorMessage" to JsonPrimitive(errMsg)
                )
            ).toString()
            repository.loadWorkflows()
                .filter { it.isActive && it.id != workflow.id && it.nodes.any { n -> n.typeId == "trigger_error" } }
                .forEach { errWf ->
                    execute(errWf, triggerSource = "Error Trigger", overrideInputJson = errPayload, depth = 1)
                }
        }
        record
    }

    @SuppressLint("MissingPermission")
    private suspend fun runNode(
        node: WorkflowNode,
        input: JsonElement,
        nodeOutputs: Map<String, JsonElement>,
        battery: Int,
        overrideInputJson: String?,
        depth: Int
    ): Pair<JsonElement, String?> {
        fun eval(key: String, default: String = ""): String {
            val raw = node.params[key] ?: node.spec().defaultParams[key] ?: default
            return ExpressionEvaluator.evaluate(raw, input, nodeOutputs, battery, vault.allRaw())
        }

        return when (node.typeId) {
            // ==================== TRIGGERS ====================
            "trigger_manual" -> {
                val payload = overrideInputJson ?: node.params["payload"] ?: "{}"
                ExpressionEvaluator.parseJsonSafe(payload) to "main"
            }
            "trigger_webhook" -> {
                val payload = overrideInputJson ?: node.params["testPayload"] ?: "{}"
                ExpressionEvaluator.parseJsonSafe(payload) to "main"
            }
            "trigger_whatsapp_msg", "trigger_notification", "trigger_sms_received",
            "trigger_call_state", "trigger_app_launched", "trigger_power_boot" -> {
                if (overrideInputJson != null) {
                    ExpressionEvaluator.parseJsonSafe(overrideInputJson) to "main"
                } else {
                    mergeIntoJson(
                        input,
                        mapOf(
                            "trigger" to node.typeId,
                            "sender" to "Test Contact",
                            "text" to (node.params["keyword"]?.ifBlank { "Hello from FlowNode test!" } ?: "Hello from FlowNode test!"),
                            "packageName" to (node.params["packageFilter"] ?: node.params["packageName"] ?: "com.whatsapp"),
                            "timestamp" to System.currentTimeMillis().toString()
                        )
                    ) to "main"
                }
            }
            "trigger_battery_level" -> readDeviceState() to "main"
            "trigger_rss_feed" -> fetchRss(eval("url")) to "main"
            else -> if (node.typeId.startsWith("trigger_custom_")) {
                val payload = overrideInputJson ?: node.params["payload"] ?: "{}"
                ExpressionEvaluator.parseJsonSafe(payload) to "main"
            } else runActionOrLogic(node, input, { k, d -> eval(k, d) }, battery, depth)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runActionOrLogic(
        node: WorkflowNode,
        input: JsonElement,
        eval: (String, String) -> String,
        battery: Int,
        depth: Int
    ): Pair<JsonElement, String?> {
        return when (node.typeId) {
            // ==================== LOGIC & CONSTRAINTS ====================
            "logic_if" -> {
                val passed = evaluateCondition(eval("left", ""), eval("operator", "equals"), eval("right", ""))
                val br = if (passed) "true" else "false"
                mergeIntoJson(input, mapOf("conditionResult" to passed.toString(), "branch" to br)) to br
            }
            "logic_switch" -> {
                val v = eval("value", "")
                val cases = eval("matchCase", "").split(",").map { it.trim() }
                val matched = cases.any { it.equals(v, ignoreCase = true) }
                val br = if (matched) "true" else "false"
                mergeIntoJson(input, mapOf("switchValue" to v, "matched" to matched.toString())) to br
            }
            "logic_wait" -> {
                val ms = eval("delayMs", "1000").toLongOrNull()?.coerceIn(50L, 60_000L) ?: 1000L
                delay(ms)
                mergeIntoJson(input, mapOf("delayedMs" to ms.toString())) to "main"
            }
            "logic_loop" -> {
                val items = eval("items", "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val max = eval("maxIterations", "10").toIntOrNull() ?: 10
                val batch = items.take(max)
                mergeIntoJson(input, mapOf("batchCount" to batch.size.toString(), "batch" to batch.joinToString(","))) to "main"
            }
            "logic_merge", "logic_noop" -> input to "main"
            "logic_filter" -> {
                val field = eval("field", "")
                val must = eval("mustContain", "")
                val ok = must.isBlank() || field.contains(must, ignoreCase = true)
                val br = if (ok) "true" else "false"
                mergeIntoJson(input, mapOf("filterPassed" to ok.toString())) to br
            }
            "logic_limit" -> {
                val max = eval("maxItems", "5").toIntOrNull() ?: 5
                mergeIntoJson(input, mapOf("limitApplied" to max.toString())) to "main"
            }
            "logic_remove_duplicates" -> {
                val key = eval("dedupeKey", "")
                val prev = repository.kvGet("_dedupe_${node.id}")
                val isNew = key != prev
                if (isNew) repository.kvSet("_dedupe_${node.id}", key)
                val br = if (isNew) "true" else "false"
                mergeIntoJson(input, mapOf("isUnique" to isNew.toString())) to br
            }
            "logic_stop_error" -> throw IllegalStateException(eval("errorMessage", "Stopped by StopAndError node"))
            "constraint_battery" -> {
                val min = eval("minPercent", "20").toIntOrNull() ?: 20
                val reqChg = eval("requireCharging", "false").equals("true", ignoreCase = true)
                val state = readDeviceState()
                val curBat = ExpressionEvaluator.extractPath(state, "battery")?.toIntOrNull() ?: battery
                val isChg = ExpressionEvaluator.extractPath(state, "charging").equals("true", ignoreCase = true)
                val ok = curBat >= min && (!reqChg || isChg)
                mergeIntoJson(input, mapOf("battery" to curBat.toString(), "constraintPassed" to ok.toString())) to (if (ok) "true" else "false")
            }
            "constraint_time_window" -> {
                val startH = eval("startHour", "22").toIntOrNull() ?: 22
                val endH = eval("endHour", "7").toIntOrNull() ?: 7
                val nowH = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val ok = if (startH <= endH) nowH in startH..endH else (nowH >= startH || nowH <= endH)
                mergeIntoJson(input, mapOf("currentHour" to nowH.toString(), "inWindow" to ok.toString())) to (if (ok) "true" else "false")
            }
            "constraint_network" -> {
                val req = eval("requiredNetwork", "Wi-Fi")
                val state = readDeviceState()
                val net = ExpressionEvaluator.extractPath(state, "network") ?: "Offline"
                val ok = req.equals("Any", ignoreCase = true) || net.equals(req, ignoreCase = true)
                mergeIntoJson(input, mapOf("network" to net, "constraintPassed" to ok.toString())) to (if (ok) "true" else "false")
            }
            "constraint_screen_lock" -> {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                val screenOn = pm?.isInteractive == true
                val locked = km?.isKeyguardLocked == true
                val expectOn = eval("expectScreenOn", "true").equals("true", ignoreCase = true)
                val ok = screenOn == expectOn
                mergeIntoJson(input, mapOf("screenOn" to screenOn.toString(), "locked" to locked.toString())) to (if (ok) "true" else "false")
            }

            // ==================== DATA, FILES & CRYPTO ====================
            "data_set_fields" -> mergeIntoJson(input, mapOf(eval("key", "field") to eval("value", ""))) to "main"
            "data_json_extract" -> {
                val extracted = ExpressionEvaluator.extractPath(input, eval("sourcePath", "")) ?: ""
                mergeIntoJson(input, mapOf(eval("outputKey", "extracted") to extracted)) to "main"
            }
            "data_code_transform" -> {
                val op = eval("operation", "uppercase").lowercase()
                val rawIn = eval("input", "")
                val arg = eval("arg", "")
                val res = when (op) {
                    "uppercase" -> rawIn.uppercase()
                    "lowercase" -> rawIn.lowercase()
                    "trim" -> rawIn.trim()
                    "length" -> rawIn.length.toString()
                    "reverse" -> rawIn.reversed()
                    "replace" -> {
                        val parts = arg.split("->", limit = 2)
                        if (parts.size == 2) rawIn.replace(parts[0], parts[1]) else rawIn
                    }
                    "regex" -> runCatching { Regex(arg).find(rawIn)?.value ?: "" }.getOrDefault("")
                    "add" -> ((rawIn.toDoubleOrNull() ?: 0.0) + (arg.toDoubleOrNull() ?: 0.0)).toString()
                    "multiply" -> ((rawIn.toDoubleOrNull() ?: 0.0) * (arg.toDoubleOrNull() ?: 1.0)).toString()
                    else -> rawIn
                }
                mergeIntoJson(input, mapOf(eval("outputKey", "result") to res)) to "main"
            }
            "data_sort" -> {
                val parts = eval("input", "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val sorted = if (eval("order", "asc").equals("desc", true)) parts.sortedDescending() else parts.sorted()
                mergeIntoJson(input, mapOf(eval("outputKey", "sorted") to sorted.joinToString(","))) to "main"
            }
            "data_aggregate" -> {
                val nums = eval("numbers", "").split(",").mapNotNull { it.trim().toDoubleOrNull() }
                val res = when (eval("op", "sum").lowercase()) {
                    "count" -> nums.size.toString()
                    "avg", "average" -> if (nums.isEmpty()) "0" else (nums.sum() / nums.size).toString()
                    "min" -> (nums.minOrNull() ?: 0.0).toString()
                    "max" -> (nums.maxOrNull() ?: 0.0).toString()
                    else -> nums.sum().toString()
                }
                mergeIntoJson(input, mapOf(eval("outputKey", "total") to res)) to "main"
            }
            "data_split_out" -> {
                val parts = eval("input", "").split(eval("delimiter", " "))
                mergeIntoJson(input, mapOf(eval("outputKey", "parts") to parts.joinToString(","), "count" to parts.size.toString(), "first" to (parts.firstOrNull() ?: ""))) to "main"
            }
            "data_rename_keys" -> {
                val oldK = eval("oldKey", "text")
                val newK = eval("newKey", "message")
                val value = ExpressionEvaluator.extractPath(input, oldK) ?: ""
                mergeIntoJson(input, mapOf(newK to value)) to "main"
            }
            "data_compare_datasets" -> {
                val l = eval("left", "")
                val r = eval("right", "")
                mergeIntoJson(input, mapOf("equal" to (l == r).toString(), "left" to l, "right" to r)) to "main"
            }
            "data_date_time" -> {
                val fmt = eval("format", "yyyy-MM-dd HH:mm:ss")
                val offsetMin = eval("offsetMinutes", "0").toLongOrNull() ?: 0L
                val date = Date(System.currentTimeMillis() + offsetMin * 60_000L)
                val formatted = runCatching { SimpleDateFormat(fmt, Locale.US).format(date) }.getOrElse { date.toString() }
                mergeIntoJson(input, mapOf(eval("outputKey", "formattedDate") to formatted)) to "main"
            }
            "data_crypto" -> {
                val algo = eval("algorithm", "SHA-256").uppercase()
                val text = eval("input", "")
                val out = when (algo) {
                    "BASE64_ENCODE" -> Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)
                    "BASE64_DECODE" -> String(Base64.decode(text, Base64.DEFAULT))
                    "MD5", "SHA-1", "SHA-256", "SHA-512" -> {
                        MessageDigest.getInstance(algo).digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
                    }
                    else -> MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
                }
                mergeIntoJson(input, mapOf(eval("outputKey", "digest") to out)) to "main"
            }
            "data_jwt" -> {
                val parts = eval("token", "").split(".")
                val payload = if (parts.size >= 2) {
                    String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP))
                } else "{}"
                mergeIntoJson(input, mapOf(eval("outputKey", "jwtPayload") to payload)) to "main"
            }
            "data_totp" -> {
                val code = generateTotp(eval("secret", ""))
                mergeIntoJson(input, mapOf(eval("outputKey", "otp") to code)) to "main"
            }
            "data_html_extract" -> {
                val raw = eval("input", "")
                val pattern = eval("pattern", "<title>(.*?)</title>")
                val match = runCatching { Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(raw) }.getOrNull()
                val valStr = match?.groupValues?.getOrNull(1) ?: match?.value ?: ""
                mergeIntoJson(input, mapOf(eval("outputKey", "match") to valStr.trim())) to "main"
            }
            "data_xml_json" -> {
                val xml = eval("xml", "")
                val tag = eval("tag", "title")
                val m = Regex("<$tag[^>]*>(.*?)</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(xml)
                mergeIntoJson(input, mapOf(eval("outputKey", "xmlValue") to (m?.groupValues?.getOrNull(1)?.trim() ?: ""))) to "main"
            }
            "data_compression" -> {
                val mode = eval("mode", "compress").lowercase()
                val text = eval("input", "")
                val out = if (mode == "decompress") {
                    val bytes = Base64.decode(text, Base64.DEFAULT)
                    GZIPInputStream(ByteArrayInputStream(bytes)).bufferedReader().use { it.readText() }
                } else {
                    val bos = ByteArrayOutputStream()
                    GZIPOutputStream(bos).use { it.write(text.toByteArray()) }
                    Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                }
                mergeIntoJson(input, mapOf(eval("outputKey", "compressed") to out)) to "main"
            }
            "file_read_write" -> {
                val op = eval("operation", "write").lowercase()
                val path = eval("path", "flownode_log.txt")
                val file = if (path.startsWith("/")) File(path) else File(context.filesDir, path)
                when (op) {
                    "read" -> mergeIntoJson(input, mapOf("fileContent" to if (file.exists()) file.readText() else "")) to "main"
                    "append" -> {
                        file.parentFile?.mkdirs()
                        file.appendText(eval("content", "") + "\n")
                        mergeIntoJson(input, mapOf("savedPath" to file.absolutePath)) to "main"
                    }
                    else -> {
                        file.parentFile?.mkdirs()
                        file.writeText(eval("content", ""))
                        mergeIntoJson(input, mapOf("savedPath" to file.absolutePath)) to "main"
                    }
                }
            }
            "file_manage" -> {
                val op = eval("operation", "list").lowercase()
                val path = eval("path", "")
                val target = if (path.isBlank()) context.filesDir else if (path.startsWith("/")) File(path) else File(context.filesDir, path)
                val result = when (op) {
                    "delete" -> target.delete().toString()
                    "copy" -> {
                        val dest = File(eval("destPath", target.absolutePath + ".bak"))
                        target.copyTo(dest, overwrite = true).absolutePath
                    }
                    else -> (target.listFiles()?.joinToString(",") { it.name } ?: "")
                }
                mergeIntoJson(input, mapOf("fileOpResult" to result)) to "main"
            }
            "data_kv_storage" -> {
                val op = eval("operation", "set").lowercase()
                val key = eval("key", "default_key")
                if (op == "get") {
                    val stored = repository.kvGet(key)
                    mergeIntoJson(input, mapOf(key to stored, "storedValue" to stored)) to "main"
                } else {
                    val v = eval("value", "")
                    repository.kvSet(key, v)
                    mergeIntoJson(input, mapOf("savedKey" to key, "savedValue" to v)) to "main"
                }
            }

            // ==================== MESSAGING & AI AUTO-RESPONDER ====================
            "msg_direct_reply" -> {
                val replyKey = eval("replyKey", "")
                val replyText = eval("replyText", "")
                val (sent, detail) = ReplyBridge.sendDirectReply(context, replyKey, replyText)
                mergeIntoJson(input, mapOf("directReplySent" to sent.toString(), "replyDetail" to detail, "replyText" to replyText)) to "main"
            }
            "msg_send_sms" -> {
                val phone = eval("phone", "")
                val msg = eval("message", "")
                require(phone.isNotBlank()) { "Phone number is empty" }
                val sms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION") SmsManager.getDefault()
                }
                sms?.sendTextMessage(phone, null, msg, null, null)
                mergeIntoJson(input, mapOf("smsSentTo" to phone, "smsBody" to msg)) to "main"
            }
            "ai_gemini_chat" -> {
                val apiKey = eval("apiKey", "")
                val model = eval("model", "gemini-2.5-flash")
                val sys = eval("systemPrompt", "")
                val prompt = eval("prompt", "")
                val outKey = eval("outputKey", "aiReply")
                if (apiKey.isBlank()) {
                    val fallback = "Auto-reply (add Gemini API key in node config): Got your message!"
                    mergeIntoJson(input, mapOf(outKey to fallback, "mode" to "demo_no_key")) to "main"
                } else {
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
                    val fullPrompt = if (sys.isNotBlank()) "$sys\n\n$prompt" else prompt
                    val escaped = jsonEscape(fullPrompt)
                    val body = "{\"contents\":[{\"parts\":[{\"text\":\"$escaped\"}]}]}"
                    val resp = performHttp("POST", url, "Content-Type: application/json", body)
                    val code = ExpressionEvaluator.extractPath(resp, "_statusCode")?.toIntOrNull() ?: 200
                    if (code !in 200..299) {
                        val err = ExpressionEvaluator.extractPath(resp, "error.message") ?: resp.toString()
                        throw IllegalStateException("Gemini HTTP $code: $err")
                    }
                    val reply = ExpressionEvaluator.extractPath(resp, "candidates.0.content.parts.0.text") ?: resp.toString()
                    mergeIntoJson(input, mapOf(outKey to reply.trim())) to "main"
                }
            }
            "ai_openai_chat" -> {
                val endpoint = eval("endpoint", "https://api.openai.com/v1/chat/completions")
                val apiKey = eval("apiKey", "")
                val model = eval("model", "gpt-4o-mini")
                val sys = jsonEscape(eval("systemPrompt", ""))
                val prompt = jsonEscape(eval("prompt", ""))
                val outKey = eval("outputKey", "aiReply")
                require(apiKey.isNotBlank()) { "API key required for OpenAI/OpenRouter node" }
                val body = "{\"model\":\"$model\",\"messages\":[{\"role\":\"system\",\"content\":\"$sys\"},{\"role\":\"user\",\"content\":\"$prompt\"}]}"
                val resp = performHttp("POST", endpoint, "Authorization: Bearer $apiKey\nContent-Type: application/json", body)
                val reply = ExpressionEvaluator.extractPath(resp, "choices.0.message.content") ?: resp.toString()
                mergeIntoJson(input, mapOf(outKey to reply.trim())) to "main"
            }
            "ai_agent_memory" -> {
                val sid = "ai_mem_${eval("sessionId", "default")}"
                val maxTurns = eval("maxTurns", "6").toIntOrNull() ?: 6
                val prev = repository.kvGet(sid).lines().filter { it.isNotBlank() }.toMutableList()
                val append = eval("appendText", "")
                if (append.isNotBlank()) prev.add(append)
                val trimmed = prev.takeLast(maxTurns)
                val joined = trimmed.joinToString("\n")
                repository.kvSet(sid, joined)
                mergeIntoJson(input, mapOf("memoryHistory" to joined)) to "main"
            }
            "ai_prompt_guard" -> {
                val text = eval("input", "").lowercase()
                val blocked = eval("blockedWords", "otp,password,bank").split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                val safe = blocked.none { text.contains(it) }
                mergeIntoJson(input, mapOf("guardSafe" to safe.toString())) to (if (safe) "true" else "false")
            }
            "msg_whatsapp_open" -> {
                val phone = eval("phone", "").filter { it.isDigit() }
                val text = URLEncoder.encode(eval("text", ""), "UTF-8")
                openUri("https://wa.me/$phone?text=$text")
                mergeIntoJson(input, mapOf("openedWhatsApp" to phone)) to "main"
            }
            "msg_telegram_send" -> {
                val token = eval("botToken", "")
                val chatId = eval("chatId", "")
                val text = jsonEscape(eval("text", ""))
                require(token.isNotBlank() && chatId.isNotBlank()) { "Telegram botToken & chatId required" }
                val resp = performHttp("POST", "https://api.telegram.org/bot$token/sendMessage", "Content-Type: application/json", "{\"chat_id\":\"$chatId\",\"text\":\"$text\"}")
                resp to "main"
            }
            "msg_discord_webhook" -> {
                val url = eval("webhookUrl", "")
                val content = jsonEscape(eval("content", ""))
                performHttp("POST", url, "Content-Type: application/json", "{\"content\":\"$content\"}") to "main"
            }
            "msg_slack_webhook" -> {
                val url = eval("webhookUrl", "")
                val text = jsonEscape(eval("text", ""))
                performHttp("POST", url, "Content-Type: application/json", "{\"text\":\"$text\"}") to "main"
            }

            // ==================== DEVICE CONTROL & HARDWARE ====================
            "dev_notification" -> {
                val title = eval("title", "FlowNode")
                val msg = eval("message", "")
                postNotification(title, msg)
                mergeIntoJson(input, mapOf("notified" to "true", "title" to title)) to "main"
            }
            "dev_cancel_notif" -> {
                if (eval("scope", "flownode").equals("all", true)) {
                    FlowNotificationListenerService.instance?.cancelAllNotifications()
                } else {
                    (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancelAll()
                }
                mergeIntoJson(input, mapOf("notificationsCleared" to "true")) to "main"
            }
            "dev_toast" -> {
                val text = eval("text", "FlowNode")
                withContext(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
                mergeIntoJson(input, mapOf("toasted" to text)) to "main"
            }
            "dev_vibrate" -> {
                val ms = eval("durationMs", "350").toLongOrNull()?.coerceIn(30L, 5000L) ?: 350L
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                mergeIntoJson(input, mapOf("vibratedMs" to ms.toString())) to "main"
            }
            "dev_torch" -> {
                val mode = eval("mode", "toggle").lowercase()
                val target = when (mode) {
                    "on" -> true
                    "off" -> false
                    else -> !torchState
                }
                setTorch(target)
                mergeIntoJson(input, mapOf("torchOn" to torchState.toString())) to "main"
            }
            "dev_tts_speak" -> {
                val text = eval("text", "")
                withContext(Dispatchers.Main) {
                    var tts: TextToSpeech? = null
                    tts = TextToSpeech(context) { status ->
                        if (status == TextToSpeech.SUCCESS) {
                            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "flownode_tts")
                        }
                    }
                }
                mergeIntoJson(input, mapOf("spoken" to text)) to "main"
            }
            "dev_volume" -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val stream = when (eval("stream", "media").lowercase()) {
                    "ring" -> AudioManager.STREAM_RING
                    "alarm" -> AudioManager.STREAM_ALARM
                    "notification" -> AudioManager.STREAM_NOTIFICATION
                    else -> AudioManager.STREAM_MUSIC
                }
                val pct = eval("percent", "50").toIntOrNull()?.coerceIn(0, 100) ?: 50
                if (am != null) {
                    val max = am.getStreamMaxVolume(stream)
                    am.setStreamVolume(stream, (max * pct) / 100, 0)
                }
                mergeIntoJson(input, mapOf("volumeSetPercent" to pct.toString())) to "main"
            }
            "dev_dnd_mode" -> {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                val mode = eval("mode", "priority").lowercase()
                if (nm != null && nm.isNotificationPolicyAccessGranted) {
                    val filter = when (mode) {
                        "all", "off" -> NotificationManager.INTERRUPTION_FILTER_ALL
                        "alarms" -> NotificationManager.INTERRUPTION_FILTER_ALARMS
                        "none", "silent" -> NotificationManager.INTERRUPTION_FILTER_NONE
                        else -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    }
                    nm.setInterruptionFilter(filter)
                }
                mergeIntoJson(input, mapOf("dndMode" to mode)) to "main"
            }
            "dev_brightness" -> {
                if (Settings.System.canWrite(context)) {
                    val mode = eval("mode", "manual").lowercase()
                    if (mode == "auto") {
                        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                    } else {
                        val level = eval("level", "120").toIntOrNull()?.coerceIn(10, 255) ?: 120
                        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, level)
                    }
                }
                mergeIntoJson(input, mapOf("brightnessUpdated" to Settings.System.canWrite(context).toString())) to "main"
            }
            "dev_screen_timeout" -> {
                val sec = eval("seconds", "60").toIntOrNull()?.coerceIn(15, 1800) ?: 60
                if (Settings.System.canWrite(context)) {
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, sec * 1000)
                }
                mergeIntoJson(input, mapOf("timeoutSeconds" to sec.toString())) to "main"
            }
            "dev_rotation" -> {
                val enabled = eval("enabled", "true").equals("true", true)
                if (Settings.System.canWrite(context)) {
                    Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (enabled) 1 else 0)
                }
                mergeIntoJson(input, mapOf("autoRotate" to enabled.toString())) to "main"
            }
            "dev_media_control" -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val keyCode = when (eval("command", "play_pause").lowercase()) {
                    "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                    "previous", "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                }
                am?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                am?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
                mergeIntoJson(input, mapOf("mediaCommand" to eval("command", "play_pause"))) to "main"
            }
            "dev_clipboard" -> {
                val op = eval("operation", "set").lowercase()
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (op == "get") {
                    val clip = withContext(Dispatchers.Main) { cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty() }
                    mergeIntoJson(input, mapOf("clipboard" to clip)) to "main"
                } else {
                    val text = eval("text", "")
                    withContext(Dispatchers.Main) { cm?.setPrimaryClip(ClipData.newPlainText("FlowNode", text)) }
                    mergeIntoJson(input, mapOf("copied" to text)) to "main"
                }
            }
            "dev_device_info" -> readDeviceState() to "main"
            "dev_location_get" -> {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                val loc = runCatching {
                    lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                        ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                }.getOrNull()
                val lat = loc?.latitude?.toString() ?: "unavailable"
                val lon = loc?.longitude?.toString() ?: "unavailable"
                val mapsUrl = if (loc != null) "https://maps.google.com/?q=$lat,$lon" else ""
                mergeIntoJson(input, mapOf("lat" to lat, "lon" to lon, "mapsUrl" to mapsUrl)) to "main"
            }
            "dev_set_alarm" -> {
                val hour = eval("hour", "7").toIntOrNull() ?: 7
                val min = eval("minute", "0").toIntOrNull() ?: 0
                val label = eval("label", "FlowNode")
                withContext(Dispatchers.Main) {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, min)
                        putExtra(AlarmClock.EXTRA_MESSAGE, label)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                }
                mergeIntoJson(input, mapOf("alarmSet" to "$hour:$min")) to "main"
            }
            "dev_ring_finder" -> {
                val sec = eval("durationSeconds", "5").toLongOrNull()?.coerceIn(1L, 15L) ?: 5L
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val ringtone = RingtoneManager.getRingtone(context, uri)
                setTorch(true)
                ringtone?.play()
                delay(sec * 1000L)
                ringtone?.stop()
                setTorch(false)
                mergeIntoJson(input, mapOf("finderAlertPlayed" to "true")) to "main"
            }
            "dev_wallpaper" -> {
                val path = eval("filePath", "")
                val f = File(path)
                val ok = if (f.exists()) {
                    val bmp = BitmapFactory.decodeFile(f.absolutePath)
                    if (bmp != null) {
                        WallpaperManager.getInstance(context).setBitmap(bmp)
                        true
                    } else false
                } else false
                mergeIntoJson(input, mapOf("wallpaperUpdated" to ok.toString())) to "main"
            }

            // ==================== UI & ACCESSIBILITY AUTOMATION ====================
            "ui_launch_app" -> {
                val pkg = eval("packageName", "")
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                val ok = if (launch != null) { context.startActivity(launch); true } else false
                mergeIntoJson(input, mapOf("launched" to pkg, "ok" to ok.toString())) to "main"
            }
            "ui_global_home" -> mergeIntoJson(input, mapOf("ok" to (FlowAccessibilityService.instance?.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME) == true).toString())) to "main"
            "ui_global_back" -> mergeIntoJson(input, mapOf("ok" to (FlowAccessibilityService.instance?.performGlobal(AccessibilityService.GLOBAL_ACTION_BACK) == true).toString())) to "main"
            "ui_global_recents" -> mergeIntoJson(input, mapOf("ok" to (FlowAccessibilityService.instance?.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS) == true).toString())) to "main"
            "ui_lock_screen" -> mergeIntoJson(input, mapOf("ok" to (FlowAccessibilityService.instance?.lockDevice() == true).toString())) to "main"
            "ui_notifications_shade" -> {
                val action = if (eval("panel", "notifications").equals("quick_settings", true)) {
                    AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
                } else AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
                mergeIntoJson(input, mapOf("ok" to (FlowAccessibilityService.instance?.performGlobal(action) == true).toString())) to "main"
            }
            "ui_take_screenshot" -> mergeIntoJson(input, mapOf("ok" to (FlowAccessibilityService.instance?.takeScreenshotAction() == true).toString())) to "main"
            "ui_click_text" -> {
                val ok = FlowAccessibilityService.instance?.clickByText(eval("targetText", "")) == true
                mergeIntoJson(input, mapOf("clicked" to ok.toString())) to "main"
            }
            "ui_share_intent" -> {
                val text = eval("text", "")
                val subject = eval("subject", "FlowNode")
                withContext(Dispatchers.Main) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, text)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share via FlowNode").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                }
                mergeIntoJson(input, mapOf("shared" to text)) to "main"
            }
            "ui_open_url" -> {
                val url = eval("url", "https://n8n.io")
                openUri(url)
                mergeIntoJson(input, mapOf("openedUrl" to url)) to "main"
            }

            // ==================== WEB, NETWORK & n8n INTEGRATIONS ====================
            "net_http_request" -> performHttp(eval("method", "GET").uppercase(), eval("url", ""), eval("headers", ""), eval("body", "")) to "main"
            "net_graphql" -> {
                val q = jsonEscape(eval("query", "{ __typename }"))
                performHttp("POST", eval("url", ""), eval("headers", "Content-Type: application/json"), "{\"query\":\"$q\"}") to "main"
            }
            "net_rss_read" -> fetchRss(eval("url", "https://hnrss.org/frontpage")) to "main"
            "net_webhook_respond" -> ExpressionEvaluator.parseJsonSafe(eval("body", "{\"ok\":true}")) to "main"
            "net_github_api" -> {
                val repo = eval("repo", "krishna000627-pixel/FlowNode")
                val token = eval("token", "")
                val headers = buildString {
                    append("Accept: application/vnd.github+json\nUser-Agent: FlowNode-Android")
                    if (token.isNotBlank()) append("\nAuthorization: Bearer $token")
                }
                val action = eval("action", "repo_info").lowercase()
                val resp = when (action) {
                    "create_issue" -> {
                        val t = jsonEscape(eval("title", "FlowNode Issue"))
                        val b = jsonEscape(eval("body", ""))
                        performHttp("POST", "https://api.github.com/repos/$repo/issues", headers, "{\"title\":\"$t\",\"body\":\"$b\"}")
                    }
                    "latest_release" -> performHttp("GET", "https://api.github.com/repos/$repo/releases/latest", headers, "")
                    else -> performHttp("GET", "https://api.github.com/repos/$repo", headers, "")
                }
                resp to "main"
            }
            "net_notion_api" -> {
                val token = eval("token", "")
                val dbId = eval("databaseId", "")
                val title = jsonEscape(eval("title", "FlowNode Entry"))
                val body = "{\"parent\":{\"database_id\":\"$dbId\"},\"properties\":{\"Name\":{\"title\":[{\"text\":{\"content\":\"$title\"}}]}}}"
                performHttp("POST", "https://api.notion.com/v1/pages", "Authorization: Bearer $token\nNotion-Version: 2022-06-28\nContent-Type: application/json", body) to "main"
            }
            "net_google_sheets" -> performHttp("POST", eval("webhookUrl", ""), "Content-Type: application/json", eval("rowJson", "{}")) to "main"
            "net_airtable_api" -> {
                val token = eval("token", "")
                val base = eval("baseId", "")
                val table = URLEncoder.encode(eval("tableName", "Tasks"), "UTF-8")
                performHttp("POST", "https://api.airtable.com/v0/$base/$table", "Authorization: Bearer $token\nContent-Type: application/json", "{\"fields\":${eval("fieldsJson", "{}")}}") to "main"
            }
            "net_supabase_api" -> {
                val base = eval("projectUrl", "").trimEnd('/')
                val key = eval("apiKey", "")
                val table = eval("table", "logs")
                performHttp(eval("method", "POST").uppercase(), "$base/rest/v1/$table", "apikey: $key\nAuthorization: Bearer $key\nContent-Type: application/json", eval("body", "{}")) to "main"
            }
            "net_firebase_rtdb" -> {
                val base = eval("dbUrl", "").trimEnd('/')
                val path = eval("path", "events.json").trimStart('/')
                performHttp(eval("method", "POST").uppercase(), "$base/$path", "Content-Type: application/json", eval("body", "{}")) to "main"
            }
            "net_trello_api" -> {
                val k = eval("apiKey", "")
                val t = eval("token", "")
                val listId = eval("listId", "")
                val name = URLEncoder.encode(eval("name", "FlowNode Card"), "UTF-8")
                performHttp("POST", "https://api.trello.com/1/cards?idList=$listId&name=$name&key=$k&token=$t", "", "") to "main"
            }
            "net_pushbullet_ntfy" -> {
                val topic = eval("topic", "flownode-alerts")
                performHttp("POST", "https://ntfy.sh/$topic", "Title: ${eval("title", "FlowNode")}", eval("message", "")) to "main"
            }
            "net_weather_openmeteo" -> {
                val lat = eval("lat", "23.2599")
                val lon = eval("lon", "77.4126")
                val resp = performHttp("GET", "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true", "Accept: application/json", "")
                val temp = ExpressionEvaluator.extractPath(resp, "current_weather.temperature") ?: ""
                val wind = ExpressionEvaluator.extractPath(resp, "current_weather.windspeed") ?: ""
                mergeIntoJson(resp, mapOf("temperature" to temp, "windspeed" to wind)) to "main"
            }
            "net_email_webhook" -> {
                val key = eval("apiKey", "")
                val body = "{\"from\":\"${jsonEscape(eval("from", ""))}\",\"to\":[\"${jsonEscape(eval("to", ""))}\"],\"subject\":\"${jsonEscape(eval("subject", ""))}\",\"text\":\"${jsonEscape(eval("text", ""))}\"}"
                performHttp("POST", "https://api.resend.com/emails", "Authorization: Bearer $key\nContent-Type: application/json", body) to "main"
            }
            "net_ping_check" -> {
                val t0 = System.currentTimeMillis()
                val resp = performHttp("GET", eval("url", "https://api.github.com"), "", "")
                val latency = System.currentTimeMillis() - t0
                mergeIntoJson(resp, mapOf("latencyMs" to latency.toString())) to "main"
            }
            "net_execute_subworkflow" -> {
                if (depth >= 3) throw IllegalStateException("Max sub-workflow depth (3) reached")
                val targetName = eval("workflowName", "")
                val sub = repository.loadWorkflows().firstOrNull { it.name.equals(targetName, true) || it.id == targetName }
                    ?: throw IllegalStateException("Sub-workflow not found: $targetName")
                val rec = execute(sub, triggerSource = "Sub-Workflow", overrideInputJson = input.toString(), depth = depth + 1)
                mergeIntoJson(input, mapOf("subWorkflowSuccess" to rec.success.toString(), "subWorkflowSteps" to rec.steps.size.toString())) to "main"
            }

                        // ==================== v3.0.0 POWERHOUSE NODES ====================
            "canvas_sticky_note" -> input to "main"

            "ui_tap_xy" -> {
                val x = eval("x", "540").toFloatOrNull() ?: 540f
                val y = eval("y", "1200").toFloatOrNull() ?: 1200f
                val ok = FlowAccessibilityService.instance?.tapXY(x, y) == true
                mergeIntoJson(input, mapOf("tapped" to "$x,$y", "ok" to ok.toString())) to "main"
            }
            "ui_swipe_gesture" -> {
                val x1 = eval("x1", "540").toFloatOrNull() ?: 540f
                val y1 = eval("y1", "1600").toFloatOrNull() ?: 1600f
                val x2 = eval("x2", "540").toFloatOrNull() ?: 540f
                val y2 = eval("y2", "600").toFloatOrNull() ?: 600f
                val dur = eval("durationMs", "320").toLongOrNull() ?: 320L
                val ok = FlowAccessibilityService.instance?.swipeGesture(x1, y1, x2, y2, dur) == true
                mergeIntoJson(input, mapOf("swiped" to ok.toString())) to "main"
            }
            "ui_type_text" -> {
                val text = eval("text", "")
                val ok = FlowAccessibilityService.instance?.typeTextIntoFocused(text) == true
                mergeIntoJson(input, mapOf("typed" to text, "ok" to ok.toString())) to "main"
            }
            "ui_read_screen" -> {
                val dump = FlowAccessibilityService.instance?.dumpScreenText() ?: ""
                mergeIntoJson(input, mapOf(eval("outputKey", "screenText") to dump)) to "main"
            }
            "ui_wait_for_text" -> {
                val target = eval("targetText", "")
                val timeout = eval("timeoutMs", "5000").toLongOrNull()?.coerceIn(500L, 30_000L) ?: 5000L
                val deadline = System.currentTimeMillis() + timeout
                var found = false
                while (System.currentTimeMillis() < deadline) {
                    if (FlowAccessibilityService.instance?.hasTextOnScreen(target) == true) {
                        found = true
                        break
                    }
                    delay(350L)
                }
                mergeIntoJson(input, mapOf("foundText" to found.toString(), "targetText" to target)) to (if (found) "true" else "false")
            }

            "data_script_engine" -> {
                val script = eval("script", "")
                val outKey = eval("outputKey", "scriptOut")
                val vars = mutableMapOf<String, String>()
                var lastVal = ""
                script.lines().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("//") }.forEach { line ->
                    val body = if (line.startsWith("set ")) line.removePrefix("set ").trim() else line
                    val eqIdx = body.indexOf('=')
                    if (eqIdx > 0) {
                        val varName = body.substring(0, eqIdx).trim()
                        val rhs = body.substring(eqIdx + 1).trim()
                        val evaluated = evalScriptExpr(rhs, vars)
                        vars[varName] = evaluated
                        lastVal = evaluated
                    }
                }
                val extras = vars + (outKey to lastVal)
                mergeIntoJson(input, extras) to "main"
            }

            "ai_agent_autonomous" -> {
                val apiKey = eval("apiKey", "").ifBlank { vault.get("gemini") }
                val model = eval("model", "gemini-2.5-flash")
                val goal = eval("goal", "")
                val allowed = eval("allowedTools", "device_info,weather,notify,clipboard,kv_set")
                val outKey = eval("outputKey", "agentResult")

                // Gather live tool context based on allowedTools so agent works reliably in 1-2 hops
                val toolData = mutableMapOf<String, String>()
                if (allowed.contains("device_info", true)) {
                    toolData["device_info"] = readDeviceState().toString()
                }
                if (allowed.contains("weather", true)) {
                    val w = runCatching { performHttp("GET", "https://api.open-meteo.com/v1/forecast?latitude=23.2599&longitude=77.4126&current_weather=true", "", "") }.getOrNull()
                    if (w != null) toolData["weather"] = w.toString()
                }

                val summary = if (apiKey.isBlank()) {
                    "Agent Tool Snapshot (add Gemini key in Credentials Vault for LLM reasoning): " + toolData.entries.joinToString(" | ") { "${it.key}=${it.value.take(90)}" }
                } else {
                    val prompt = "You are FlowNode Autonomous Mobile Agent. Goal: $goal\nLive Tool Outputs: $toolData\nRespond concisely in 1-2 clear sentences."
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
                    val body = "{\"contents\":[{\"parts\":[{\"text\":\"${jsonEscape(prompt)}\"}]}]}"
                    val resp = performHttp("POST", url, "Content-Type: application/json", body)
                    ExpressionEvaluator.extractPath(resp, "candidates.0.content.parts.0.text")?.trim() ?: resp.toString()
                }
                if (allowed.contains("notify", true)) {
                    postNotification("FlowNode AI Agent", summary)
                }
                mergeIntoJson(input, mapOf(outKey to summary, "toolsUsed" to toolData.keys.joinToString(","))) to "main"
            }

            else -> mergeIntoJson(input, mapOf("executedNode" to node.typeId)) to "main"
        }
    }

    private fun evaluateCondition(left: String, op: String, right: String): Boolean {
        val lNum = left.toDoubleOrNull()
        val rNum = right.toDoubleOrNull()
        return when (op.lowercase()) {
            "equals", "==" -> left.equals(right, ignoreCase = true)
            "not_equals", "!=" -> !left.equals(right, ignoreCase = true)
            "contains" -> left.contains(right, ignoreCase = true)
            "greater_than", ">" -> if (lNum != null && rNum != null) lNum > rNum else left > right
            "less_than", "<" -> if (lNum != null && rNum != null) lNum < rNum else left < right
            "is_empty" -> left.isBlank()
            "not_empty" -> left.isNotBlank()
            else -> left == right
        }
    }

    private fun performHttp(method: String, urlStr: String, headersRaw: String, body: String): JsonElement {
        require(urlStr.startsWith("http://") || urlStr.startsWith("https://")) { "Invalid URL: $urlStr" }
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 45_000
            headersRaw.lines().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val k = line.substring(0, idx).trim()
                    val v = line.substring(idx + 1).trim()
                    if (k.isNotEmpty()) setRequestProperty(k, v)
                }
            }
            if (method in listOf("POST", "PUT", "PATCH") && body.isNotBlank()) {
                doOutput = true
                if (getRequestProperty("Content-Type") == null) {
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(body) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        conn.disconnect()
        val parsed = ExpressionEvaluator.parseJsonSafe(text)
        return if (parsed is JsonObject) {
            JsonObject(parsed + ("_statusCode" to JsonPrimitive(code)))
        } else {
            JsonObject(mapOf("_statusCode" to JsonPrimitive(code), "data" to parsed))
        }
    }

    private fun fetchRss(urlStr: String): JsonObject {
        val resp = performHttp("GET", urlStr, "Accept: application/rss+xml, application/xml, text/xml", "")
        val raw = ExpressionEvaluator.extractPath(resp, "raw") ?: resp.toString()
        val itemBlock = Regex("<item>(.*?)</item>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(raw)?.groupValues?.getOrNull(1) ?: raw
        val title = Regex("<title>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(itemBlock)?.groupValues?.getOrNull(1).orEmpty()
        val link = Regex("<link>(.*?)</link>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(itemBlock)?.groupValues?.getOrNull(1).orEmpty()
        return JsonObject(mapOf("title" to JsonPrimitive(title.trim()), "link" to JsonPrimitive(link.trim())))
    }

    private fun setTorch(on: Boolean) {
        runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val camId = cm.cameraIdList.firstOrNull() ?: return
            cm.setTorchMode(camId, on)
            torchState = on
        }
    }

    private fun openUri(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
    }

    private fun postNotification(title: String, message: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notif = NotificationCompat.Builder(context, FlowNodeApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify((title + ":" + message.take(24)).hashCode(), notif)
    }

    private fun readBatteryPercent(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0 && scale > 0) (level * 100) / scale else -1
    }

    private fun readDeviceState(): JsonObject {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val battery = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val network = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            else -> "Connected"
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val availMb = memInfo.availMem / (1024 * 1024)

        return JsonObject(
            mapOf(
                "battery" to JsonPrimitive(battery),
                "charging" to JsonPrimitive(charging),
                "network" to JsonPrimitive(network),
                "availRamMb" to JsonPrimitive(availMb),
                "model" to JsonPrimitive("${Build.MANUFACTURER} ${Build.MODEL}"),
                "androidVersion" to JsonPrimitive(Build.VERSION.RELEASE ?: ""),
                "timestamp" to JsonPrimitive(System.currentTimeMillis())
            )
        )
    }

    private fun generateTotp(secretBase32: String): String {
        val clean = secretBase32.uppercase().replace("=", "").replace(" ", "")
        if (clean.isBlank()) return "000000"
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bitsLeft = 0
        for (c in clean) {
            val v = alphabet.indexOf(c)
            if (v < 0) continue
            buffer = (buffer shl 5) or v
            bitsLeft += 5
            if (bitsLeft >= 8) {
                out.write((buffer shr (bitsLeft - 8)) and 0xFF)
                bitsLeft -= 8
            }
        }
        val key = out.toByteArray()
        if (key.isEmpty()) return "000000"
        val step = System.currentTimeMillis() / 1000L / 30L
        val msg = ByteArray(8) { i -> ((step ushr ((7 - i) * 8)) and 0xFF).toByte() }
        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(key, "HmacSHA1")) }
        val hash = mac.doFinal(msg)
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val bin = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)
        return "%06d".format(bin % 1_000_000)
    }

    private fun jsonEscape(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\n", "")

    private fun evalScriptExpr(expr: String, vars: Map<String, String>): String {
        fun resolveArg(raw: String): String {
            val t = raw.trim().removeSurrounding("\"").removeSurrounding("'")
            return vars[t] ?: t
        }
        return when {
            expr.startsWith("upper(") && expr.endsWith(")") -> resolveArg(expr.substring(6, expr.length - 1)).uppercase()
            expr.startsWith("lower(") && expr.endsWith(")") -> resolveArg(expr.substring(6, expr.length - 1)).lowercase()
            expr.startsWith("trim(") && expr.endsWith(")") -> resolveArg(expr.substring(5, expr.length - 1)).trim()
            expr.startsWith("len(") && expr.endsWith(")") -> resolveArg(expr.substring(4, expr.length - 1)).length.toString()
            expr.startsWith("add(") && expr.endsWith(")") -> {
                val p = expr.substring(4, expr.length - 1).split(",")
                val sum = p.sumOf { resolveArg(it).toDoubleOrNull() ?: 0.0 }
                sum.toString()
            }
            expr.startsWith("mul(") && expr.endsWith(")") -> {
                val p = expr.substring(4, expr.length - 1).split(",")
                val prod = p.fold(1.0) { acc, s -> acc * (resolveArg(s).toDoubleOrNull() ?: 1.0) }
                prod.toString()
            }
            else -> resolveArg(expr)
        }
    }

    private fun mergeIntoJson(base: JsonElement, extras: Map<String, String>): JsonObject {
        val map = mutableMapOf<String, JsonElement>()
        if (base is JsonObject) map.putAll(base) else map["input"] = base
        extras.forEach { (k, v) -> map[k] = JsonPrimitive(v) }
        return JsonObject(map)
    }
}
