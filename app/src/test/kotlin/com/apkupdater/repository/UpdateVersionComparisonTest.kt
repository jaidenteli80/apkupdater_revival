package com.apkupdater.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionComparisonTest {

    @Test
    fun versionCodeIsAuthoritativeWhenBothSourcesProvideIt() {
        assertTrue(isNewerUpdate(11, "1.1", 10, "9.9"))
        assertFalse(isNewerUpdate(10, "9.9", 11, "1.1"))
        assertFalse(isNewerUpdate(10, "2.0", 10, "1.0"))
    }

    @Test
    fun versionNameIsUsedWhenEitherVersionCodeIsUnknown() {
        assertTrue(isNewerUpdate(0, "v2.0.0", 10, "1.9.9"))
        assertFalse(isNewerUpdate(10, "1.9.9", 0, "v2.0.0"))
    }

    @Test
    fun malformedVersionNamesDoNotCrashUpdateAggregation() {
        assertFalse(isNewerUpdate(0, "?", 0, "1.0.0"))
    }
}
