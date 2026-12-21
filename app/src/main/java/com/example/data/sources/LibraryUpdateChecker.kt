package com.example.data.sources

import com.example.data.model.AppDiagnostic
import com.example.data.model.LibraryCheckSummary
import com.example.data.model.LibraryUpdateCandidate
import com.example.data.model.RiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object LibraryUpdateChecker {

    private val playVersionRegex = Regex(
        """\[\[\["([0-9]+(?:\.[0-9A-Za-z_+-]+){1,4})"\]\]\]""",
    )

    suspend fun checkLibraryUpdates(apps: List<AppDiagnostic>): LibraryCheckSummary = withContext(Dispatchers.IO) {
        val playLibraryApps = apps.filter { it.installerPackageName == "com.android.vending" }
        // Prioritize Play-library apps that are Critical/Watch/stale, plus open-source/user apps
        val targets = apps
            .filter { !it.isMuted }
            .sortedWith(
                compareBy<AppDiagnostic> { it.installerPackageName != "com.android.vending" }
                    .thenBy { it.riskLevel.sortRank }
                    .thenByDescending { it.daysSinceUpdate },
            )
            .take(10)

        if (targets.isEmpty()) {
            return@withContext LibraryCheckSummary(
                playLibraryCount = playLibraryApps.size,
                totalCheckedCount = 0,
                isChecking = false,
                lastCheckedAt = System.currentTimeMillis(),
                candidates = emptyList(),
            )
        }

        val semaphore = Semaphore(4)
        val now = System.currentTimeMillis()

        val candidates = coroutineScope {
            targets.map { app ->
                async {
                    semaphore.withPermit {
                        probeSingleApp(app, now)
                    }
                }
            }.awaitAll().filterNotNull()
        }

        LibraryCheckSummary(
            playLibraryCount = playLibraryApps.size,
            totalCheckedCount = targets.size,
            isChecking = false,
            lastCheckedAt = now,
            candidates = candidates.sortedWith(
                compareByDescending<LibraryUpdateCandidate> { it.hasConfirmedNewerBuild }
                    .thenBy { it.appName.lowercase() },
            ),
        )
    }

    private fun probeSingleApp(app: AppDiagnostic, now: Long): LibraryUpdateCandidate? {
        val pkg = app.packageName
        val encodedPkg = URLEncoder.encode(pkg, "UTF-8")

        // 1. Check F-Droid JSON API when not exclusively a Play proprietary app or as cross-check
        val fdroidApi = "https://f-droid.org/api/v1/packages/$encodedPkg"
        val fdroidSuggested = queryFdroidSuggestedVersionCode(fdroidApi)
        if (fdroidSuggested != null && fdroidSuggested > app.versionCode) {
            return LibraryUpdateCandidate(
                packageName = pkg,
                appName = app.appName,
                installedVersionName = app.versionName,
                installedVersionCode = app.versionCode,
                sourceName = "F-Droid",
                availableVersionLabel = "Build $fdroidSuggested",
                hasConfirmedNewerBuild = true,
                storeUrl = "https://f-droid.org/packages/$encodedPkg/",
                marketUri = "market://details?id=$encodedPkg",
                summaryNote = "Newer F-Droid release build ($fdroidSuggested > ${app.versionCode}) detected. Tap to open store listing.",
                checkedAt = now,
            )
        }

        // 2. Check Google Play public listing for Play-origin or flagged apps
        val playUrl = "https://play.google.com/store/apps/details?id=$encodedPkg&hl=en"
        val playProbe = probeGooglePlayListing(playUrl)
        if (playProbe.isLive) {
            val remoteVer = playProbe.detectedVersionName
            val newerByLabel = remoteVer != null &&
                remoteVer != app.versionName &&
                compareVersionStrings(remoteVer, app.versionName) > 0

            val needsReview = newerByLabel ||
                app.riskLevel != RiskLevel.STABLE ||
                app.daysSinceUpdate >= 90

            if (needsReview) {
                val label = when {
                    newerByLabel && remoteVer != null -> "v$remoteVer on Play"
                    remoteVer != null -> "Play listing live (v$remoteVer)"
                    else -> "Check Play Store"
                }
                val note = when {
                    newerByLabel && remoteVer != null ->
                        "Google Play reports v$remoteVer (installed: v${app.versionName}). Open Play Store to update."
                    else ->
                        "Active Google Play listing verified (${app.daysSinceUpdate}d since local update). Tap to open Play Store."
                }
                return LibraryUpdateCandidate(
                    packageName = pkg,
                    appName = app.appName,
                    installedVersionName = app.versionName,
                    installedVersionCode = app.versionCode,
                    sourceName = "Google Play",
                    availableVersionLabel = label,
                    hasConfirmedNewerBuild = newerByLabel,
                    storeUrl = "https://play.google.com/store/apps/details?id=$encodedPkg",
                    marketUri = "market://details?id=$encodedPkg",
                    summaryNote = note,
                    checkedAt = now,
                )
            }
        }
        return null
    }

    private fun queryFdroidSuggestedVersionCode(urlString: String): Long? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AppGuard-Library-Monitor/3.0")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            json.optLong("suggestedVersionCode").takeIf { it > 0L }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private data class PlayProbeResult(
        val isLive: Boolean,
        val detectedVersionName: String?,
    )

    private fun probeGooglePlayListing(urlString: String): PlayProbeResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            }
            val code = conn.responseCode
            if (code !in 200..299) return PlayProbeResult(false, null)
            // Read bounded head/body chunk to look for public version string without large allocations
            val buffer = CharArray(48_000)
            val read = conn.inputStream.bufferedReader().use { reader ->
                reader.read(buffer, 0, buffer.size)
            }
            val snippet = if (read > 0) String(buffer, 0, read) else ""
            val match = playVersionRegex.find(snippet)?.groupValues?.getOrNull(1)
                ?.takeIf { it.length in 3..24 && it.any(Char::isDigit) }
            PlayProbeResult(isLive = true, detectedVersionName = match)
        } catch (_: Exception) {
            PlayProbeResult(false, null)
        } finally {
            conn?.disconnect()
        }
    }

    internal fun compareVersionStrings(remote: String, local: String): Int {
        val rParts = remote.split('.', '-', '_').mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val lParts = local.split('.', '-', '_').mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        if (rParts.isEmpty() || lParts.isEmpty()) return 0
        val count = maxOf(rParts.size, lParts.size)
        for (i in 0 until count) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv != lv) return rv.compareTo(lv)
        }
        return 0
    }
}
