package com.minimallauncher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityEvent

/** Exists only to turn the screen off. It listens to no events and cannot read the screen. */
class LockService : AccessibilityService() {
    override fun onServiceConnected() { running = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onUnbind(intent: Intent?): Boolean {
        running = null
        return super.onUnbind(intent)
    }

    companion object {
        private var running: LockService? = null
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

        /** False when the person has not switched the service on yet. */
        fun lock(): Boolean =
            supported && running?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true
    }
}
