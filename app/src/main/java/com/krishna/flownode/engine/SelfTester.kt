package com.krishna.flownode.engine

import android.content.Context
import android.hardware.camera2.CameraManager
import android.provider.Settings
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.permissions.PermissionManager
import com.krishna.flownode.service.FlowAccessibilityService
import com.krishna.flownode.service.FlowKeepAliveService
import com.krishna.flownode.service.FlowNotificationListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class DiagnosticCheck(
    val name: String,
    val passed: Boolean,
    val detail: String
)

object SelfTester {

    suspend fun runAll(context: Context, webhookRunning: Boolean, webhookPort: Int): List<DiagnosticCheck> = withContext(Dispatchers.IO) {
        val results = mutableListOf<DiagnosticCheck>()

        // 1. HTTPS Network check
        val netOk = runCatching {
            val c = (URL("https://api.coinbase.com/v2/prices/BTC-USD/spot").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 6000; requestMethod = "GET"
            }
            val code = c.responseCode
            c.disconnect()
            code in 200..299
        }.getOrDefault(false)
        results.add(DiagnosticCheck("HTTPS / API Network", netOk, if (netOk) "Coinbase API reachable (200 OK)" else "Offline or blocked"))

        // 2. Notification Listener
        val nlBound = FlowNotificationListenerService.instance != null
        results.add(DiagnosticCheck("Notification Listener", nlBound, if (nlBound) "Bound & capturing WhatsApp/Apps" else "Not bound (enable or tap Rebind)"))

        // 3. Accessibility RPA Service
        val accBound = FlowAccessibilityService.instance != null
        results.add(DiagnosticCheck("Accessibility RPA", accBound, if (accBound) "Connected (Tap/Swipe/Type/Drawer ready)" else "Not enabled in Android Accessibility"))

        // 4. Overlay Permission
        val ovOk = Settings.canDrawOverlays(context)
        results.add(DiagnosticCheck("Floating Overlay", ovOk, if (ovOk) "Granted (Edge Launcher ready)" else "Not granted"))

        // 5. 24/7 Keep-Alive Engine
        results.add(DiagnosticCheck("24/7 Keep-Alive Engine", FlowKeepAliveService.isRunning, if (FlowKeepAliveService.isRunning) "Foreground service active" else "Stopped"))

        // 6. Camera Torch Hardware
        val camOk = runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            cm?.cameraIdList?.isNotEmpty() == true
        }.getOrDefault(false)
        results.add(DiagnosticCheck("Torch / Camera2", camOk, if (camOk) "Camera flash hardware detected" else "Unavailable"))

        // 7. Local Storage & KV
        val kvOk = runCatching {
            val repo = WorkflowRepository(context)
            repo.kvSet("_selftest", "ok")
            repo.kvGet("_selftest") == "ok"
        }.getOrDefault(false)
        results.add(DiagnosticCheck("Local Storage / KV", kvOk, if (kvOk) "Read/Write verified" else "Write failed"))

        // 8. Local Webhook & LAN Console
        results.add(DiagnosticCheck("Webhook / LAN Console", webhookRunning, if (webhookRunning) "Listening on port $webhookPort" else "Stopped"))

        // 9. Permissions Score
        val perms = PermissionManager.getAllStatuses(context)
        val granted = perms.count { it.granted }
        results.add(DiagnosticCheck("Non-Root Permissions", granted == perms.size, "$granted / ${perms.size} granted"))

        results
    }
}
