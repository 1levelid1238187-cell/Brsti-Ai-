package com.example.device

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import java.util.Locale
import kotlin.math.roundToInt

data class DeviceHealthSnapshot(
    val deviceName: String = "",
    val androidVersion: String = "",
    val ramTotalMb: Long = 0L,
    val ramAvailableMb: Long = 0L,
    val ramUsedPercent: Int = 0,
    val storageTotalGb: Double = 0.0,
    val storageFreeGb: Double = 0.0,
    val storageUsedPercent: Int = 0,
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val batteryTempC: Double = 0.0,
    val batteryHealthLabel: String = "স্বাভাবিক",
    val networkLabel: String = "অফলাইন",
    val brightnessPercent: Int = 50
)

data class UnitConversionResult(
    val inputValue: Double,
    val fromLabel: String,
    val toLabel: String,
    val outputValue: Double,
    val summaryText: String
)

object SmartUtilityEngine {

    fun captureDeviceHealth(context: Context): DeviceHealthSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        var ramTotalMb = 0L
        var ramAvailMb = 0L
        var ramUsedPct = 0
        if (am != null) {
            am.getMemoryInfo(memInfo)
            ramTotalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
            ramAvailMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
            ramUsedPct = (((ramTotalMb - ramAvailMb).toDouble() / ramTotalMb.toDouble()) * 100.0)
                .roundToInt().coerceIn(0, 100)
        }

        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalBytes = stat?.let { it.blockCountLong * it.blockSizeLong } ?: 0L
        val freeBytes = stat?.let { it.availableBlocksLong * it.blockSizeLong } ?: 0L
        val totalGb = totalBytes / (1024.0 * 1024.0 * 1024.0)
        val freeGb = freeBytes / (1024.0 * 1024.0 * 1024.0)
        val storageUsedPct = if (totalBytes > 0L) {
            (((totalBytes - freeBytes).toDouble() / totalBytes.toDouble()) * 100.0)
                .roundToInt().coerceIn(0, 100)
        } else 0

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = tempTenths / 10.0
        val healthCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "ভালো"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "অতিরিক্ত গরম"
            BatteryManager.BATTERY_HEALTH_DEAD -> "দুর্বল"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "ওভার ভোল্টেজ"
            else -> "স্বাভাবিক"
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val netLabel = when {
            caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> "অফলাইন"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val downKbps = caps.linkDownstreamBandwidthKbps
                if (downKbps > 0) "Wi-Fi (${downKbps / 1000} Mbps)" else "Wi-Fi যুক্ত"
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "মোবাইল ডেটা"
            else -> "অনলাইন"
        }

        val rawBright = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        }.getOrDefault(128)
        val brightPct = ((rawBright / 255.0) * 100.0).roundToInt().coerceIn(0, 100)

        val devName = listOf(Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .joinToString(" ")

        return DeviceHealthSnapshot(
            deviceName = devName,
            androidVersion = "Android ${Build.VERSION.RELEASE}",
            ramTotalMb = ramTotalMb,
            ramAvailableMb = ramAvailMb,
            ramUsedPercent = ramUsedPct,
            storageTotalGb = totalGb,
            storageFreeGb = freeGb,
            storageUsedPercent = storageUsedPct,
            batteryPercent = batteryPct,
            isCharging = charging,
            batteryTempC = tempC,
            batteryHealthLabel = healthLabel,
            networkLabel = netLabel,
            brightnessPercent = brightPct
        )
    }

    fun normalizeCurrencyCode(raw: String): String? {
        return when (raw.trim().lowercase()) {
            "usd", "dollar", "dollars", "ডলার", "us dollar" -> "USD"
            "bdt", "taka", "tk", "টাকা", "বাংলাদেশি টাকা" -> "BDT"
            "inr", "rupee", "rupees", "রুপি", "ভারতীয় রুপি" -> "INR"
            "sar", "riyal", "সৌদি রিয়াল", "রিয়াল" -> "SAR"
            "aed", "dirham", "দিরহাম", "ডিরহাম" -> "AED"
            "eur", "euro", "ইউরো" -> "EUR"
            "gbp", "pound sterling", "পাউন্ড স্টার্লিং" -> "GBP"
            "myr", "ringgit", "রিঙ্গিত" -> "MYR"
            "sgd", "সিঙ্গাপুর ডলার" -> "SGD"
            else -> {
                val up = raw.trim().uppercase()
                if (up.length == 3 && up.all { it in 'A'..'Z' }) up else null
            }
        }
    }

    fun convertUnitOrLand(amount: Double, fromRaw: String, toRaw: String): Result<UnitConversionResult> {
        val from = canonicalUnit(fromRaw)
        val to = canonicalUnit(toRaw)
        if (from == null || to == null) {
            return Result.failure(IllegalArgumentException("ইউনিট চেনা যায়নি ($fromRaw -> $toRaw)"))
        }

        // Temperature
        if (from.group == UnitGroup.TEMP && to.group == UnitGroup.TEMP) {
            val celsius = when (from.key) {
                "c" -> amount
                "f" -> (amount - 32.0) * 5.0 / 9.0
                else -> amount - 273.15
            }
            val result = when (to.key) {
                "c" -> celsius
                "f" -> (celsius * 9.0 / 5.0) + 32.0
                else -> celsius + 273.15
            }
            return Result.success(
                UnitConversionResult(
                    inputValue = amount,
                    fromLabel = from.display,
                    toLabel = to.display,
                    outputValue = result,
                    summaryText = "${formatNum(amount)} ${from.display} = ${formatNum(result)} ${to.display}"
                )
            )
        }

        if (from.group != to.group) {
            return Result.failure(IllegalArgumentException("${from.display} থেকে ${to.display}-তে সরাসরি রূপান্তর সম্ভব নয়।"))
        }

        val base = amount * from.toBaseFactor
        val result = base / to.toBaseFactor
        return Result.success(
            UnitConversionResult(
                inputValue = amount,
                fromLabel = from.display,
                toLabel = to.display,
                outputValue = result,
                summaryText = "${formatNum(amount)} ${from.display} = ${formatNum(result)} ${to.display}"
            )
        )
    }

    fun formatNum(value: Double): String {
        val roundedLong = value.toLong()
        if (kotlin.math.abs(value - roundedLong.toDouble()) < 0.0001) {
            return roundedLong.toString()
        }
        return String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }

    private enum class UnitGroup { LENGTH, WEIGHT, TEMP, DATA, LAND_AREA, SPEED }

    private data class UnitSpec(
        val key: String,
        val display: String,
        val group: UnitGroup,
        val toBaseFactor: Double
    )

    private fun canonicalUnit(raw: String): UnitSpec? {
        return when (raw.trim().lowercase()) {
            // Length (base: meter)
            "m", "meter", "meters", "মিটার" -> UnitSpec("m", "মিটার", UnitGroup.LENGTH, 1.0)
            "km", "kilometer", "kilometers", "কিমি", "কিলোমিটার" -> UnitSpec("km", "কিলোমিটার", UnitGroup.LENGTH, 1000.0)
            "cm", "centimeter", "সেমি", "সেন্টিমিটার" -> UnitSpec("cm", "সেন্টিমিটার", UnitGroup.LENGTH, 0.01)
            "mile", "miles", "মাইল" -> UnitSpec("mile", "মাইল", UnitGroup.LENGTH, 1609.344)
            "ft", "foot", "feet", "ফুট" -> UnitSpec("ft", "ফুট", UnitGroup.LENGTH, 0.3048)
            "in", "inch", "inches", "ইঞ্চি" -> UnitSpec("in", "ইঞ্চি", UnitGroup.LENGTH, 0.0254)

            // Weight (base: gram)
            "g", "gram", "grams", "গ্রাম" -> UnitSpec("g", "গ্রাম", UnitGroup.WEIGHT, 1.0)
            "kg", "kilogram", "কিলো", "কেজি", "কিলোগ্রাম" -> UnitSpec("kg", "কেজি", UnitGroup.WEIGHT, 1000.0)
            "lb", "lbs", "pound", "pounds", "পাউন্ড" -> UnitSpec("lb", "পাউন্ড", UnitGroup.WEIGHT, 453.59237)
            "mon", "maund", "মণ" -> UnitSpec("mon", "মণ", UnitGroup.WEIGHT, 37324.2)
            "ser", "সের" -> UnitSpec("ser", "সের", UnitGroup.WEIGHT, 933.105)

            // Temperature
            "c", "celsius", "সেলসিয়াস", "ডিগ্রি সেলসিয়াস" -> UnitSpec("c", "°C", UnitGroup.TEMP, 1.0)
            "f", "fahrenheit", "ফারেনহাইট" -> UnitSpec("f", "°F", UnitGroup.TEMP, 1.0)
            "k", "kelvin", "কেলভিন" -> UnitSpec("k", "K", UnitGroup.TEMP, 1.0)

            // Digital Data (base: MB)
            "mb", "megabyte", "এমবি" -> UnitSpec("mb", "MB", UnitGroup.DATA, 1.0)
            "gb", "gigabyte", "জিবি" -> UnitSpec("gb", "GB", UnitGroup.DATA, 1024.0)
            "tb", "terabyte", "টিবি" -> UnitSpec("tb", "TB", UnitGroup.DATA, 1024.0 * 1024.0)
            "kb", "kilobyte", "কেবি" -> UnitSpec("kb", "KB", UnitGroup.DATA, 1.0 / 1024.0)

            // Land Area (Bangladesh/Bengal standard; base: sq ft)
            "sqft", "sq ft", "বর্গফুট" -> UnitSpec("sqft", "বর্গফুট", UnitGroup.LAND_AREA, 1.0)
            "decimal", "shotangsho", "শতাংশ", "শতক", "ডিসিমাল" -> UnitSpec("decimal", "শতাংশ", UnitGroup.LAND_AREA, 435.6)
            "katha", "কাঠা" -> UnitSpec("katha", "কাঠা", UnitGroup.LAND_AREA, 720.0)
            "bigha", "বিঘা" -> UnitSpec("bigha", "বিঘা", UnitGroup.LAND_AREA, 14400.0)
            "acre", "acres", "একর" -> UnitSpec("acre", "একর", UnitGroup.LAND_AREA, 43560.0)

            // Speed (base: km/h)
            "kmh", "km/h", "kph" -> UnitSpec("kmh", "km/h", UnitGroup.SPEED, 1.0)
            "mph" -> UnitSpec("mph", "mph", UnitGroup.SPEED, 1.609344)
            else -> null
        }
    }
}
