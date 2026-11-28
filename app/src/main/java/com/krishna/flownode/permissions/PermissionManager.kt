package com.krishna.flownode.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.krishna.flownode.service.FlowAccessibilityService
import com.krishna.flownode.service.FlowNotificationListenerService

data class PermissionItem(
    val id: String,
    val title: String,
    val description: String,
    val isSpecial: Boolean,
    val runtimePermissions: List<String> = emptyList(),
    val granted: Boolean
)

object PermissionManager {

    fun getAllStatuses(context: Context): List<PermissionItem> {
        val list = mutableListOf<PermissionItem>()

        // --- 9 Special Non-Root System Accesses ---
        list.add(
            PermissionItem(
                id = "NOTIFICATION_LISTENER",
                title = "Notification Listener",
                description = "Required for WhatsApp / Chat AI Auto-Responder & Direct Reply",
                isSpecial = true,
                granted = isNotificationListenerEnabled(context)
            )
        )
        list.add(
            PermissionItem(
                id = "ACCESSIBILITY",
                title = "Accessibility Service",
                description = "Required for Home, Back, Lock Screen, Screenshot, Click-by-Text & App triggers",
                isSpecial = true,
                granted = isAccessibilityEnabled(context)
            )
        )
        list.add(
            PermissionItem(
                id = "BATTERY_OPTIMIZATION",
                title = "Ignore Battery Optimization",
                description = "Prevents Android from killing background triggers & webhooks",
                isSpecial = true,
                granted = isIgnoringBatteryOptimizations(context)
            )
        )
        list.add(
            PermissionItem(
                id = "WRITE_SETTINGS",
                title = "Modify System Settings",
                description = "Required for Screen Brightness, Timeout & Auto-Rotate nodes",
                isSpecial = true,
                granted = Settings.System.canWrite(context)
            )
        )
        list.add(
            PermissionItem(
                id = "DND_ACCESS",
                title = "Do Not Disturb Access",
                description = "Required for Silent / Vibrate / Priority / DND mode control",
                isSpecial = true,
                granted = isDndAccessGranted(context)
            )
        )
        list.add(
            PermissionItem(
                id = "OVERLAY",
                title = "Display Over Other Apps",
                description = "Enables background activity launch & floating alerts",
                isSpecial = true,
                granted = Settings.canDrawOverlays(context)
            )
        )
        list.add(
            PermissionItem(
                id = "USAGE_ACCESS",
                title = "Usage Access",
                description = "Enables foreground app detection fallback without root",
                isSpecial = true,
                granted = isUsageAccessGranted(context)
            )
        )
        list.add(
            PermissionItem(
                id = "ALL_FILES",
                title = "All Files Access",
                description = "Required for Read/Write/Copy/List files in /sdcard",
                isSpecial = true,
                granted = isAllFilesGranted(context)
            )
        )
        list.add(
            PermissionItem(
                id = "EXACT_ALARM",
                title = "Exact Alarms & Reminders",
                description = "Ensures scheduled workflows fire reliably on time",
                isSpecial = true,
                granted = isExactAlarmGranted(context)
            )
        )

        // --- 8 Standard Non-Root Runtime Permissions ---
        val notifPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.POST_NOTIFICATIONS)
        } else emptyList()
        list.add(
            PermissionItem(
                id = "POST_NOTIFICATIONS",
                title = "Post Notifications",
                description = "Allows Send Notification & status alerts",
                isSpecial = false,
                runtimePermissions = notifPerm,
                granted = notifPerm.isEmpty() || hasAll(context, notifPerm)
            )
        )

        val smsPerms = listOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
        list.add(
            PermissionItem(
                id = "SMS",
                title = "SMS Send & Receive",
                description = "Required for SMS Remote Phone Control & Send SMS nodes",
                isSpecial = false,
                runtimePermissions = smsPerms,
                granted = hasAll(context, smsPerms)
            )
        )

        val locPerms = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        list.add(
            PermissionItem(
                id = "LOCATION",
                title = "Location & Wi-Fi SSID",
                description = "Required for GPS Location, Geofence & Wi-Fi SSID triggers",
                isSpecial = false,
                runtimePermissions = locPerms,
                granted = hasAll(context, locPerms)
            )
        )

        val camPerms = listOf(Manifest.permission.CAMERA)
        list.add(
            PermissionItem(
                id = "CAMERA",
                title = "Camera (Flashlight / Torch)",
                description = "Required for Torch & Find My Phone flasher",
                isSpecial = false,
                runtimePermissions = camPerms,
                granted = hasAll(context, camPerms)
            )
        )

        val phonePerms = listOf(Manifest.permission.READ_PHONE_STATE)
        list.add(
            PermissionItem(
                id = "PHONE_STATE",
                title = "Phone State (Call Triggers)",
                description = "Required for Incoming / Missed Call triggers",
                isSpecial = false,
                runtimePermissions = phonePerms,
                granted = hasAll(context, phonePerms)
            )
        )

        val btPerms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_CONNECT)
        } else emptyList()
        list.add(
            PermissionItem(
                id = "BLUETOOTH",
                title = "Bluetooth Connect",
                description = "Required for Bluetooth device triggers",
                isSpecial = false,
                runtimePermissions = btPerms,
                granted = btPerms.isEmpty() || hasAll(context, btPerms)
            )
        )

        val contactPerms = listOf(Manifest.permission.READ_CONTACTS)
        list.add(
            PermissionItem(
                id = "CONTACTS",
                title = "Read Contacts",
                description = "Resolves contact names for SMS & Call triggers",
                isSpecial = false,
                runtimePermissions = contactPerms,
                granted = hasAll(context, contactPerms)
            )
        )

        val micPerms = listOf(Manifest.permission.RECORD_AUDIO)
        list.add(
            PermissionItem(
                id = "AUDIO",
                title = "Microphone",
                description = "Optional audio trigger support",
                isSpecial = false,
                runtimePermissions = micPerms,
                granted = hasAll(context, micPerms)
            )
        )

        return list
    }

    fun openSpecialPermissionSettings(context: Context, permissionId: String) {
        val pkgUri = Uri.parse("package:${context.packageName}")
        val intent = when (permissionId) {
            "NOTIFICATION_LISTENER" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "ACCESSIBILITY" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "BATTERY_OPTIMIZATION" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri)
            "WRITE_SETTINGS" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri)
            "DND_ACCESS" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "OVERLAY" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri)
            "USAGE_ACCESS" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            "ALL_FILES" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
            }
            "EXACT_ALARM" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
            }
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            runCatching { context.startActivity(fallback) }
        }
    }

    private fun hasAll(context: Context, perms: List<String>): Boolean =
        perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val target = ComponentName(context, FlowNotificationListenerService::class.java).flattenToString()
        return flat.contains(target) || flat.contains(context.packageName)
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val target = ComponentName(context, FlowAccessibilityService::class.java).flattenToString()
        return enabled.contains(target, ignoreCase = true) || FlowAccessibilityService.instance != null
    }

    private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun isDndAccessGranted(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    private fun isUsageAccessGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        @Suppress("DEPRECATION")
        val mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun isAllFilesGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun isExactAlarmGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            am.canScheduleExactAlarms()
        } else true
    }
}
