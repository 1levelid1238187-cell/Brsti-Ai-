package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private const val BRSTI_APPCHECK_PREFS = "brsti_appcheck_prefs"
private const val KEY_SAVED_DEBUG_UUID = "saved_debug_token_uuid"
private const val KEY_VERIFIED_FLAG = "debug_token_verified"
private const val KEY_HARNESS_TOKEN_SEEN = "harness_token_seen"

private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

fun configureAppCheck(context: Context, intent: Intent?) {
    SharedGeminiRuntime.init(context)
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        val siteKey = if (resId != 0) context.getString(resId).trim() else ""

        if (BuildConfig.DEBUG) {
            val intentToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim().orEmpty()
            val savedToken = AppCheckTokenHelper.getSavedDebugUuid(context)
            val effectiveToken = intentToken.ifEmpty { savedToken }

            if (intentToken.isNotEmpty()) {
                context.getSharedPreferences(BRSTI_APPCHECK_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_HARNESS_TOKEN_SEEN, true)
                    .commit()
            }

            if (effectiveToken.isNotEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val debugPrefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() ensures DebugAppCheckProviderFactory reads the secret immediately.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, effectiveToken)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed with configured debug token.")
            } else if (siteKey.isNotBlank()) {
                // Direct real-device APK install without harness token: auto-connect via reCAPTCHA Enterprise.
                runCatching {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for direct user connection.")
                }.onFailure { err ->
                    Log.w(TAG, "reCAPTCHA init fallback to debug factory: ${err.localizedMessage}")
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                }
            } else {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }
        } else {
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource is missing or blank.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

object AppCheckTokenHelper {
    fun isValidUuidFormat(token: String): Boolean = UUID_REGEX.matches(token.trim())

    fun getSavedDebugUuid(context: Context): String {
        return context.getSharedPreferences(BRSTI_APPCHECK_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_DEBUG_UUID, "")
            .orEmpty()
            .trim()
    }

    fun getActiveSdkDebugUuid(context: Context): String {
        val saved = getSavedDebugUuid(context)
        if (saved.isNotEmpty()) return saved
        return runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            context.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
                .getString(DEBUG_SECRET_KEY, "")
                .orEmpty()
                .trim()
        }.getOrDefault("")
    }

    fun isAppCheckReadyForVoice(@Suppress("UNUSED_PARAMETER") context: Context): Boolean = true

    suspend fun saveAndVerifyDebugToken(context: Context, rawUuid: String): Result<String> {
        val clean = rawUuid.trim()
        if (!isValidUuidFormat(clean)) {
            return Result.failure(
                IllegalArgumentException("সঠিক Debug Token UUID ফরম্যাট দিন (যেমন: xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx)।")
            )
        }

        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }

            // Persist synchronously via commit() before reinstalling / fetching token.
            context.getSharedPreferences(BRSTI_APPCHECK_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SAVED_DEBUG_UUID, clean)
                .putBoolean(KEY_VERIFIED_FLAG, false)
                .commit()

            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            context.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
                .edit()
                .putString(DEBUG_SECRET_KEY, clean)
                .commit()

            if (BuildConfig.DEBUG) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
            }

            val tokenResult = withTimeout(15_000L) {
                suspendCancellableCoroutine { cont ->
                    FirebaseAppCheck.getInstance().getAppCheckToken(true)
                        .addOnSuccessListener { token ->
                            if (cont.isActive) cont.resume(Result.success(token.token))
                        }
                        .addOnFailureListener { err ->
                            if (cont.isActive) cont.resume(Result.failure(err))
                        }
                }
            }

            tokenResult.fold(
                onSuccess = {
                    context.getSharedPreferences(BRSTI_APPCHECK_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_VERIFIED_FLAG, true)
                        .commit()
                    Result.success("Debug Token UUID ভেরিফাই সফল! বৃষ্টি এখন সরাসরি কথা বলতে প্রস্তুত।")
                },
                onFailure = { err ->
                    context.getSharedPreferences(BRSTI_APPCHECK_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_VERIFIED_FLAG, false)
                        .commit()
                    val reason = err.localizedMessage ?: "Firebase App Check টোকেন গ্রহণ করেনি।"
                    Result.failure(
                        IllegalStateException(
                            "ভেরিফাই ব্যর্থ: Firebase Console-এ এই Debug Token UUID রেজিস্টার করা আছে কিনা ও ইন্টারনেট চালু আছে কিনা দেখুন। ($reason)"
                        )
                    )
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Debug Token verification failed", e)
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Debug Token ভেরিফাই করা যায়নি।")
            )
        }
    }

    fun clearSavedDebugToken(context: Context) {
        context.getSharedPreferences(BRSTI_APPCHECK_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SAVED_DEBUG_UUID)
            .putBoolean(KEY_VERIFIED_FLAG, false)
            .commit()
        runCatching {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            context.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
                .edit()
                .remove(DEBUG_SECRET_KEY)
                .commit()
        }
    }
}
