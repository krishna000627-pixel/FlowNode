package com.krishna.flownode.data

import com.krishna.flownode.engine.WorkflowLayoutEngine
import com.krishna.flownode.model.Workflow
import com.krishna.flownode.engine.WorkflowLayoutEngine
import com.krishna.flownode.model.WorkflowEdge
import com.krishna.flownode.engine.WorkflowLayoutEngine
import com.krishna.flownode.model.WorkflowNode

object StarterTemplates {

    fun defaultWorkflows(): List<Workflow> = listOf(
        whatsappAiResponder(),
        smsRemoteMobileControl(),
        cryptoPriceAlert(),
        batteryNightGuardian(),
        webhookClipboardRelay(),
        weatherAndHashPipeline()
    ).map { WorkflowLayoutEngine.autoArrange(it) }

    private fun whatsappAiResponder(): Workflow {
        val n1 = WorkflowNode("wa_1", "trigger_whatsapp_msg", "WhatsApp Incoming", 80f, 250f,
            mapOf("packageFilter" to "com.whatsapp", "senderFilter" to "", "containsText" to ""))
        val n2 = WorkflowNode("wa_2", "ai_prompt_guard", "Block OTP / Bank", 380f, 250f,
            mapOf("input" to "{{ \$json.text }}", "blockedWords" to "otp,password,bank,pin"))
        val n3 = WorkflowNode("wa_3", "ai_gemini_chat", "Gemini Smart Reply", 690f, 250f,
            mapOf(
                "apiKey" to "",
                "model" to "gemini-2.0-flash",
                "systemPrompt" to "You are Krishna's mobile AI assistant. Reply concisely in 1-2 friendly sentences.",
                "prompt" to "From {{ \$json.sender }}: {{ \$json.text }}",
                "outputKey" to "aiReply"
            ))
        val n4 = WorkflowNode("wa_4", "msg_direct_reply", "Direct Reply WhatsApp", 1010f, 250f,
            mapOf("replyKey" to "{{ \$json.replyKey }}", "replyText" to "{{ \$json.aiReply }}"))
        return Workflow(
            id = "wf_whatsapp_ai",
            name = "WhatsApp AI Auto-Responder",
            description = "Non-root Notification Listener captures WhatsApp messages, filters OTPs, generates a Gemini reply, and replies directly.",
            nodes = listOf(n1, n2, n3, n4),
            edges = listOf(
                WorkflowEdge("wae1", n1.id, n2.id, "main"),
                WorkflowEdge("wae2", n2.id, n3.id, "true"),
                WorkflowEdge("wae3", n3.id, n4.id, "main")
            )
        )
    }

    private fun smsRemoteMobileControl(): Workflow {
        val n1 = WorkflowNode("sms_1", "trigger_sms_received", "SMS Remote Cmd", 80f, 260f,
            mapOf("senderFilter" to "", "keyword" to "#find"))
        val n2 = WorkflowNode("sms_2", "logic_if", "Contains #find?", 380f, 260f,
            mapOf("left" to "{{ \$json.text }}", "operator" to "contains", "right" to "#find"))
        val n3 = WorkflowNode("sms_3", "dev_ring_finder", "Ring + Flash Torch", 690f, 160f,
            mapOf("durationSeconds" to "5"))
        val n4 = WorkflowNode("sms_4", "dev_device_info", "Read Battery & Net", 690f, 360f,
            mapOf("includeMemory" to "true"))
        val n5 = WorkflowNode("sms_5", "msg_send_sms", "Reply Status SMS", 1010f, 360f,
            mapOf("phone" to "{{ \$json.sender }}", "message" to "Phone found! Battery: {{ \$json.battery }}%, Net: {{ \$json.network }}"))
        return Workflow(
            id = "wf_sms_remote",
            name = "SMS Remote Phone Control",
            description = "Text '#find' to your phone to trigger max-volume alarm, flashlight, and an automatic battery/network SMS reply.",
            nodes = listOf(n1, n2, n3, n4, n5),
            edges = listOf(
                WorkflowEdge("se1", n1.id, n2.id, "main"),
                WorkflowEdge("se2", n2.id, n3.id, "true"),
                WorkflowEdge("se3", n2.id, n4.id, "true"),
                WorkflowEdge("se4", n4.id, n5.id, "main")
            )
        )
    }

    private fun cryptoPriceAlert(): Workflow {
        val n1 = WorkflowNode("c_1", "trigger_manual", "Manual Trigger", 80f, 250f,
            mapOf("payload" to "{\"coin\": \"bitcoin\"}"))
        val n2 = WorkflowNode("c_2", "net_http_request", "Fetch BTC Price", 380f, 250f,
            mapOf("method" to "GET", "url" to "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd", "headers" to "Accept: application/json", "body" to ""))
        val n3 = WorkflowNode("c_3", "data_json_extract", "Extract USD", 680f, 250f,
            mapOf("sourcePath" to "bitcoin.usd", "outputKey" to "price"))
        val n4 = WorkflowNode("c_4", "dev_notification", "Notify BTC Price", 980f, 250f,
            mapOf("title" to "BTC Live Price", "message" to "Bitcoin is \${{ \$json.price }} USD"))
        return Workflow(
            id = "wf_crypto_alert",
            name = "Crypto Price Alert",
            description = "Fetches live Bitcoin price via HTTP Request, extracts JSON path, and posts an Android notification.",
            nodes = listOf(n1, n2, n3, n4),
            edges = listOf(
                WorkflowEdge("ce1", n1.id, n2.id, "main"),
                WorkflowEdge("ce2", n2.id, n3.id, "main"),
                WorkflowEdge("ce3", n3.id, n4.id, "main")
            )
        )
    }

    private fun batteryNightGuardian(): Workflow {
        val n1 = WorkflowNode("bn_1", "dev_device_info", "Read Device Info", 80f, 250f,
            mapOf("includeMemory" to "true"))
        val n2 = WorkflowNode("bn_2", "constraint_battery", "Battery > 15%?", 380f, 250f,
            mapOf("minPercent" to "15", "requireCharging" to "false"))
        val n3 = WorkflowNode("bn_3", "data_kv_storage", "Save Battery KV", 690f, 170f,
            mapOf("operation" to "set", "key" to "last_battery", "value" to "{{ \$json.battery }}%"))
        val n4 = WorkflowNode("bn_4", "dev_notification", "Health Report", 1000f, 170f,
            mapOf("title" to "Device Health", "message" to "Battery {{ \$json.battery }}% · {{ \$json.network }} · {{ \$json.model }}"))
        return Workflow(
            id = "wf_device_health",
            name = "Device Health Monitor",
            description = "Checks battery constraint, saves level to persistent KV store, and notifies device telemetry.",
            nodes = listOf(n1, n2, n3, n4),
            edges = listOf(
                WorkflowEdge("bne1", n1.id, n2.id, "main"),
                WorkflowEdge("bne2", n2.id, n3.id, "true"),
                WorkflowEdge("bne3", n3.id, n4.id, "main")
            )
        )
    }

    private fun webhookClipboardRelay(): Workflow {
        val n1 = WorkflowNode("w_1", "trigger_webhook", "Local Webhook", 80f, 250f,
            mapOf("path" to "clip", "testPayload" to "{\"text\": \"OTP-849201\", \"sender\": \"Termux\"}"))
        val n2 = WorkflowNode("w_2", "data_set_fields", "Format Snippet", 380f, 250f,
            mapOf("key" to "clipText", "value" to "{{ \$json.text }} ({{ \$json.sender }})"))
        val n3 = WorkflowNode("w_3", "dev_clipboard", "Copy Clipboard", 690f, 170f,
            mapOf("operation" to "set", "text" to "{{ \$json.clipText }}"))
        val n4 = WorkflowNode("w_4", "dev_toast", "Show Toast", 690f, 350f,
            mapOf("text" to "Copied: {{ \$json.clipText }}"))
        return Workflow(
            id = "wf_webhook_clip",
            name = "Webhook to Clipboard",
            description = "Receives JSON on local HTTP port 8787, formats it, copies to clipboard, and shows a toast.",
            nodes = listOf(n1, n2, n3, n4),
            edges = listOf(
                WorkflowEdge("we1", n1.id, n2.id, "main"),
                WorkflowEdge("we2", n2.id, n3.id, "main"),
                WorkflowEdge("we3", n2.id, n4.id, "main")
            )
        )
    }

    private fun weatherAndHashPipeline(): Workflow {
        val n1 = WorkflowNode("wh_1", "trigger_manual", "Start", 80f, 250f,
            mapOf("payload" to "{\"city\": \"Bhopal\"}"))
        val n2 = WorkflowNode("wh_2", "net_weather_openmeteo", "Live Weather", 380f, 250f,
            mapOf("lat" to "23.2599", "lon" to "77.4126"))
        val n3 = WorkflowNode("wh_3", "data_crypto", "SHA-256 Digest", 680f, 250f,
            mapOf("algorithm" to "SHA-256", "input" to "{{ \$json.temperature }}C-{{ \$now }}", "outputKey" to "digest"))
        val n4 = WorkflowNode("wh_4", "dev_notification", "Notify Weather", 980f, 250f,
            mapOf("title" to "Weather Snapshot", "message" to "Temp: {{ \$json.temperature }}°C · Wind: {{ \$json.windspeed }} km/h"))
        return Workflow(
            id = "wf_weather_hash",
            name = "Weather + Crypto Pipeline",
            description = "Fetches live weather with zero API key, computes a SHA-256 digest, and posts a notification.",
            nodes = listOf(n1, n2, n3, n4),
            edges = listOf(
                WorkflowEdge("whe1", n1.id, n2.id, "main"),
                WorkflowEdge("whe2", n2.id, n3.id, "main"),
                WorkflowEdge("whe3", n3.id, n4.id, "main")
            )
        )
    }
}
