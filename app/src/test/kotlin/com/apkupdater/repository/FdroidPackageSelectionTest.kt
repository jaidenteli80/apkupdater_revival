package com.apkupdater.repository

import com.apkupdater.data.fdroid.FdroidPackage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FdroidPackageSelectionTest {

    @Test
    fun selectsHighestCompatibleNewerPackage() {
        val selected = selectLatestCompatiblePackage(
            packages = listOf(
                apk(versionCode = 13, minSdk = 24, nativeCode = listOf("arm64-v8a")),
                apk(versionCode = 18, minSdk = 35, nativeCode = listOf("arm64-v8a")),
                apk(versionCode = 19, minSdk = 24, nativeCode = listOf("x86_64")),
                apk(versionCode = 12, minSdk = 24, nativeCode = emptyList()),
            ),
            sdk = 34,
            supportedAbis = setOf("arm64-v8a"),
            installedVersionCode = 11,
            ignoreAlpha = false,
            ignoreBeta = false
        )

        assertEquals(13L, selected?.versionCode)
    }

    @Test
    fun skipsIgnoredPrereleasesAndInstalledVersions() {
        val selected = selectLatestCompatiblePackage(
            packages = listOf(
                apk(versionCode = 10, versionName = "1.0"),
                apk(versionCode = 12, versionName = "2.0-beta"),
                apk(versionCode = 11, versionName = "1.1")
            ),
            sdk = 34,
            supportedAbis = setOf("arm64-v8a"),
            installedVersionCode = 10,
            ignoreAlpha = true,
            ignoreBeta = true
        )

        assertEquals(11L, selected?.versionCode)
    }

    @Test
    fun returnsNullWhenNoPackageIsCompatibleAndNewer() {
        val selected = selectLatestCompatiblePackage(
            packages = listOf(
                apk(versionCode = 10, minSdk = 24),
                apk(versionCode = 12, minSdk = 35),
                apk(versionCode = 13, nativeCode = listOf("x86_64"))
            ),
            sdk = 34,
            supportedAbis = setOf("arm64-v8a"),
            installedVersionCode = 10,
            ignoreAlpha = false,
            ignoreBeta = false
        )

        assertNull(selected)
    }

    private fun apk(
        versionCode: Long,
        versionName: String = versionCode.toString(),
        minSdk: Int = 24,
        nativeCode: List<String> = emptyList()
    ) = FdroidPackage(
        apkName = "$versionCode.apk",
        versionCode = versionCode,
        versionName = versionName,
        minSdkVersion = minSdk,
        nativecode = nativeCode
    )
}
