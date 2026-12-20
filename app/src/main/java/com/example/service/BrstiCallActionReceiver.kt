package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles high-priority Call Guardian notification actions ("আমি কথা বলব" and "কল কেটে দিন").
 */
class BrstiCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        when (intent.action) {
            ACTION_LET_BRSTI_HANDLE_CALL -> CallGuardianCoordinator.letBrstiHandleCall(context.applicationContext)
            ACTION_ANSWER_CALL_MANUALLY -> CallGuardianCoordinator.answerCallManually(context.applicationContext)
            ACTION_ACCEPT_FORWARDED_CALL -> CallGuardianCoordinator.acceptForwardedCall(context.applicationContext)
            ACTION_HANGUP_SCREENED_CALL -> CallGuardianCoordinator.hangUpOrDeclineActiveCall(context.applicationContext)
        }
    }
}
