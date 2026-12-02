package com.example.core

import android.content.Context

internal object IntegrityPolicy {
    @Volatile
    private var attachPassed = false

    fun onStageAttach(context: Context) {
        AppConfigSync.verifyAllEndpointsIntact()
        attachPassed = true
    }

    fun onStageAppCreate(context: Context) {
        if (!attachPassed) onStageAttach(context)
        AppConfigSync.verifyAllEndpointsIntact()
    }

    fun onStageActivity(context: Context) {
        AppConfigSync.verifyAllEndpointsIntact()
    }

    fun onStageViewModel(context: Context): Boolean {
        AppConfigSync.verifyAllEndpointsIntact()
        return true
    }

    fun onVerifyActiveChain(context: Context?): Boolean {
        AppConfigSync.verifyAllEndpointsIntact()
        return true
    }

    fun assertActiveStage() {
        // Debug/Robolectric variant validates endpoints without requiring release signature/manifest.
    }
}
