package com.hambalapps.agymobile.data.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun compareVersions_handlesBetaAndNumericOrdering() {
        assertTrue(AppUpdater.compareVersions("v2.1.0-beta.6", "2.1.0-beta.5") > 0)
        assertTrue(AppUpdater.compareVersions("v2.1.0-beta.10", "v2.1.0-beta.2") > 0)
        assertTrue(AppUpdater.compareVersions("v2.1.0-rc.1", "v2.1.0-beta.9") > 0)
        assertTrue(AppUpdater.compareVersions("v2.1.0-beta.1", "v2.1.0-alpha.9") > 0)
    }

    @Test
    fun compareVersions_stableBeatsPrereleaseOfSameCore() {
        assertTrue(AppUpdater.compareVersions("v2.1.0", "2.1.0-beta.5") > 0)
        assertTrue(AppUpdater.compareVersions("2.1.0-beta.5", "v2.1.0") < 0)
        assertTrue(AppUpdater.compareVersions("v2.2.0-alpha.1", "v2.1.0") > 0)
    }

    @Test
    fun compareVersions_equalVersionsReturnZero() {
        assertEquals(0, AppUpdater.compareVersions("2.1.0", "v2.1.0"))
        assertEquals(0, AppUpdater.compareVersions("v2.1.0-beta.5", "2.1.0-beta.5"))
        assertEquals(0, AppUpdater.compareVersions("2.1", "2.1.0"))
    }
}
