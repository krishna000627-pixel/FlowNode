package com.krishna.flownode.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExpressionEvaluator {

    private val exprRegex = Regex("""\{\{\s*(.*?)\s*\}\}""")
    private val nodeRefRegex = Regex("""^${'$'}node\[['"](.+?)['"]\]\.(.+)$""")
    private val parser = Json { ignoreUnknownKeys = true; isLenient = true }

    fun evaluate(
        template: String,
        currentJson: JsonElement,
        nodeOutputs: Map<String, JsonElement>,
        batteryPercent: Int = -1,
        credentials: Map<String, String> = emptyMap()
    ): String {
        if (!template.contains("{{")) return template
        return exprRegex.replace(template) { match ->
            val expr = match.groupValues[1].trim()
            resolveExpression(expr, currentJson, nodeOutputs, batteryPercent, credentials)
        }
    }

    private fun resolveExpression(
        expr: String,
        currentJson: JsonElement,
        nodeOutputs: Map<String, JsonElement>,
        batteryPercent: Int,
        credentials: Map<String, String>
    ): String {
        return when {
            expr == "\$now" -> SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            expr == "\$timestamp" -> System.currentTimeMillis().toString()
            expr == "\$battery" -> batteryPercent.toString()
            expr == "\$json" -> currentJson.toString()
            expr.startsWith("\$cred.") -> {
                val key = expr.removePrefix("\$cred.").trim().lowercase()
                credentials[key] ?: ""
            }
            expr.startsWith("\$json.") -> {
                val path = expr.removePrefix("\$json.")
                extractPath(currentJson, path) ?: ""
            }
            expr.startsWith("\$node[") -> {
                val m = nodeRefRegex.matchEntire(expr)
                if (m != null) {
                    val nodeName = m.groupValues[1]
                    val path = m.groupValues[2]
                    val target = nodeOutputs[nodeName]
                    if (target != null) extractPath(target, path) ?: "" else ""
                } else ""
            }
            else -> extractPath(currentJson, expr) ?: ""
        }
    }

    fun extractPath(element: JsonElement, dotPath: String): String? {
        if (dotPath.isBlank()) return elementToPlainString(element)
        val parts = dotPath.split(".")
        var cursor: JsonElement = element
        for (part in parts) {
            cursor = when (cursor) {
                is JsonObject -> cursor[part] ?: return null
                is JsonArray -> {
                    val idx = part.toIntOrNull() ?: return null
                    cursor.getOrNull(idx) ?: return null
                }
                else -> return null
            }
        }
        return elementToPlainString(cursor)
    }

    fun parseJsonSafe(raw: String): JsonElement {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return JsonObject(emptyMap())
        return runCatching { parser.parseToJsonElement(trimmed) }
            .getOrElse { JsonObject(mapOf("raw" to JsonPrimitive(trimmed))) }
    }

    private fun elementToPlainString(el: JsonElement): String =
        if (el is JsonPrimitive) el.contentOrNull ?: el.toString() else el.toString()
}
