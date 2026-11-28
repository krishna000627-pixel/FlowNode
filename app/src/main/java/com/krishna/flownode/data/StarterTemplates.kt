package com.krishna.flownode.data

import com.krishna.flownode.engine.WorkflowLayoutEngine
import com.krishna.flownode.model.Workflow
import com.krishna.flownode.model.WorkflowEdge
import com.krishna.flownode.model.WorkflowNode

object StarterTemplates {

    fun defaultWorkflows(): List<Workflow> = listOf(
        whatsappAiResponder(),
        smsRemoteMobileControl(),
        cryptoPriceAlert(),
        batteryNightGuardian(),
        webhookClipboardRelay(),
        weatherAndHashPipeline(),
        upiPaymentSoundbox(),
        autonomousAiAgentDemo(),
        btcDrawerQuickLaunch(),
        nightRoutineDnd()
    ).map { WorkflowLayoutEngine.autoArrange(it) }

    private fun whatsappAiResponder(): Workflow {
        val n1 = WorkflowNode("wa_1", "trigger_whatsapp_msg", "WhatsApp Incoming", 80f, 250f,
            mapOf("packageFilter" to "com.whatsapp", "senderFilter" to "", "containsText" to ""))
        val n2 = WorkflowNode("wa_2", "ai_prompt_guard", "Block OTP / Bank", 380f, 250f,
            mapOf("input" to "{{ \$json.text }}", "blockedWords" to "otp,password,bank,pin"))
        val n3 = WorkflowNode("wa_3", "ai_gemini_chat", "Gemini Smart Reply", 690f, 250f,
            mapOf(
                "apiKey" to "",
                "model" to "gemini-2.5-flash",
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
            mapOf("method" to "GET", "url" to "https://api.coinbase.com/v2/prices/BTC-USD/spot", "headers" to "Accept: application/json", "body" to ""))
        val n3 = WorkflowNode("c_3", "data_json_extract", "Extract USD", 680f, 250f,
            mapOf("sourcePath" to "data.amount", "outputKey" to "price"))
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

    private fun upiPaymentSoundbox(): Workflow {
        val n1 = WorkflowNode("upi_1", "trigger_notification", "UPI Payment Alert", 40f, 220f,
            mapOf("packageFilter" to "", "titleContains" to "", "textContains" to "received"))
        val n2 = WorkflowNode("upi_2", "dev_tts_speak", "Announce Payment", 250f, 150f,
            mapOf("text" to "Payment received! {{ \$json.text }}"))
        val n3 = WorkflowNode("upi_3", "file_read_write", "Log to Ledger", 250f, 300f,
            mapOf("operation" to "append", "path" to "upi_ledger.txt", "content" to "{{ \$now }} | {{ \$json.sender }} | {{ \$json.text }}"))
        return Workflow(
            id = "wf_upi_soundbox",
            name = "UPI Payment Soundbox",
            description = "Speaks incoming GPay/PhonePe/Paytm payment alerts aloud and appends every receipt to a local ledger file.",
            nodes = listOf(n1, n2, n3),
            edges = listOf(
                WorkflowEdge("upie1", n1.id, n2.id, "main"),
                WorkflowEdge("upie2", n1.id, n3.id, "main")
            )
        )
    }

    private fun autonomousAiAgentDemo(): Workflow {
        val n1 = WorkflowNode("ag_1", "trigger_manual", "Start Agent", 40f, 220f,
            mapOf("payload" to "{\"goal\": \"Check battery and Bhopal weather, then notify me\"}"))
        val n2 = WorkflowNode("ag_2", "ai_agent_autonomous", "Autonomous AI Agent", 250f, 220f,
            mapOf(
                "apiKey" to "{{ \$cred.gemini }}",
                "model" to "gemini-2.5-flash",
                "goal" to "{{ \$json.goal }}",
                "allowedTools" to "device_info,weather,notify,clipboard,kv_set",
                "outputKey" to "agentResult"
            ))
        val n3 = WorkflowNode("ag_3", "dev_notification", "Agent Summary", 460f, 220f,
            mapOf("title" to "AI Agent Finished", "message" to "{{ \$json.agentResult }}"))
        return Workflow(
            id = "wf_ai_agent",
            name = "Autonomous AI Agent",
            description = "Tool-calling AI agent that reads live device telemetry & weather, then sends a smart summary notification.",
            nodes = listOf(n1, n2, n3),
            edges = listOf(
                WorkflowEdge("age1", n1.id, n2.id, "main"),
                WorkflowEdge("age2", n2.id, n3.id, "main")
            )
        )
    }

    private fun btcDrawerQuickLaunch(): Workflow {
        val n1 = WorkflowNode("bd_1", "trigger_manual", "Tap to Run", 40f, 220f, mapOf("payload" to "{}"))
        val n2 = WorkflowNode("bd_2", "net_http_request", "Coinbase BTC", 250f, 220f,
            mapOf("method" to "GET", "url" to "https://api.coinbase.com/v2/prices/BTC-USD/spot", "headers" to "Accept: application/json", "body" to ""))
        val n3 = WorkflowNode("bd_3", "data_json_extract", "Extract USD", 460f, 220f,
            mapOf("sourcePath" to "data.amount", "outputKey" to "btcUsd"))
        val n4 = WorkflowNode("bd_4", "dev_notification", "Post BTC Price", 670f, 220f,
            mapOf("title" to "Bitcoin Live Price", "message" to "BTC: \${{ \$json.btcUsd }} USD"))
        val n5 = WorkflowNode("bd_5", "ui_notifications_shade", "Slide Drawer", 880f, 220f,
            mapOf("panel" to "notifications"))
        return Workflow(
            id = "wf_btc_drawer_v3",
            name = "BTC Price + Slide Drawer",
            description = "Fetches live BTC price from Coinbase (zero 429 rate limits), posts notification, and pulls down the shade.",
            nodes = listOf(n1, n2, n3, n4, n5),
            edges = listOf(
                WorkflowEdge("bde1", n1.id, n2.id, "main"),
                WorkflowEdge("bde2", n2.id, n3.id, "main"),
                WorkflowEdge("bde3", n3.id, n4.id, "main"),
                WorkflowEdge("bde4", n4.id, n5.id, "main")
            )
        )
    }

    private fun nightRoutineDnd(): Workflow {
        val n1 = WorkflowNode("nr_1", "trigger_manual", "Sleep Mode", 40f, 220f, mapOf("payload" to "{}"))
        val n2 = WorkflowNode("nr_2", "dev_dnd_mode", "Priority DND", 250f, 140f, mapOf("mode" to "priority"))
        val n3 = WorkflowNode("nr_3", "dev_brightness", "Dim Screen", 250f, 300f, mapOf("mode" to "manual", "level" to "25"))
        val n4 = WorkflowNode("nr_4", "dev_toast", "Confirm Night", 460f, 220f, mapOf("text" to "Night Mode Activated"))
        return Workflow(
            id = "wf_night_routine",
            name = "1-Tap Night Routine",
            description = "Switches Do Not Disturb to Priority, dims screen brightness to 25, and confirms with a toast.",
            nodes = listOf(n1, n2, n3, n4),
            edges = listOf(
                WorkflowEdge("nre1", n1.id, n2.id, "main"),
                WorkflowEdge("nre2", n1.id, n3.id, "main"),
                WorkflowEdge("nre3", n2.id, n4.id, "main")
            )
        )
    }
}
