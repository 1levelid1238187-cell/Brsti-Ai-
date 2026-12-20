package com.example.data.cloud

import android.os.Build
import com.example.data.local.BkashPendingRequestSnapshot
import com.example.data.local.CustomLinkItem
import com.example.data.local.SubscriptionPlanItem
import com.example.data.local.SubscriptionStateSnapshot
import com.example.data.local.UserSecurityStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LicenseActivationOutcome(
    val success: Boolean,
    val message: String,
    val isPro: Boolean = false
)

data class ServerBroadcastSnapshot(
    val serverShutdownEnabled: Boolean = false,
    val updatePopupEnabled: Boolean = false,
    val broadcastPopupTitle: String = "",
    val broadcastPopupMessage: String = "",
    val updateDownloadUrl: String = ""
)

data class AdminProfilePayload(
    val adminName: String = "",
    val adminEmail: String = "",
    val adminDevice: String = "",
    val adminBio: String = "",
    val creatorName: String = "",
    val creatorBio: String = ""
)

data class AdminLicenseRecord(
    val licenseKey: String = "",
    val status: String = "ACTIVE",
    val planName: String = "Brsti Ai Pro",
    val boundDeviceId: String = "",
    val boundDeviceModel: String = ""
)

data class AdminDeviceQuotaRecord(
    val deviceId: String = "",
    val dateKey: String = "",
    val usedSecondsToday: Int = 0,
    val userName: String = "Brsti User",
    val deviceModel: String = "Android Device",
    val androidVersion: String = "",
    val locationLabel: String = "",
    val timezone: String = "",
    val isPro: Boolean = false,
    val giftedByAdmin: Boolean = false,
    val planName: String = "",
    val subscriptionExpiresAtMs: Long = 0L,
    val isAdminAccount: Boolean = false,
    val isBanned: Boolean = false,
    val hasGeminiKey: Boolean = false,
    val lastSeenMs: Long = 0L,
    val licenseKey: String = ""
) {
    fun isCurrentlyOnline(nowMs: Long = System.currentTimeMillis()): Boolean {
        return lastSeenMs > 0L && (nowMs - lastSeenMs) <= 180_000L
    }
}

data class AdminBkashRequestRecord(
    val requestId: String = "",
    val deviceId: String = "",
    val userName: String = "Brsti User",
    val deviceModel: String = "Android Device",
    val planId: String = "",
    val planName: String = "Monthly Pro",
    val amountBdt: Int = 0,
    val durationDays: Int = 30,
    val senderNumber: String = "",
    val trxId: String = "",
    val status: String = "PENDING",
    val createdAtMs: Long = 0L
)

data class AdminSubscriptionConfigRecord(
    val freeDailyMinutes: Int = 15,
    val freeModeEnabled: Boolean = true,
    val licensePriceText: String = "৳299 Monthly Pro",
    val websiteUrl: String = UserSecurityStore.DEFAULT_WEBSITE_URL,
    val bkashNumber: String = "",
    val bkashAccountType: String = "Personal",
    val bkashInstructions: String = UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS,
    val subscriptionPlans: List<SubscriptionPlanItem> = UserSecurityStore.DEFAULT_PLANS,
    val pcLinkRequiresPro: Boolean = true,
    val premiumLockedFeatures: List<String> = listOf("pc_link"),
    val customLinks: List<CustomLinkItem> = emptyList(),
    val serverShutdownEnabled: Boolean = false,
    val updatePopupEnabled: Boolean = false,
    val broadcastPopupTitle: String = "",
    val broadcastPopupMessage: String = "",
    val updateDownloadUrl: String = ""
)

data class AdminWebDashboardData(
    val subscriptionConfig: AdminSubscriptionConfigRecord = AdminSubscriptionConfigRecord(),
    val adminProfile: AdminProfilePayload = AdminProfilePayload(),
    val licenses: List<AdminLicenseRecord> = emptyList(),
    val deviceQuotas: List<AdminDeviceQuotaRecord> = emptyList(),
    val subscriptionRequests: List<AdminBkashRequestRecord> = emptyList()
)

data class AdminAiSettingsRecord(
    val groqKeySet: Boolean = false,
    val elevenLabsKeySet: Boolean = false,
    val sharedGeminiKeySet: Boolean = false,
    val sharedGeminiKeyEnabled: Boolean = false,
    val selectedGeminiModel: String = "gemini-2.5-flash",
    val rateLimitRpm: Int = 30,
    val dailyQuotaLimit: Int = 1500,
    val groqEnabled: Boolean = false,
    val selectedGroqModel: String = "llama-3.3-70b-versatile",
    val elevenLabsEnabled: Boolean = false,
    val selectedElevenLabsVoiceId: String = "",
    val selectedElevenLabsVoiceName: String = "",
    val selectedVoiceLanguage: String = "bn"
)

data class PcLinkNote(
    val id: String = "",
    val sender: String = "PHONE",
    val text: String = "",
    val url: String = "",
    val createdAtMs: Long = 0L
)

data class PcLinkStateSnapshot(
    val deviceId: String = "",
    val pairingCode: String = "",
    val deviceModel: String = "",
    val userName: String = "",
    val connectedPcLabel: String = "",
    val notes: List<PcLinkNote> = emptyList()
)

data class AdminPublishedSiteRecord(
    val siteId: String = "",
    val title: String = "",
    val liveUrl: String = "",
    val proxyUrl: String = "",
    val sizeBytes: Long = 0L,
    val updatedAtMs: Long = 0L
)

class SubscriptionCloudClient(
    private val securityStore: UserSecurityStore
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    private val _latestBroadcast = MutableStateFlow<ServerBroadcastSnapshot?>(null)
    val latestBroadcast: StateFlow<ServerBroadcastSnapshot?> = _latestBroadcast.asStateFlow()

    private fun deviceModelLabel(): String {
        val brand = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        return listOf(brand, model).filter { it.isNotBlank() }.distinctBy { it.lowercase() }.joinToString(" ")
            .ifBlank { "Android Device" }
    }

    private fun deviceTimezoneLabel(): String = runCatching {
        java.util.TimeZone.getDefault().id.orEmpty().trim()
    }.getOrDefault("")

    private fun deviceCountryLabel(): String = runCatching {
        val loc = java.util.Locale.getDefault()
        loc.displayCountry.orEmpty().trim().ifBlank { loc.country.orEmpty().trim() }
    }.getOrDefault("")

    private fun parseCustomLinks(arr: JSONArray?): List<CustomLinkItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val label = obj.optString("label").trim()
                val safeUrl = BroadcastLinkUtils.normalizeWebsiteUrl(obj.optString("url"))
                if (label.isNotEmpty() && safeUrl.isNotEmpty()) {
                    add(CustomLinkItem(label = label, url = safeUrl))
                }
            }
        }
    }

    private fun parseStringList(arr: JSONArray?, fallback: List<String> = emptyList()): List<String> {
        if (arr == null) return fallback
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim()
                if (v.isNotEmpty() && !contains(v)) add(v)
            }
        }
    }

    private fun parsePlans(arr: JSONArray?): List<SubscriptionPlanItem> {
        if (arr == null) return UserSecurityStore.DEFAULT_PLANS
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                val price = o.optInt("priceBdt", 0)
                val days = o.optInt("durationDays", 30).coerceIn(1, 3650)
                if (name.isNotEmpty() && price > 0) {
                    add(
                        SubscriptionPlanItem(
                            id = o.optString("id").ifBlank { "plan_$i" },
                            name = name,
                            priceBdt = price,
                            durationDays = days
                        )
                    )
                }
            }
        }
        return parsed.ifEmpty { UserSecurityStore.DEFAULT_PLANS }
    }

    private fun parsePendingRequest(obj: JSONObject?): BkashPendingRequestSnapshot? {
        if (obj == null) return null
        val trx = obj.optString("trxId").trim()
        if (trx.isBlank()) return null
        return BkashPendingRequestSnapshot(
            requestId = obj.optString("requestId"),
            planName = obj.optString("planName"),
            amountBdt = obj.optInt("amountBdt", 0),
            durationDays = obj.optInt("durationDays", 30),
            senderNumber = obj.optString("senderNumber"),
            trxId = trx,
            status = obj.optString("status", "PENDING"),
            createdAtMs = obj.optLong("createdAtMs", 0L)
        )
    }

    private fun parsePcLinkState(json: JSONObject): PcLinkStateSnapshot {
        val notesArr = json.optJSONArray("notes")
        val notes = buildList {
            if (notesArr != null) {
                for (i in 0 until notesArr.length()) {
                    val obj = notesArr.optJSONObject(i) ?: continue
                    add(
                        PcLinkNote(
                            id = obj.optString("id"),
                            sender = obj.optString("sender", "PHONE"),
                            text = obj.optString("text"),
                            url = obj.optString("url"),
                            createdAtMs = obj.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }
        }
        return PcLinkStateSnapshot(
            deviceId = json.optString("deviceId"),
            pairingCode = json.optString("pairingCode"),
            deviceModel = json.optString("deviceModel", "Android Phone"),
            userName = json.optString("userName", "Brsti User"),
            connectedPcLabel = json.optString("connectedPcLabel"),
            notes = notes
        )
    }

    suspend fun registerUserOnServer(
        deviceId: String,
        userName: String,
        hasGeminiKey: Boolean
    ): Result<SubscriptionStateSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val payload = JSONObject()
                .put("deviceId", deviceId)
                .put("userName", userName)
                .put("deviceModel", deviceModelLabel())
                .put("androidVersion", "Android ${Build.VERSION.RELEASE ?: ""}")
                .put("timezone", deviceTimezoneLabel())
                .put("country", deviceCountryLabel())
                .put("hasGeminiKey", hasGeminiKey)
                .toString()
            val req = Request.Builder()
                .url("$base/app/register-user")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = JSONObject(raw)
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Registration failed (${res.code})"))
                }
                val current = securityStore.fullState.value.subscription
                securityStore.updateSubscriptionFromServer(
                    isPro = current.isPro || json.optBoolean("isAdminAccount", false),
                    planName = if (json.optBoolean("isAdminAccount", false)) "Brsti Ai Admin" else current.planName,
                    licenseMasked = current.licenseMasked,
                    freeModeEnabled = current.freeModeEnabled,
                    freeDailyMinutes = current.freeDailyMinutes,
                    usedSecondsToday = current.usedSecondsToday,
                    dateKey = current.dateKey,
                    licensePriceText = current.licensePriceText,
                    websiteUrl = current.websiteUrl,
                    pcLinkRequiresPro = current.pcLinkRequiresPro,
                    customLinks = current.customLinks,
                    isAdminAccount = json.optBoolean("isAdminAccount", current.isAdminAccount),
                    isDeviceBanned = json.optBoolean("isBanned", current.isDeviceBanned)
                )
            }
            syncSubscriptionStatus(deviceId = deviceId, userName = userName, hasGeminiKey = hasGeminiKey).getOrElse {
                securityStore.fullState.value.subscription
            }
        }
    }

    suspend fun syncSubscriptionStatus(
        deviceId: String,
        userName: String,
        hasGeminiKey: Boolean = false
    ): Result<SubscriptionStateSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val url = "$base/app/subscription-status" +
                "?deviceId=${URLEncoder.encode(deviceId, "UTF-8")}" +
                "&userName=${URLEncoder.encode(userName, "UTF-8")}" +
                "&deviceModel=${URLEncoder.encode(deviceModelLabel(), "UTF-8")}" +
                "&androidVersion=${URLEncoder.encode("Android ${Build.VERSION.RELEASE ?: ""}", "UTF-8")}" +
                "&timezone=${URLEncoder.encode(deviceTimezoneLabel(), "UTF-8")}" +
                "&country=${URLEncoder.encode(deviceCountryLabel(), "UTF-8")}" +
                "&hasGeminiKey=$hasGeminiKey"

            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = JSONObject(raw)
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Status sync failed (${res.code})"))
                }
                val isPro = json.optBoolean("isPro", false)
                val isAdminAccount = json.optBoolean("isAdminAccount", false)
                val isBanned = json.optBoolean("isBanned", false)
                val planName = json.optString("planName", if (isAdminAccount) "Brsti Ai Admin" else if (isPro) "Brsti Ai Pro" else "Free Mode")
                val licenseMasked = json.optString("licenseMasked", "")
                val freeModeEnabled = json.optBoolean("freeModeEnabled", true)
                val freeDailyMinutes = json.optInt("freeDailyMinutes", 15).coerceIn(1, 1440)
                val usedSecondsToday = json.optInt("usedSecondsToday", 0).coerceAtLeast(0)
                val dateKey = json.optString("dateKey", UserSecurityStore.currentDateKey())
                val licensePriceText = json.optString("licensePriceText", "৳299 Monthly Pro")
                val websiteUrl = if (json.has("websiteUrl")) {
                    json.optString("websiteUrl", "").trim()
                } else {
                    UserSecurityStore.DEFAULT_WEBSITE_URL
                }
                val bkashNumber = json.optString("bkashNumber", "").trim()
                val bkashAccountType = json.optString("bkashAccountType", "Personal").ifBlank { "Personal" }
                val bkashInstructions = json.optString("bkashInstructions", UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS)
                    .ifBlank { UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS }
                val plans = parsePlans(json.optJSONArray("subscriptionPlans"))
                val pendingReq = parsePendingRequest(json.optJSONObject("pendingRequest"))
                val expiresAtMs = json.optLong("subscriptionExpiresAtMs", 0L)
                val pcLinkRequiresPro = json.optBoolean("pcLinkRequiresPro", true)
                val lockedList = parseStringList(
                    json.optJSONArray("premiumLockedFeatures"),
                    fallback = if (pcLinkRequiresPro) listOf("pc_link") else emptyList()
                )
                val customLinks = parseCustomLinks(json.optJSONArray("customLinks"))

                _latestBroadcast.value = ServerBroadcastSnapshot(
                    serverShutdownEnabled = json.optBoolean("serverShutdownEnabled", false),
                    updatePopupEnabled = json.optBoolean("updatePopupEnabled", false),
                    broadcastPopupTitle = json.optString("broadcastPopupTitle", ""),
                    broadcastPopupMessage = json.optString("broadcastPopupMessage", ""),
                    updateDownloadUrl = json.optString("updateDownloadUrl", "")
                )

                securityStore.updateSubscriptionFromServer(
                    isPro = isPro,
                    planName = planName,
                    licenseMasked = licenseMasked,
                    subscriptionExpiresAtMs = expiresAtMs,
                    freeModeEnabled = freeModeEnabled,
                    freeDailyMinutes = freeDailyMinutes,
                    usedSecondsToday = usedSecondsToday,
                    dateKey = dateKey,
                    licensePriceText = licensePriceText,
                    websiteUrl = websiteUrl,
                    bkashNumber = bkashNumber,
                    bkashAccountType = bkashAccountType,
                    bkashInstructions = bkashInstructions,
                    subscriptionPlans = plans,
                    pendingBkashRequest = pendingReq,
                    clearPendingBkashRequest = pendingReq == null && json.has("pendingRequest"),
                    pcLinkRequiresPro = pcLinkRequiresPro || lockedList.contains("pc_link"),
                    customLinks = customLinks,
                    isAdminAccount = isAdminAccount,
                    isDeviceBanned = isBanned,
                    premiumLockedFeatures = lockedList.toSet()
                )
                securityStore.fullState.value.subscription
            }
        }
    }

    suspend fun submitBkashRequest(
        deviceId: String,
        userName: String,
        plan: SubscriptionPlanItem,
        senderNumber: String,
        trxId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanPhone = senderNumber.trim().replace(Regex("[^0-9+]"), "")
        val cleanTrx = trxId.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (cleanPhone.length < 10 || cleanTrx.length < 5) {
            return@withContext Result.failure(IllegalArgumentException("সঠিক bKash নম্বর এবং Transaction ID (TrxID) দিন।"))
        }
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val payload = JSONObject()
                .put("deviceId", deviceId)
                .put("userName", userName.trim().ifBlank { "Brsti User" })
                .put("deviceModel", deviceModelLabel())
                .put("timezone", deviceTimezoneLabel())
                .put("country", deviceCountryLabel())
                .put("planId", plan.id)
                .put("planName", plan.name)
                .put("amountBdt", plan.priceBdt)
                .put("durationDays", plan.durationDays)
                .put("senderNumber", cleanPhone)
                .put("trxId", cleanTrx)
                .toString()

            val req = Request.Builder()
                .url("$base/app/submit-bkash-request")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = JSONObject(raw)
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "পেমেন্ট রিকোয়েস্ট পাঠানো যায়নি (${res.code})"))
                }
                val pending = parsePendingRequest(json.optJSONObject("request")) ?: BkashPendingRequestSnapshot(
                    planName = plan.name,
                    amountBdt = plan.priceBdt,
                    durationDays = plan.durationDays,
                    senderNumber = cleanPhone,
                    trxId = cleanTrx,
                    status = "PENDING",
                    createdAtMs = System.currentTimeMillis()
                )
                securityStore.savePendingBkashRequest(pending)
                json.optString("message", "আপনার bKash পেমেন্ট রিকোয়েস্ট জমা হয়েছে (PENDING)। অ্যাডমিন যাচাই করে Pro চালু করবেন।")
            }
        }
    }

    suspend fun reportUsageSeconds(
        deviceId: String,
        userName: String,
        addSeconds: Int
    ): Result<SubscriptionStateSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val payload = JSONObject()
                .put("deviceId", deviceId)
                .put("addSeconds", addSeconds.coerceIn(0, 60))
                .put("userName", userName)
                .put("deviceModel", deviceModelLabel())
                .put("timezone", deviceTimezoneLabel())
                .put("country", deviceCountryLabel())
                .toString()

            val req = Request.Builder()
                .url("$base/app/usage-heartbeat")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = JSONObject(raw)
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Heartbeat failed (${res.code})"))
                }
                val current = securityStore.fullState.value.subscription
                val isAdminAcc = json.optBoolean("isAdminAccount", current.isAdminAccount)
                securityStore.updateSubscriptionFromServer(
                    isPro = json.optBoolean("isPro", current.isPro),
                    planName = if (isAdminAcc) "Brsti Ai Admin" else current.planName,
                    licenseMasked = current.licenseMasked,
                    subscriptionExpiresAtMs = current.subscriptionExpiresAtMs,
                    freeModeEnabled = json.optBoolean("freeModeEnabled", current.freeModeEnabled),
                    freeDailyMinutes = json.optInt("freeDailyMinutes", current.freeDailyMinutes),
                    usedSecondsToday = json.optInt("usedSecondsToday", current.usedSecondsToday),
                    dateKey = UserSecurityStore.currentDateKey(),
                    licensePriceText = current.licensePriceText,
                    websiteUrl = current.websiteUrl,
                    pcLinkRequiresPro = current.pcLinkRequiresPro,
                    customLinks = current.customLinks,
                    isAdminAccount = isAdminAcc
                )
                securityStore.fullState.value.subscription
            }
        }
    }

    suspend fun activateLicense(
        licenseKey: String,
        deviceId: String,
        userName: String
    ): LicenseActivationOutcome = withContext(Dispatchers.IO) {
        val cleanKey = licenseKey.trim().uppercase()
        if (cleanKey.isBlank()) {
            return@withContext LicenseActivationOutcome(false, "License key likho (BRSTI-XXXX-XXXX-XXXX).")
        }
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val payload = JSONObject()
                .put("licenseKey", cleanKey)
                .put("deviceId", deviceId)
                .put("deviceModel", deviceModelLabel())
                .put("userName", userName)
                .toString()

            val req = Request.Builder()
                .url("$base/app/license/activate")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = JSONObject(raw)
                if (!res.isSuccessful) {
                    val err = json.optString("error", "Activation failed (${res.code})")
                    return@use LicenseActivationOutcome(false, err, isPro = false)
                }
                val current = securityStore.fullState.value.subscription
                securityStore.updateSubscriptionFromServer(
                    isPro = true,
                    planName = json.optString("planName", "Brsti Ai Pro"),
                    licenseMasked = json.optString("licenseMasked", cleanKey),
                    rawLicenseKey = cleanKey,
                    freeModeEnabled = current.freeModeEnabled,
                    freeDailyMinutes = current.freeDailyMinutes,
                    usedSecondsToday = current.usedSecondsToday,
                    dateKey = current.dateKey,
                    licensePriceText = current.licensePriceText,
                    websiteUrl = current.websiteUrl,
                    pcLinkRequiresPro = current.pcLinkRequiresPro,
                    customLinks = current.customLinks
                )
                LicenseActivationOutcome(
                    success = true,
                    message = json.optString("message", "Brsti Ai Pro active ho gaya!"),
                    isPro = true
                )
            }
        }.getOrElse { err ->
            LicenseActivationOutcome(
                success = false,
                message = err.localizedMessage ?: "Internet connection check koro."
            )
        }
    }

    // ---- Hidden Password-Protected Admin APIs (X-Admin-Token) ----

    suspend fun loginAdminWithPasscode(passcode: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject().put("passcode", passcode.trim()).toString()
            val req = Request.Builder()
                .url("$base/web-admin/login")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "ভুল অ্যাডমিন পাসওয়ার্ড।"))
                }
                json.optString("token").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Admin token পাওয়া যায়নি।")
            }
        }
    }

    suspend fun changeAdminPasscode(
        token: String,
        currentPasscode: String,
        newPasscode: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("currentPasscode", currentPasscode.trim())
                .put("newPasscode", newPasscode.trim())
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/change-passcode")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "পাসওয়ার্ড পরিবর্তন করা যায়নি।"))
                }
                json.optString("token").ifBlank { token }
            }
        }
    }

    suspend fun fetchAdminDashboard(token: String): Result<AdminWebDashboardData> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val req = Request.Builder()
                .url("$base/web-admin/dashboard")
                .addHeader("X-Admin-Token", token)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Admin dashboard লোড করা যায়নি।"))
                }
                val cfgObj = json.optJSONObject("subscriptionConfig") ?: JSONObject()
                val pcReq = cfgObj.optBoolean("pcLinkRequiresPro", true)
                val cfg = AdminSubscriptionConfigRecord(
                    freeDailyMinutes = cfgObj.optInt("freeDailyMinutes", 15),
                    freeModeEnabled = cfgObj.optBoolean("freeModeEnabled", true),
                    licensePriceText = cfgObj.optString("licensePriceText", "৳299 Monthly Pro"),
                    websiteUrl = if (cfgObj.has("websiteUrl")) {
                        cfgObj.optString("websiteUrl", "").trim()
                    } else {
                        UserSecurityStore.DEFAULT_WEBSITE_URL
                    },
                    bkashNumber = cfgObj.optString("bkashNumber", "").trim(),
                    bkashAccountType = cfgObj.optString("bkashAccountType", "Personal").ifBlank { "Personal" },
                    bkashInstructions = cfgObj.optString("bkashInstructions", UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS)
                        .ifBlank { UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS },
                    subscriptionPlans = parsePlans(cfgObj.optJSONArray("subscriptionPlans")),
                    pcLinkRequiresPro = pcReq,
                    premiumLockedFeatures = parseStringList(
                        cfgObj.optJSONArray("premiumLockedFeatures"),
                        fallback = if (pcReq) listOf("pc_link") else emptyList()
                    ),
                    customLinks = parseCustomLinks(cfgObj.optJSONArray("customLinks")),
                    serverShutdownEnabled = cfgObj.optBoolean("serverShutdownEnabled", false),
                    updatePopupEnabled = cfgObj.optBoolean("updatePopupEnabled", false),
                    broadcastPopupTitle = cfgObj.optString("broadcastPopupTitle", ""),
                    broadcastPopupMessage = cfgObj.optString("broadcastPopupMessage", ""),
                    updateDownloadUrl = cfgObj.optString("updateDownloadUrl", "")
                )

                val profObj = json.optJSONObject("adminProfile") ?: JSONObject()
                val prof = AdminProfilePayload(
                    adminName = profObj.optString("adminName"),
                    adminEmail = profObj.optString("adminEmail"),
                    adminDevice = profObj.optString("adminDevice"),
                    adminBio = profObj.optString("adminBio"),
                    creatorName = profObj.optString("creatorName"),
                    creatorBio = profObj.optString("creatorBio")
                )

                val licArr = json.optJSONArray("licenses")
                val licenses = buildList {
                    if (licArr != null) {
                        for (i in 0 until licArr.length()) {
                            val o = licArr.optJSONObject(i) ?: continue
                            add(
                                AdminLicenseRecord(
                                    licenseKey = o.optString("licenseKey"),
                                    status = o.optString("status", "ACTIVE"),
                                    planName = o.optString("planName", "Brsti Ai Pro"),
                                    boundDeviceId = o.optString("boundDeviceId"),
                                    boundDeviceModel = o.optString("boundDeviceModel")
                                )
                            )
                        }
                    }
                }

                val quotaArr = json.optJSONArray("deviceQuotas")
                val quotas = buildList {
                    if (quotaArr != null) {
                        for (i in 0 until quotaArr.length()) {
                            val o = quotaArr.optJSONObject(i) ?: continue
                            add(
                                AdminDeviceQuotaRecord(
                                    deviceId = o.optString("deviceId"),
                                    dateKey = o.optString("dateKey"),
                                    usedSecondsToday = o.optInt("usedSecondsToday", 0),
                                    userName = o.optString("userName", "Brsti User"),
                                    deviceModel = o.optString("deviceModel", "Android Device"),
                                    androidVersion = o.optString("androidVersion"),
                                    locationLabel = o.optString("locationLabel", o.optString("timezone", "")),
                                    timezone = o.optString("timezone"),
                                    isPro = o.optBoolean("isPro", false),
                                    giftedByAdmin = o.optBoolean("giftedByAdmin", false),
                                    planName = o.optString("planName"),
                                    subscriptionExpiresAtMs = o.optLong("subscriptionExpiresAtMs", 0L),
                                    isAdminAccount = o.optBoolean("isAdminAccount", false),
                                    isBanned = o.optBoolean("isBanned", false),
                                    hasGeminiKey = o.optBoolean("hasGeminiKey", false),
                                    lastSeenMs = o.optLong("lastSeenMs", o.optLong("updatedAtMs", 0L)),
                                    licenseKey = o.optString("licenseKey")
                                )
                            )
                        }
                    }
                }

                val reqArr = json.optJSONArray("subscriptionRequests")
                val requests = buildList {
                    if (reqArr != null) {
                        for (i in 0 until reqArr.length()) {
                            val o = reqArr.optJSONObject(i) ?: continue
                            add(
                                AdminBkashRequestRecord(
                                    requestId = o.optString("requestId"),
                                    deviceId = o.optString("deviceId"),
                                    userName = o.optString("userName", "Brsti User"),
                                    deviceModel = o.optString("deviceModel", "Android Device"),
                                    planId = o.optString("planId"),
                                    planName = o.optString("planName", "Monthly Pro"),
                                    amountBdt = o.optInt("amountBdt", 0),
                                    durationDays = o.optInt("durationDays", 30),
                                    senderNumber = o.optString("senderNumber"),
                                    trxId = o.optString("trxId"),
                                    status = o.optString("status", "PENDING"),
                                    createdAtMs = o.optLong("createdAtMs", 0L)
                                )
                            )
                        }
                    }
                }

                AdminWebDashboardData(
                    subscriptionConfig = cfg,
                    adminProfile = prof,
                    licenses = licenses,
                    deviceQuotas = quotas,
                    subscriptionRequests = requests
                )
            }
        }
    }

    suspend fun subscriptionRequestAction(
        token: String,
        requestId: String,
        action: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("requestId", requestId.trim())
                .put("action", action.trim().uppercase())
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/subscription-request-action")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "রিকোয়েস্ট আপডেট ব্যর্থ।"))
                }
                json.optString("status", action.uppercase())
            }
        }
    }

    suspend fun giftOrRevokeSubscription(
        token: String,
        deviceId: String,
        action: String,
        durationDays: Int,
        planName: String,
        userName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("deviceId", deviceId.trim())
                .put("action", action.trim().uppercase())
                .put("durationDays", durationDays)
                .put("planName", planName.trim())
                .put("userName", userName.trim())
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/gift-subscription")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "সাবস্ক্রিপশন আপডেট করা যায়নি।"))
                }
                json.optString("action", action.uppercase())
            }
        }
    }

    suspend fun saveWebAdminConfig(
        token: String,
        config: AdminSubscriptionConfigRecord
    ): Result<AdminSubscriptionConfigRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val linksArr = JSONArray().apply {
                config.customLinks.take(8).forEach { link ->
                    val safeUrl = BroadcastLinkUtils.normalizeWebsiteUrl(link.url)
                    if (link.label.isNotBlank() && safeUrl.isNotEmpty()) {
                        put(JSONObject().put("label", link.label.trim()).put("url", safeUrl))
                    }
                }
            }
            val plansArr = JSONArray().apply {
                config.subscriptionPlans.take(8).forEach { plan ->
                    if (plan.name.isNotBlank() && plan.priceBdt > 0) {
                        put(
                            JSONObject()
                                .put("id", plan.id.trim().ifBlank { "plan_${plan.durationDays}d" })
                                .put("name", plan.name.trim())
                                .put("priceBdt", plan.priceBdt)
                                .put("durationDays", plan.durationDays.coerceIn(1, 3650))
                        )
                    }
                }
            }
            val lockedArr = JSONArray().apply {
                config.premiumLockedFeatures.distinct().forEach { put(it) }
            }
            val effectivePcLocked = config.premiumLockedFeatures.contains("pc_link") || config.pcLinkRequiresPro
            val body = JSONObject()
                .put("freeDailyMinutes", config.freeDailyMinutes.coerceIn(1, 1440))
                .put("freeModeEnabled", config.freeModeEnabled)
                .put("pcLinkRequiresPro", effectivePcLocked)
                .put("premiumLockedFeatures", lockedArr)
                .put("licensePriceText", config.licensePriceText.trim())
                .put("websiteUrl", BroadcastLinkUtils.normalizeWebsiteUrl(config.websiteUrl))
                .put("bkashNumber", config.bkashNumber.trim())
                .put("bkashAccountType", config.bkashAccountType.trim().ifBlank { "Personal" })
                .put("bkashInstructions", config.bkashInstructions.trim())
                .put("subscriptionPlans", plansArr)
                .put("customLinks", linksArr)
                .put("serverShutdownEnabled", config.serverShutdownEnabled)
                .put("updatePopupEnabled", config.updatePopupEnabled)
                .put("broadcastPopupTitle", config.broadcastPopupTitle.trim())
                .put("broadcastPopupMessage", config.broadcastPopupMessage.trim())
                .put("updateDownloadUrl", BroadcastLinkUtils.normalizeWebsiteUrl(config.updateDownloadUrl))
                .toString()

            val req = Request.Builder()
                .url("$base/web-admin/config")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Settings save ব্যর্থ।"))
                }
                config.copy(pcLinkRequiresPro = effectivePcLocked)
            }
        }
    }

    suspend fun saveWebAdminProfile(
        token: String,
        profile: AdminProfilePayload
    ): Result<AdminProfilePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("adminName", profile.adminName.trim())
                .put("adminEmail", profile.adminEmail.trim())
                .put("adminDevice", profile.adminDevice.trim())
                .put("adminBio", profile.adminBio.trim())
                .put("creatorName", profile.creatorName.trim())
                .put("creatorBio", profile.creatorBio.trim())
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/admin-profile")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Admin profile সেভ হয়নি।"))
                }
                profile
            }
        }
    }

    suspend fun generateLicenses(
        token: String,
        count: Int,
        planName: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("count", count.coerceIn(1, 20))
                .put("planName", planName.trim().ifBlank { "Brsti Ai Pro Lifetime" })
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/licenses/generate")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "License তৈরি ব্যর্থ।"))
                }
                val arr = json.optJSONArray("created") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
        }
    }

    suspend fun licenseAction(
        token: String,
        licenseKey: String,
        action: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("licenseKey", licenseKey.trim())
                .put("action", action)
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/licenses/action")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "License action ব্যর্থ।"))
                }
            }
        }
    }

    suspend fun fetchAdminAiSettings(token: String): Result<AdminAiSettingsRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val req = Request.Builder()
                .url("$base/web-admin/ai-settings")
                .addHeader("X-Admin-Token", token)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "AI settings লোড হয়নি।"))
                }
                AdminAiSettingsRecord(
                    groqKeySet = json.optBoolean("groqKeySet", false),
                    elevenLabsKeySet = json.optBoolean("elevenLabsKeySet", false),
                    sharedGeminiKeySet = json.optBoolean("sharedGeminiKeySet", false),
                    sharedGeminiKeyEnabled = json.optBoolean("sharedGeminiKeyEnabled", false),
                    selectedGeminiModel = json.optString("selectedGeminiModel", "gemini-2.5-flash"),
                    rateLimitRpm = json.optInt("rateLimitRpm", 30),
                    dailyQuotaLimit = json.optInt("dailyQuotaLimit", 1500),
                    groqEnabled = json.optBoolean("groqEnabled", false),
                    selectedGroqModel = json.optString("selectedGroqModel", "llama-3.3-70b-versatile"),
                    elevenLabsEnabled = json.optBoolean("elevenLabsEnabled", false),
                    selectedElevenLabsVoiceId = json.optString("selectedElevenLabsVoiceId"),
                    selectedElevenLabsVoiceName = json.optString("selectedElevenLabsVoiceName"),
                    selectedVoiceLanguage = json.optString("selectedVoiceLanguage", "bn")
                )
            }
        }
    }

    suspend fun saveAdminAiSettings(
        token: String,
        payload: JSONObject
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val req = Request.Builder()
                .url("$base/web-admin/ai-settings")
                .addHeader("X-Admin-Token", token)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "AI settings save হয়নি।"))
                }
            }
        }
    }

    suspend fun toggleDeviceBan(
        token: String,
        deviceId: String,
        deviceModel: String,
        ban: Boolean,
        reason: String = "Banned by Admin"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("deviceId", deviceId)
                .put("deviceModel", deviceModel)
                .put("ban", ban)
                .put("reason", reason)
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/device-ban")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Device ban update ব্যর্থ।"))
                }
                json.optBoolean("banned", ban)
            }
        }
    }

    suspend fun toggleDeviceAdminRole(
        token: String,
        deviceId: String,
        makeAdmin: Boolean
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("deviceId", deviceId)
                .put("makeAdmin", makeAdmin)
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/device-role")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Admin role update ব্যর্থ।"))
                }
                json.optBoolean("isAdminAccount", makeAdmin)
            }
        }
    }

    // ---- PC <-> Phone Pairing & Relay APIs ----

    suspend fun pairPcLink(
        deviceId: String,
        userName: String,
        rotate: Boolean = false
    ): Result<PcLinkStateSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("deviceId", deviceId)
                .put("deviceModel", deviceModelLabel())
                .put("userName", userName)
                .put("rotate", rotate)
                .toString()
            val req = Request.Builder()
                .url("$base/pc-link/pair")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "PC pairing ব্যর্থ।"))
                }
                parsePcLinkState(json)
            }
        }
    }

    suspend fun fetchPcLinkState(deviceId: String): Result<PcLinkStateSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val req = Request.Builder()
                .url("$base/pc-link/state?deviceId=${URLEncoder.encode(deviceId, "UTF-8")}")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "PC state fetch ব্যর্থ।"))
                }
                parsePcLinkState(json)
            }
        }
    }

    suspend fun sendPcLinkNote(
        deviceId: String,
        text: String,
        url: String
    ): Result<PcLinkStateSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("deviceId", deviceId)
                .put("sender", "PHONE")
                .put("text", text.trim())
                .put("url", BroadcastLinkUtils.normalizeWebsiteUrl(url))
                .toString()
            val req = Request.Builder()
                .url("$base/pc-link/send")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "পাঠানো যায়নি।"))
                }
                parsePcLinkState(json)
            }
        }
    }

    suspend fun disconnectPcLink(deviceId: String): Result<PcLinkStateSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject().put("deviceId", deviceId).toString()
            val req = Request.Builder()
                .url("$base/pc-link/disconnect")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "Disconnect ব্যর্থ।"))
                }
                parsePcLinkState(json)
            }
        }
    }

    // ---- Admin-Only Live Google / Firebase Website Hosting ----

    suspend fun publishAdminWebsite(
        token: String,
        title: String,
        slug: String,
        html: String
    ): Result<AdminPublishedSiteRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject()
                .put("title", title.trim().ifBlank { "Brsti Ai Web Site" })
                .put("slug", slug.trim())
                .put("html", html.trim())
                .toString()
            val req = Request.Builder()
                .url("$base/web-admin/sites/publish")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "ওয়েবসাইট পাবলিশ ব্যর্থ।"))
                }
                val s = json.optJSONObject("site") ?: JSONObject()
                AdminPublishedSiteRecord(
                    siteId = s.optString("siteId"),
                    title = s.optString("title"),
                    liveUrl = s.optString("liveUrl"),
                    proxyUrl = s.optString("proxyUrl"),
                    sizeBytes = s.optLong("sizeBytes", 0L),
                    updatedAtMs = s.optLong("updatedAtMs", System.currentTimeMillis())
                )
            }
        }
    }

    suspend fun fetchAdminWebsites(token: String): Result<List<AdminPublishedSiteRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val req = Request.Builder()
                .url("$base/web-admin/sites")
                .addHeader("X-Admin-Token", token)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "হোস্ট করা সাইট লোড হয়নি।"))
                }
                val arr = json.optJSONArray("sites") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val s = arr.optJSONObject(i) ?: continue
                        add(
                            AdminPublishedSiteRecord(
                                siteId = s.optString("siteId"),
                                title = s.optString("title"),
                                liveUrl = s.optString("liveUrl"),
                                proxyUrl = s.optString("proxyUrl"),
                                sizeBytes = s.optLong("sizeBytes", 0L),
                                updatedAtMs = s.optLong("updatedAtMs", 0L)
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun deleteAdminWebsite(
        token: String,
        siteId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = securityStore.getBackendBaseUrl().trimEnd('/')
            val body = JSONObject().put("siteId", siteId.trim()).toString()
            val req = Request.Builder()
                .url("$base/web-admin/sites/delete")
                .addHeader("X-Admin-Token", token)
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val json = JSONObject(res.body?.string().orEmpty())
                if (!res.isSuccessful) {
                    throw IllegalStateException(json.optString("error", "সাইট ডিলিট ব্যর্থ।"))
                }
            }
        }
    }
}
