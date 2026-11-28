package com.krishna.flownode.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.WorkflowEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class FlowAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastPackage: String = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            if (pkg == lastPackage || pkg == applicationContext.packageName) return
            lastPackage = pkg
            currentForegroundPackage = pkg

            scope.launch {
                val repo = WorkflowRepository(applicationContext)
                val engine = WorkflowEngine(applicationContext, repo)
                val activeWorkflows = repo.loadWorkflows().filter { it.isActive }
                val payload = JsonObject(
                    mapOf(
                        "packageName" to JsonPrimitive(pkg),
                        "event" to JsonPrimitive("app_launched"),
                        "timestamp" to JsonPrimitive(System.currentTimeMillis())
                    )
                ).toString()

                for (wf in activeWorkflows) {
                    val matches = wf.nodes.any { node ->
                        node.typeId == "trigger_app_launched" &&
                            (node.params["packageName"].isNullOrBlank() ||
                                node.params["packageName"].equals(pkg, ignoreCase = true))
                    }
                    if (matches) {
                        engine.execute(wf, triggerSource = "App ($pkg)", overrideInputJson = payload)
                    }
                }
            }
        }
    }

    fun performGlobal(action: Int): Boolean = performGlobalAction(action)

    fun lockDevice(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) else false

    fun takeScreenshotAction(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) else false

    fun clickByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(targetText)
        for (node in matches) {
            var cursor: AccessibilityNodeInfo? = node
            while (cursor != null) {
                if (cursor.isClickable) return cursor.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                cursor = cursor.parent
            }
        }
        return false
    }

    fun tapXY(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun swipeGesture(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 320L): Boolean {
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(80L, 2000L)))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun typeTextIntoFocused(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun dumpScreenText(maxNodes: Int = 80): String {
        val root = rootInActiveWindow ?: return ""
        val out = mutableListOf<String>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || out.size >= maxNodes) return
            val t = node.text?.toString()?.trim()
            val d = node.contentDescription?.toString()?.trim()
            if (!t.isNullOrBlank()) out.add(t)
            else if (!d.isNullOrBlank()) out.add(d)
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return out.distinct().joinToString(" | ")
    }

    fun hasTextOnScreen(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        return !root.findAccessibilityNodeInfosByText(targetText).isNullOrEmpty()
    }

    companion object {
        @Volatile
        var instance: FlowAccessibilityService? = null

        @Volatile
        var currentForegroundPackage: String = ""
    }
}
