package com.hambalapps.agymobile

import android.app.Activity
import android.os.Build
import android.os.Bundle

/**
 * Invisible zero-history trampoline launched by `ArtemisQuickSettingsTileService`
 * so the Android notification shade collapses cleanly without bringing `MainActivity` forward.
 */
class QuickActionCollapseActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        finish()
    }
}
