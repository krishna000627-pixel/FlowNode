package com.krishna.flownode.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.FileObserver
import android.os.IBinder
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.krishna.flownode.FlowNodeApp
import com.krishna.flownode.MainActivity
import com.krishna.flownode.R
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.WorkflowEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class FlowKeepAliveService : Service(), SensorEventListener, LocationListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: WorkflowRepository
    private lateinit var engine: WorkflowEngine

    private var sensorManager: SensorManager? = null
    private var lastShakeTime = 0L
    private var clipboardManager: ClipboardManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val fileObservers = mutableListOf<FileObserver>()
    private val geofenceInsideMap = mutableMapOf<String, Boolean>()

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        val text = clipboardManager?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        if (text.isBlank()) return@OnPrimaryClipChangedListener
        fireTrigger("trigger_clipboard_change", "Clipboard", mapOf("text" to text)) { params ->
            val filter = params["containsText"].orEmpty()
            filter.isBlank() || text.contains(filter, ignoreCase = true)
        }
    }

    private val dynamicReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON ->
                    fireTrigger("trigger_screen_state", "Screen On", mapOf("event" to "on")) { p ->
                        p["event"].isNullOrBlank() || p["event"].equals("on", true)
                    }
                Intent.ACTION_SCREEN_OFF ->
                    fireTrigger("trigger_screen_state", "Screen Off", mapOf("event" to "off")) { p ->
                        p["event"].isNullOrBlank() || p["event"].equals("off", true)
                    }
                Intent.ACTION_USER_PRESENT ->
                    fireTrigger("trigger_screen_state", "Screen Unlocked", mapOf("event" to "unlocked")) { p ->
                        p["event"].isNullOrBlank() || p["event"].equals("unlocked", true)
                    }
                Intent.ACTION_HEADSET_PLUG -> {
                    val stateInt = intent.getIntExtra("state", -1)
                    val st = if (stateInt == 1) "plugged" else "unplugged"
                    fireTrigger("trigger_headset", "Headset $st", mapOf("state" to st)) { p ->
                        p["state"].isNullOrBlank() || p["state"].equals(st, true)
                    }
                }
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                    val isOn = Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
                    val st = if (isOn) "on" else "off"
                    fireTrigger("trigger_airplane_mode", "Airplane $st", mapOf("state" to st)) { p ->
                        p["state"].isNullOrBlank() || p["state"].equals(st, true)
                    }
                }
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val st = if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED) "connected" else "disconnected"
                    @Suppress("DEPRECATION")
                    val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val devName = runCatching { device?.name }.getOrNull().orEmpty()
                    fireTrigger("trigger_bluetooth", "Bluetooth $st", mapOf("state" to st, "deviceName" to devName)) { p ->
                        val stOk = p["state"].isNullOrBlank() || p["state"].equals(st, true)
                        val nameOk = p["deviceName"].isNullOrBlank() || devName.contains(p["deviceName"].orEmpty(), true)
                        stOk && nameOk
                    }
                }
                TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                    val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE).orEmpty().lowercase()
                    val mapped = when {
                        stateStr.contains("ring") -> "ringing"
                        stateStr.contains("offhook") -> "answered"
                        else -> "idle"
                    }
                    fireTrigger("trigger_call_state", "Call ($mapped)", mapOf("state" to mapped)) { p ->
                        p["state"].isNullOrBlank() || p["state"].equals(mapped, true)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repo = WorkflowRepository(applicationContext)
        engine = WorkflowEngine(applicationContext, repo)
        isRunning = true

        registerDynamicReceivers()
        registerShakeSensor()
        registerClipboardWatcher()
        registerWifiCallback()
        registerFileWatchers()
        registerGeofenceLocation()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(this, FlowNodeApp.ENGINE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("FlowNode 24/7 Engine Active")
            .setContentText("Monitoring Shake, Connectivity, Calls, Clipboard, Files & Geofences")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
        runCatching { unregisterReceiver(dynamicReceiver) }
        runCatching { sensorManager?.unregisterListener(this) }
        runCatching { clipboardManager?.removePrimaryClipChangedListener(clipListener) }
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            networkCallback?.let { cm?.unregisterNetworkCallback(it) }
        }
        fileObservers.forEach { runCatching { it.stopWatching() } }
        fileObservers.clear()
        runCatching {
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            lm?.removeUpdates(this)
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun registerDynamicReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(this, dynamicReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    private fun registerShakeSensor() {
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accel != null) {
            sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val gX = event.values[0] / SensorManager.GRAVITY_EARTH
        val gY = event.values[1] / SensorManager.GRAVITY_EARTH
        val gZ = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gX * gX + gY * gY + gZ * gZ)
        val now = System.currentTimeMillis()
        if (gForce > 2.35f && now - lastShakeTime > 1800L) {
            lastShakeTime = now
            fireTrigger("trigger_shake", "Shake Gesture", mapOf("gForce" to "%.2f".format(gForce))) { p ->
                val threshold = when (p["sensitivity"]?.lowercase()) {
                    "high" -> 1.9f
                    "low" -> 2.9f
                    else -> 2.35f
                }
                gForce >= threshold
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun registerClipboardWatcher() {
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
    }

    private fun registerWifiCallback() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                fireTrigger("trigger_wifi_state", "Wi-Fi Connected", mapOf("state" to "connected")) { p ->
                    p["state"].isNullOrBlank() || p["state"].equals("connected", true)
                }
            }
            override fun onLost(network: Network) {
                fireTrigger("trigger_wifi_state", "Wi-Fi Disconnected", mapOf("state" to "disconnected")) { p ->
                    p["state"].isNullOrBlank() || p["state"].equals("disconnected", true)
                }
            }
        }
        networkCallback = cb
        runCatching { cm.registerNetworkCallback(req, cb) }
    }

    private fun registerFileWatchers() {
        val paths = repo.loadWorkflows()
            .filter { it.isActive }
            .flatMap { it.nodes }
            .filter { it.typeId == "trigger_file_watcher" }
            .mapNotNull { it.params["path"]?.takeIf { p -> p.isNotBlank() } }
            .distinct()

        for (path in paths) {
            val dir = File(path)
            if (!dir.exists()) continue
            @Suppress("DEPRECATION")
            val obs = object : FileObserver(dir.absolutePath, CREATE or MODIFY or DELETE) {
                override fun onEvent(event: Int, filePath: String?) {
                    val evtName = when (event and ALL_EVENTS) {
                        CREATE -> "created"
                        DELETE -> "deleted"
                        else -> "modified"
                    }
                    fireTrigger("trigger_file_watcher", "File $evtName", mapOf("path" to path, "file" to filePath.orEmpty(), "event" to evtName)) { p ->
                        p["path"].isNullOrBlank() || p["path"] == path
                    }
                }
            }
            obs.startWatching()
            fileObservers.add(obs)
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerGeofenceLocation() {
        val hasGeo = repo.loadWorkflows().any { wf -> wf.isActive && wf.nodes.any { it.typeId == "trigger_location_geofence" } }
        if (!hasGeo) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        runCatching {
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 60_000L, 50f, this)
            } else if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 60_000L, 50f, this)
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        scope.launch {
            val active = repo.loadWorkflows().filter { it.isActive }
            active.forEach { wf ->
                wf.nodes.filter { it.typeId == "trigger_location_geofence" }.forEach { node ->
                    val targetLat = node.params["lat"]?.toDoubleOrNull() ?: return@forEach
                    val targetLon = node.params["lon"]?.toDoubleOrNull() ?: return@forEach
                    val radius = node.params["radiusMeters"]?.toDoubleOrNull() ?: 200.0
                    val dist = haversineMeters(location.latitude, location.longitude, targetLat, targetLon)
                    val inside = dist <= radius
                    val prev = geofenceInsideMap[node.id]
                    geofenceInsideMap[node.id] = inside
                    val transition = node.params["transition"]?.lowercase() ?: "enter"
                    val fired = (transition == "enter" && inside && prev == false) ||
                        (transition == "exit" && !inside && prev == true)
                    if (fired) {
                        val payload = JsonObject(
                            mapOf(
                                "lat" to JsonPrimitive(location.latitude),
                                "lon" to JsonPrimitive(location.longitude),
                                "distanceMeters" to JsonPrimitive(dist.toInt()),
                                "transition" to JsonPrimitive(transition)
                            )
                        ).toString()
                        engine.execute(wf, triggerSource = "Geofence ($transition)", overrideInputJson = payload)
                    }
                }
            }
        }
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    private fun fireTrigger(
        triggerTypeId: String,
        sourceLabel: String,
        data: Map<String, String>,
        matcher: (Map<String, String>) -> Boolean
    ) {
        scope.launch {
            val payload = JsonObject(
                data.mapValues { JsonPrimitive(it.value) } + ("timestamp" to JsonPrimitive(System.currentTimeMillis()))
            ).toString()
            repo.loadWorkflows().filter { it.isActive }.forEach { wf ->
                val ok = wf.nodes.any { it.typeId == triggerTypeId && matcher(it.params) }
                if (ok) {
                    engine.execute(wf, triggerSource = sourceLabel, overrideInputJson = payload)
                }
            }
        }
    }

    companion object {
        private const val NOTIF_ID = 7001

        @Volatile
        var isRunning: Boolean = false

        fun start(context: Context) {
            val intent = Intent(context, FlowKeepAliveService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FlowKeepAliveService::class.java))
        }
    }
}
