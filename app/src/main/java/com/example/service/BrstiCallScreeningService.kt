package com.example.service

import android.telecom.Call
import android.telecom.CallScreeningService

class BrstiCallScreeningService : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        CallGuardianCoordinator.onTelecomCallScreening(this, callDetails)
    }
}
