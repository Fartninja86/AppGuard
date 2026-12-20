package com.example

import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.RawInstalledApp
import com.example.data.model.RiskLevel
import com.example.data.scanner.CompatibilityEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class CompatibilityEvaluatorTest {

    private val now = 1_760_000_000_000L

    private fun sampleApp(
        targetSdk: Int = 36,
        daysAgo: Int = 10,
        installer: String? = "com.android.vending",
        versionCode: Long = 100L,
        permissions: List<String> = emptyList(),
    ) = RawInstalledApp(
        packageName = "com.sample.app",
        appName = "Sample App",
        versionName = "2.0.0",
        versionCode = versionCode,
        targetSdk = targetSdk,
        minSdk = 24,
        compileSdk = targetSdk,
        firstInstallTime = now - TimeUnit.DAYS.toMillis(300),
        lastUpdateTime = now - TimeUnit.DAYS.toMillis(daysAgo.toLong()),
        isSystemApp = false,
        isUpdatedSystemApp = false,
        isLaunchable = true,
        installerPackageName = installer,
        apkSizeBytes = 24L * 1024L * 1024L,
        splitCount = 2,
        hasNativeLibs = true,
        requestedPermissions = permissions,
        categoryLabel = "Utility",
    )

    @Test
    fun `modern recently updated store app scores stable`() {
        val result = CompatibilityEvaluator.evaluate(
            raw = sampleApp(targetSdk = 36, daysAgo = 7),
            deviceSdk = 36,
            stalenessThresholdDays = 180,
            incidents = emptyList(),
            isMuted = false,
            nowMillis = now,
        )
        assertEquals(100, result.healthScore)
        assertEquals(RiskLevel.STABLE, result.riskLevel)
        assertTrue(result.isStoreVerified)
    }

    @Test
    fun `outdated target sdk and long staleness trigger critical alert`() {
        val result = CompatibilityEvaluator.evaluate(
            raw = sampleApp(
                targetSdk = 29,
                daysAgo = 420,
                installer = null,
                permissions = listOf("android.permission.READ_EXTERNAL_STORAGE"),
            ),
            deviceSdk = 36,
            stalenessThresholdDays = 180,
            incidents = emptyList(),
            isMuted = false,
            nowMillis = now,
        )
        assertEquals(RiskLevel.CRITICAL, result.riskLevel)
        assertTrue(result.healthScore < 55)
        assertFalse(result.isStoreVerified)
        assertTrue(result.flaggedPermissions.isNotEmpty())
    }

    @Test
    fun `active critical incident on current version forces critical risk`() {
        val incident = StabilityIncidentEntity(
            id = 1,
            packageName = "com.sample.app",
            appName = "Sample App",
            versionNameAtLog = "2.0.0",
            versionCodeAtLog = 100L,
            symptomType = "CRASH",
            severity = "CRITICAL",
            note = "Crashes on launch",
            createdAt = now - 10_000L,
            isResolved = false,
        )
        val result = CompatibilityEvaluator.evaluate(
            raw = sampleApp(targetSdk = 36, daysAgo = 5, versionCode = 100L),
            deviceSdk = 36,
            stalenessThresholdDays = 180,
            incidents = listOf(incident),
            isMuted = false,
            nowMillis = now,
        )
        assertEquals(RiskLevel.CRITICAL, result.riskLevel)
        assertEquals(1, result.currentVersionIncidentCount)
        assertFalse(result.updatedSinceLastIssue)
    }

    @Test
    fun `incident on older version marks updated since last issue`() {
        val olderIncident = StabilityIncidentEntity(
            id = 2,
            packageName = "com.sample.app",
            appName = "Sample App",
            versionNameAtLog = "1.9.0",
            versionCodeAtLog = 90L,
            symptomType = "FREEZE_ANR",
            severity = "CRITICAL",
            note = "Froze on sync",
            createdAt = now - TimeUnit.DAYS.toMillis(20),
            isResolved = false,
        )
        val result = CompatibilityEvaluator.evaluate(
            raw = sampleApp(targetSdk = 36, daysAgo = 3, versionCode = 100L),
            deviceSdk = 36,
            stalenessThresholdDays = 180,
            incidents = listOf(olderIncident),
            isMuted = false,
            nowMillis = now,
        )
        assertEquals(RiskLevel.STABLE, result.riskLevel)
        assertEquals(0, result.currentVersionIncidentCount)
        assertTrue(result.updatedSinceLastIssue)
    }

    @Test
    fun `locked older os flags app at minimum sdk limit`() {
        val raw = sampleApp(targetSdk = 33, daysAgo = 14).copy(minSdk = 28)
        val result = CompatibilityEvaluator.evaluate(
            raw = raw,
            deviceSdk = 28,
            stalenessThresholdDays = 180,
            incidents = emptyList(),
            isMuted = false,
            isLiteProfile = false,
            nowMillis = now,
        )
        assertTrue(result.isAtMinSdkLimit)
        assertTrue(result.reasonTags.contains("OS update limit"))
    }

    @Test
    fun `android go lite profile flags oversized apps`() {
        val heavyApp = sampleApp(targetSdk = 31, daysAgo = 10).copy(
            apkSizeBytes = 165L * 1024L * 1024L,
        )
        val result = CompatibilityEvaluator.evaluate(
            raw = heavyApp,
            deviceSdk = 31,
            stalenessThresholdDays = 180,
            incidents = emptyList(),
            isMuted = false,
            isLiteProfile = true,
            nowMillis = now,
        )
        assertTrue(result.isHeavyForLowRam)
        assertTrue(result.reasonTags.contains("Heavy for Lite/Go"))
    }
}
