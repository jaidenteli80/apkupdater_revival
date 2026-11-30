package com.apkupdater.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseChannelFilterTest {

    @Test
    fun ignorePreReleaseFiltersCommonChannelsButKeepsStableVersions() {
        val ignoredChannels = listOf(
            "2.0.0-alpha1",
            "2.0.0-beta.2",
            "2.0.0-rc1",
            "2.0.0-preview",
            "2.0.0-dev",
            "2.0.0-nightly",
        )

        ignoredChannels.forEach { version ->
            assertTrue(
                version,
                isIgnoredRelease(
                    version = version,
                    ignorePreRelease = true,
                    ignoreAlpha = false,
                    ignoreBeta = false,
                ),
            )
        }

        assertFalse(
            isIgnoredRelease(
                version = "2.0.0",
                ignorePreRelease = true,
                ignoreAlpha = false,
                ignoreBeta = false,
            ),
        )
        assertFalse(
            isIgnoredRelease(
                version = "com.example.alphabeta",
                ignorePreRelease = true,
                ignoreAlpha = false,
                ignoreBeta = false,
            ),
        )
    }

    @Test
    fun alphaAndBetaCanBeFilteredIndependently() {
        assertTrue(
            isIgnoredRelease(
                version = "2.0.0-alpha3",
                ignorePreRelease = false,
                ignoreAlpha = true,
                ignoreBeta = false,
            ),
        )
        assertTrue(
            isIgnoredRelease(
                version = "2.0.0-beta.1",
                ignorePreRelease = false,
                ignoreAlpha = false,
                ignoreBeta = true,
            ),
        )
        assertFalse(
            isIgnoredRelease(
                version = "2.0.0-rc.1",
                ignorePreRelease = false,
                ignoreAlpha = true,
                ignoreBeta = true,
            ),
        )
    }

    @Test
    fun explicitPrereleaseFlagIsRespectedWithoutVersionMarker() {
        assertTrue(
            isIgnoredRelease(
                version = "2.0.0",
                ignorePreRelease = true,
                ignoreAlpha = false,
                ignoreBeta = false,
                isPreRelease = true,
            ),
        )
    }
}
