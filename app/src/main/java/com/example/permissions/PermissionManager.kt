package com.example.permissions

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

import com.example.service.BrstiAccessibilityService

data class PermissionSnapshot(
    val recordAudioGranted: Boolean = false,
    val cameraGranted: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val readContactsGranted: Boolean = false,
    val callPhoneGranted: Boolean = false,
    val answerPhoneCallsGranted: Boolean = false,
    val callScreeningRoleHeld: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val overlayPermissionGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val writeSettingsGranted: Boolean = false
)

object PermissionManager {
    fun captureSnapshot(context: Context): PermissionSnapshot {
        val mic = hasPermission(context, Manifest.permission.RECORD_AUDIO)
        val camera = hasPermission(context, Manifest.permission.CAMERA)
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val contacts = hasPermission(context, Manifest.permission.READ_CONTACTS)
        val call = hasPermission(context, Manifest.permission.CALL_PHONE)
        val answerCalls = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            hasPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) &&
                hasPermission(context, Manifest.permission.READ_PHONE_STATE)
        } else {
            false
        }
        val callScreeningHeld = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val rm = context.getSystemService(RoleManager::class.java)
                rm?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            }.getOrDefault(false)
        } else {
            false
        }
        val notifListener = NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .contains(context.packageName)
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        val overlayGranted = Settings.canDrawOverlays(context)
        val accessibilityGranted = BrstiAccessibilityService.isConnected() || isAccessibilityEnabledInSettings(context)
        val writeSettingsGranted = Settings.System.canWrite(context)

        return PermissionSnapshot(
            recordAudioGranted = mic,
            cameraGranted = camera,
            postNotificationsGranted = notif,
            readContactsGranted = contacts,
            callPhoneGranted = call,
            answerPhoneCallsGranted = answerCalls,
            callScreeningRoleHeld = callScreeningHeld,
            notificationListenerEnabled = notifListener,
            batteryOptimizationIgnored = batteryIgnored,
            overlayPermissionGranted = overlayGranted,
            accessibilityEnabled = accessibilityGranted,
            writeSettingsGranted = writeSettingsGranted
        )
    }

    fun createCallScreeningRoleIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val rm = context.getSystemService(RoleManager::class.java) ?: return null
        return if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        } else {
            null
        }
    }

    private fun isAccessibilityEnabledInSettings(context: Context): Boolean {
        return runCatching {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            enabledServices.contains(context.packageName, ignoreCase = true)
        }.getOrDefault(false)
    }

    fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun openAppSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openNotificationListenerSettingsIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openBatteryOptimizationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openOverlayPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openAccessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openWriteSettingsPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
