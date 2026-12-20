package com.example.device

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import com.example.permissions.PermissionManager
import com.example.service.BrstiAccessibilityService
import kotlin.math.roundToInt

enum class RingerProfile(val id: String, val bengaliLabel: String, val audioMode: Int) {
    NORMAL("normal", "রিং চালু", AudioManager.RINGER_MODE_NORMAL),
    VIBRATE("vibrate", "ভাইব্রেট", AudioManager.RINGER_MODE_VIBRATE),
    SILENT("silent", "সাইলেন্ট", AudioManager.RINGER_MODE_SILENT);

    companion object {
        fun fromAudioMode(mode: Int): RingerProfile {
            return entries.firstOrNull { it.audioMode == mode } ?: NORMAL
        }

        fun fromCommand(raw: String): RingerProfile? {
            val norm = raw.trim().lowercase()
            return when {
                norm.contains("vibrate") || norm.contains("ভাইব্রেট") -> VIBRATE
                norm.contains("silent") || norm.contains("mute") || norm.contains("সাইলেন্ট") || norm.contains("নীরব") -> SILENT
                norm.contains("normal") || norm.contains("ring") || norm.contains("রিং") || norm.contains("সাউন্ড") -> NORMAL
                else -> null
            }
        }
    }
}

data class ControlCenterSnapshot(
    val brightnessPercent: Int = 65,
    val autoBrightness: Boolean = false,
    val mediaVolumePercent: Int = 55,
    val ringVolumePercent: Int = 65,
    val alarmVolumePercent: Int = 75,
    val ringerProfile: RingerProfile = RingerProfile.NORMAL,
    val autoRotateEnabled: Boolean = false,
    val screenTimeoutSeconds: Int = 60,
    val flashlightOn: Boolean = false,
    val wifiConnected: Boolean = false,
    val mobileDataActive: Boolean = false,
    val canWriteSettings: Boolean = false,
    val dndPolicyAccessGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false
)

data class LauncherAppShortcut(
    val label: String,
    val packageName: String
)

object MobileControlManager {

    @Volatile
    var isTorchOn: Boolean = false
        private set

    fun percentToStreamIndex(percent: Int, maxIndex: Int): Int {
        if (maxIndex <= 0) return 0
        val clamped = percent.coerceIn(0, 100)
        return ((clamped / 100f) * maxIndex).roundToInt().coerceIn(0, maxIndex)
    }

    fun streamIndexToPercent(currentIndex: Int, maxIndex: Int): Int {
        if (maxIndex <= 0) return 0
        return ((currentIndex.coerceIn(0, maxIndex) * 100f) / maxIndex).roundToInt().coerceIn(0, 100)
    }

    fun percentToBrightnessValue(percent: Int): Int {
        val clamped = percent.coerceIn(5, 100)
        return ((clamped * 255f) / 100f).roundToInt().coerceIn(14, 255)
    }

    fun brightnessValueToPercent(value: Int): Int {
        return ((value.coerceIn(0, 255) * 100f) / 255f).roundToInt().coerceIn(5, 100)
    }

    fun formatTimeoutLabel(seconds: Int): String {
        return when {
            seconds < 60 -> "${seconds}সেঃ"
            seconds % 60 == 0 -> "${seconds / 60}মিঃ"
            else -> "${seconds / 60}মিঃ ${seconds % 60}সেঃ"
        }
    }

    fun captureSnapshot(context: Context): ControlCenterSnapshot {
        val resolver = context.contentResolver
        val brightnessRaw = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(150)
        val brightnessMode = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        }.getOrDefault(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val autoRotate = runCatching {
            Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        }.getOrDefault(false)
        val timeoutMs = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
        }.getOrDefault(60_000)

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaPct = am?.let {
            streamIndexToPercent(
                it.getStreamVolume(AudioManager.STREAM_MUSIC),
                it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            )
        } ?: 50
        val ringPct = am?.let {
            streamIndexToPercent(
                it.getStreamVolume(AudioManager.STREAM_RING),
                it.getStreamMaxVolume(AudioManager.STREAM_RING)
            )
        } ?: 60
        val alarmPct = am?.let {
            streamIndexToPercent(
                it.getStreamVolume(AudioManager.STREAM_ALARM),
                it.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            )
        } ?: 75
        val ringerProfile = am?.let { RingerProfile.fromAudioMode(it.ringerMode) } ?: RingerProfile.NORMAL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val mobileConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndGranted = nm?.isNotificationPolicyAccessGranted ?: false

        return ControlCenterSnapshot(
            brightnessPercent = brightnessValueToPercent(brightnessRaw),
            autoBrightness = brightnessMode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
            mediaVolumePercent = mediaPct,
            ringVolumePercent = ringPct,
            alarmVolumePercent = alarmPct,
            ringerProfile = ringerProfile,
            autoRotateEnabled = autoRotate,
            screenTimeoutSeconds = (timeoutMs / 1000).coerceIn(15, 1800),
            flashlightOn = isTorchOn,
            wifiConnected = wifiConnected,
            mobileDataActive = mobileConnected,
            canWriteSettings = Settings.System.canWrite(context),
            dndPolicyAccessGranted = dndGranted,
            accessibilityEnabled = BrstiAccessibilityService.isConnected()
        )
    }

    fun setExactVolumePercent(context: Context, stream: Int, percent: Int): Result<String> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return Result.failure(IllegalStateException("অডিও সার্ভিস পাওয়া যায়নি।"))
        val clampedPct = percent.coerceIn(0, 100)
        val maxVol = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val targetIdx = percentToStreamIndex(clampedPct, maxVol)
        return runCatching {
            am.setStreamVolume(stream, targetIdx, AudioManager.FLAG_SHOW_UI)
            val streamLabel = when (stream) {
                AudioManager.STREAM_RING -> "রিং"
                AudioManager.STREAM_ALARM -> "অ্যালার্ম"
                else -> "মিডিয়া"
            }
            "$streamLabel ভলিউম $clampedPct% করা হয়েছে।"
        }.recoverCatching { err ->
            if (err is SecurityException) {
                openNotificationPolicyAccess(context)
                throw IllegalStateException("Do Not Disturb অনুমতি না থাকায় রিং ভলিউম পরিবর্তন করা যায়নি। খোলা সেটিংস থেকে অনুমতি দিন।")
            }
            throw err
        }
    }

    fun setRingerProfile(context: Context, profile: RingerProfile): Result<String> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return Result.failure(IllegalStateException("অডিও সার্ভিস পাওয়া যায়নি।"))
        return try {
            if (profile == RingerProfile.SILENT) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm != null && !nm.isNotificationPolicyAccessGranted) {
                    openNotificationPolicyAccess(context)
                    return Result.failure(
                        IllegalStateException("সাইলেন্ট মোড চালু করতে DND (Do Not Disturb) অ্যাক্সেস অনুমতি দিন।")
                    )
                }
            }
            am.ringerMode = profile.audioMode
            Result.success("ফোনের সাউন্ড প্রোফাইল '${profile.bengaliLabel}' করা হয়েছে।")
        } catch (e: SecurityException) {
            openNotificationPolicyAccess(context)
            Result.failure(IllegalStateException("সাইলেন্ট বা রিং পরিবর্তন করতে DND অ্যাক্সেস চালু করুন।"))
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    fun setAutoRotate(context: Context, enabled: Boolean): Result<String> {
        if (!Settings.System.canWrite(context)) {
            runCatching { context.startActivity(PermissionManager.openWriteSettingsPermissionIntent(context)) }
            return Result.failure(
                IllegalStateException("অটো-রোটেট বদলাতে 'Modify system settings' থেকে Brsti Ai চালু করুন।")
            )
        }
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (enabled) 1 else 0
            )
            if (enabled) "অটো-রোটেট চালু করা হয়েছে।" else "অটো-রোটেট বন্ধ করা হয়েছে।"
        }
    }

    fun setScreenTimeoutSeconds(context: Context, seconds: Int): Result<String> {
        if (!Settings.System.canWrite(context)) {
            runCatching { context.startActivity(PermissionManager.openWriteSettingsPermissionIntent(context)) }
            return Result.failure(
                IllegalStateException("স্ক্রিন টাইমআউট সেট করতে 'Modify system settings' অনুমতি দিন।")
            )
        }
        val clamped = seconds.coerceIn(15, 1800)
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_OFF_TIMEOUT,
                clamped * 1000
            )
            "স্ক্রিন টাইমআউট ${formatTimeoutLabel(clamped)} করা হয়েছে।"
        }
    }

    fun setFlashlight(context: Context, enabled: Boolean): Result<Boolean> {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return Result.failure(IllegalStateException("ক্যামেরা ফ্ল্যাশ পাওয়া যায়নি।"))
        return runCatching {
            val backId = cm.cameraIdList.firstOrNull()
                ?: throw IllegalStateException("ডিভাইসে ফ্ল্যাশলাইট পাওয়া যায়নি।")
            cm.setTorchMode(backId, enabled)
            isTorchOn = enabled
            enabled
        }
    }

    fun openSystemControlPanel(context: Context, panelType: String): Result<String> {
        val norm = panelType.trim().lowercase()
        val intent: Intent? = when {
            norm.contains("internet") || norm.contains("ইন্টারনেট") || norm.contains("data") || norm.contains("নেট") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                } else {
                    Intent(Settings.ACTION_WIRELESS_SETTINGS)
                }
            }
            norm.contains("wifi") || norm.contains("wi-fi") || norm.contains("ওয়াইফাই") || norm.contains("ওয়াই-ফাই") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_WIFI)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
            }
            norm.contains("volume") || norm.contains("sound") || norm.contains("ভলিউম") || norm.contains("সাউন্ড") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_VOLUME)
                } else {
                    Intent(Settings.ACTION_SOUND_SETTINGS)
                }
            }
            norm.contains("bluetooth") || norm.contains("ব্লুটুথ") -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            norm.contains("hotspot") || norm.contains("tether") || norm.contains("হটস্পট") -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            norm.contains("display") || norm.contains("screen") || norm.contains("ডিসপ্লে") -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            norm.contains("battery") || norm.contains("ব্যাটারি") -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            norm.contains("location") || norm.contains("gps") || norm.contains("লোকেশন") -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            norm.contains("nfc") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_NFC)
                } else {
                    Intent(Settings.ACTION_NFC_SETTINGS)
                }
            }
            norm.contains("accessibility") || norm.contains("অ্যাক্সেসিবিলিটি") -> PermissionManager.openAccessibilitySettingsIntent()
            else -> Intent(Settings.ACTION_SETTINGS)
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return runCatching {
            if (intent != null && intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                "সিস্টেম কন্ট্রোল প্যানেল খোলা হয়েছে ($panelType)।"
            } else {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "সিস্টেম সেটিংস খোলা হয়েছে।"
            }
        }
    }

    fun openNotificationPolicyAccess(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun loadQuickApps(context: Context): List<LauncherAppShortcut> {
        val ownPkg = context.packageName
        val priorityPackages = listOf(
            "com.whatsapp",
            "com.google.android.youtube",
            "com.facebook.katana",
            "com.facebook.orca",
            "com.android.chrome",
            "com.instagram.android",
            "org.telegram.messenger",
            "com.google.android.apps.maps",
            "com.google.android.gm",
            "com.google.android.apps.photos",
            "com.android.vending",
            "com.bKash.customerapp",
            "com.konasl.nagad",
            "com.google.android.dialer",
            "com.google.android.apps.messaging",
            "com.android.settings"
        )
        val priorityRank = priorityPackages.withIndex().associate { it.value to it.index }

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val infos = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentActivities(mainIntent, 0)
            }
        }.getOrDefault(emptyList())

        return infos.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName?.trim().orEmpty()
            if (pkg.isBlank() || pkg == ownPkg) return@mapNotNull null
            val label = info.loadLabel(context.packageManager)?.toString()?.trim().orEmpty()
            if (label.isBlank()) return@mapNotNull null
            LauncherAppShortcut(label = label, packageName = pkg)
        }
            .distinctBy { it.packageName }
            .sortedWith(
                compareBy<LauncherAppShortcut> { priorityRank[it.packageName] ?: 999 }
                    .thenBy { it.label.lowercase() }
            )
            .take(16)
    }
}
