package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

/**
 * Fallback telephony state listener so carrier calls trigger Call Guardian even when the user
 * has not yet set BRSTI AI as Android's default Call Screening Role app, and cleanly reset on IDLE.
 */
class BrstiPhoneStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                @Suppress("DEPRECATION")
                val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                CallGuardianCoordinator.onPhoneStateRinging(context.applicationContext, incomingNumber)
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                CallGuardianCoordinator.onCarrierCallEnded(context.applicationContext)
            }
        }
    }
}
