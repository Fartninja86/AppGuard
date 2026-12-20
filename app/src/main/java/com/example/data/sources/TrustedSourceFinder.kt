package com.example.data.sources

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.model.AppDiagnostic
import com.example.data.model.SourceAvailability
import com.example.data.model.SourceSearchSummary
import com.example.data.model.TerminalLogEntry
import com.example.data.model.TerminalLogLevel
import com.example.data.model.TrustedSourceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface SourceSearchEvent {
    data class Log(val entry: TerminalLogEntry) : SourceSearchEvent
    data class Progress(val fraction: Float) : SourceSearchEvent
    data class Complete(val summary: SourceSearchSummary) : SourceSearchEvent
}

class TrustedSourceFinder(private val context: Context) {

    private val packageManager = context.packageManager
    private val validPackageRegex = Regex("^[a-zA-Z0-9_.]+$")

    private fun nowStamp(): String {
        return SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
    }

    fun searchTrustedSources(app: AppDiagnostic): Flow<SourceSearchEvent> = flow {
        var nextId = 1L
        suspend fun emitLog(level: TerminalLogLevel, msg: String, pauseMs: Long = 0L) {
            emit(SourceSearchEvent.Log(TerminalLogEntry(nextId++, nowStamp(), level, msg)))
            if (pauseMs > 0L) delay(pauseMs)
        }

        val pkg = app.packageName
        if (!validPackageRegex.matches(pkg)) {
            emitLog(TerminalLogLevel.ERR, "Invalid package identifier: $pkg")
            emit(SourceSearchEvent.Progress(1f))
            emit(
                SourceSearchEvent.Complete(
                    SourceSearchSummary(
                        packageName = pkg,
                        appName = app.appName,
                        installedVersionName = app.versionName,
                        installedVersionCode = app.versionCode,
                        sha256Signature = null,
                        sources = emptyList(),
                    ),
                ),
            )
            return@flow
        }

        val encodedPkg = URLEncoder.encode(pkg, "UTF-8")
        val encodedAppName = URLEncoder.encode(app.appName, "UTF-8")

        emit(SourceSearchEvent.Progress(0.06f))
        emitLog(TerminalLogLevel.CMD, "$ appguard-probe --pkg=$pkg --verify-sig --stores=all", 90L)
        emitLog(TerminalLogLevel.INFO, "Target OS: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        emitLog(
            TerminalLogLevel.INFO,
            "Installed: v${app.versionName} (code ${app.versionCode}) | targetSdk=${app.targetSdk} | minSdk=${app.minSdk}",
            60L,
        )
        emitLog(TerminalLogLevel.INFO, "Origin channel: ${app.installerLabel}")

        // 1. Read real SHA-256 signing certificate fingerprint
        emit(SourceSearchEvent.Progress(0.20f))
        val sha256 = readSigningCertSha256(pkg)
        if (sha256 != null) {
            val shortHex = "${sha256.take(16)}…${sha256.takeLast(8)}"
            emitLog(TerminalLogLevel.OK, "Signing cert SHA-256: $shortHex", 60L)
        } else {
            emitLog(TerminalLogLevel.WARN, "Signing cert unavailable for this package.")
        }

        // 2. Detect installed trusted store clients locally
        emit(SourceSearchEvent.Progress(0.34f))
        emitLog(TerminalLogLevel.INFO, "Checking installed store clients via <queries>…")
        val hasPlayClient = isPackageInstalled("com.android.vending")
        val hasFdroidClient = isPackageInstalled("org.fdroid.fdroid")
        val hasAuroraClient = isPackageInstalled("com.aurora.store")
        val hasGalaxyClient = isPackageInstalled("com.sec.android.app.samsungapps")
        val hasAmazonClient = isPackageInstalled("com.amazon.venezuela")

        val installedClients = buildList {
            if (hasPlayClient) add("Google Play")
            if (hasFdroidClient) add("F-Droid")
            if (hasAuroraClient) add("Aurora")
            if (hasGalaxyClient) add("Galaxy Store")
            if (hasAmazonClient) add("Amazon")
        }
        if (installedClients.isNotEmpty()) {
            emitLog(TerminalLogLevel.OK, "Clients found: ${installedClients.joinToString(", ")}", 60L)
        } else {
            emitLog(TerminalLogLevel.WARN, "No store clients visible; using HTTPS web links.")
        }

        val sources = mutableListOf<TrustedSourceResult>()

        // 3. Probe Google Play Store listing over HTTPS
        emit(SourceSearchEvent.Progress(0.50f))
        val playUrl = "https://play.google.com/store/apps/details?id=$encodedPkg"
        val playMarket = "market://details?id=$encodedPkg"
        emitLog(TerminalLogLevel.CMD, "$ curl -I --max-time 6 $playUrl")
        val playHttp = httpHeadStatus(playUrl)
        when {
            playHttp in 200..399 -> {
                emitLog(TerminalLogLevel.OK, "play.google.com -> HTTP $playHttp (Official listing live)")
                sources += TrustedSourceResult(
                    id = "google_play",
                    storeName = "Google Play Store",
                    subtitle = if (hasPlayClient) {
                        "Official store listing verified live. Opens directly in Play Store app."
                    } else {
                        "Official store listing verified live via web."
                    },
                    url = playUrl,
                    marketUri = if (hasPlayClient) playMarket else null,
                    availability = SourceAvailability.LISTING_LIVE,
                    isClientInstalled = hasPlayClient,
                    trustTier = "Official Store",
                )
            }
            playHttp == 404 -> {
                emitLog(TerminalLogLevel.MISS, "play.google.com -> HTTP 404 (Package not listed)")
                sources += TrustedSourceResult(
                    id = "google_play",
                    storeName = "Google Play Store",
                    subtitle = "No active Google Play listing returned for this package ID.",
                    url = "https://play.google.com/store/search?q=$encodedAppName&c=apps",
                    marketUri = null,
                    availability = SourceAvailability.NOT_FOUND,
                    isClientInstalled = hasPlayClient,
                    trustTier = "Official Store",
                )
            }
            else -> {
                emitLog(
                    TerminalLogLevel.WARN,
                    "play.google.com -> ${if (playHttp > 0) "HTTP $playHttp" else "unreachable / offline"} (direct link ready)",
                )
                sources += TrustedSourceResult(
                    id = "google_play",
                    storeName = "Google Play Store",
                    subtitle = "Could not verify online status; tap to check directly in Play Store.",
                    url = playUrl,
                    marketUri = if (hasPlayClient) playMarket else null,
                    availability = SourceAvailability.OFFLINE_ERROR,
                    isClientInstalled = hasPlayClient,
                    trustTier = "Official Store",
                )
            }
        }

        // 4. Probe official F-Droid JSON API for real open-source stable versionCode
        emit(SourceSearchEvent.Progress(0.70f))
        val fdroidApiUrl = "https://f-droid.org/api/v1/packages/$encodedPkg"
        val fdroidWebUrl = "https://f-droid.org/packages/$encodedPkg/"
        emitLog(TerminalLogLevel.CMD, "$ curl -s --max-time 6 $fdroidApiUrl")
        val fdroidProbe = queryFdroidApi(fdroidApiUrl)
        when (fdroidProbe) {
            is FdroidResult.Found -> {
                val suggested = fdroidProbe.suggestedVersionCode
                val hasUpdate = suggested != null && suggested > app.versionCode
                val statusLabel = when {
                    hasUpdate -> "UPDATE AVAILABLE (code $suggested > ${app.versionCode})"
                    suggested != null -> "Up to date (suggested code $suggested)"
                    else -> "Listing active (${fdroidProbe.releaseCount} builds)"
                }
                emitLog(
                    if (hasUpdate) TerminalLogLevel.OK else TerminalLogLevel.INFO,
                    "f-droid.org API -> HTTP 200 | $statusLabel",
                )
                sources += TrustedSourceResult(
                    id = "fdroid",
                    storeName = "F-Droid (Open Source)",
                    subtitle = when {
                        hasUpdate -> "Newer stable build code $suggested available (you have ${app.versionCode})."
                        suggested != null -> "Matches or precedes F-Droid suggested stable build (code $suggested)."
                        else -> "Verified open-source listing with ${fdroidProbe.releaseCount} build(s)."
                    },
                    url = fdroidWebUrl,
                    marketUri = if (hasFdroidClient) "market://details?id=$encodedPkg" else null,
                    availability = if (hasUpdate) SourceAvailability.UPDATE_AVAILABLE else SourceAvailability.UP_TO_DATE,
                    isClientInstalled = hasFdroidClient,
                    trustTier = "Verified FOSS",
                    reportedVersionCode = suggested,
                )
            }
            FdroidResult.NotFound -> {
                emitLog(TerminalLogLevel.MISS, "f-droid.org API -> HTTP 404 (Not an F-Droid package)")
            }
            is FdroidResult.Error -> {
                emitLog(TerminalLogLevel.WARN, "f-droid.org API -> ${fdroidProbe.reason}")
            }
        }

        // 5. Probe Samsung Galaxy Store listing
        emit(SourceSearchEvent.Progress(0.84f))
        val galaxyUrl = "https://galaxystore.samsung.com/detail/$encodedPkg"
        emitLog(TerminalLogLevel.CMD, "$ curl -I --max-time 5 $galaxyUrl")
        val galaxyHttp = httpHeadStatus(galaxyUrl)
        if (galaxyHttp in 200..399) {
            emitLog(TerminalLogLevel.OK, "galaxystore.samsung.com -> HTTP $galaxyHttp (Listing reachable)")
            sources += TrustedSourceResult(
                id = "galaxy_store",
                storeName = "Samsung Galaxy Store",
                subtitle = "Listing responded on Galaxy Store.",
                url = galaxyUrl,
                marketUri = if (hasGalaxyClient) "samsungapps://ProductDetail/$encodedPkg" else null,
                availability = SourceAvailability.LISTING_LIVE,
                isClientInstalled = hasGalaxyClient,
                trustTier = "OEM Store",
            )
        } else {
            emitLog(
                TerminalLogLevel.MISS,
                "galaxystore.samsung.com -> ${if (galaxyHttp > 0) "HTTP $galaxyHttp" else "unreachable"}",
            )
        }

        // 6. Aurora Store shortcut (if installed on device)
        if (hasAuroraClient) {
            sources += TrustedSourceResult(
                id = "aurora",
                storeName = "Aurora Store",
                subtitle = "Installed open-source Play client detected on this device.",
                url = playUrl,
                marketUri = "market://details?id=$encodedPkg",
                availability = SourceAvailability.CLIENT_ONLY,
                isClientInstalled = true,
                trustTier = "Client Installed",
            )
        }

        // 7. Amazon Appstore & APKMirror signature-verified web search
        emit(SourceSearchEvent.Progress(0.94f))
        val apkMirrorUrl = "https://www.apkmirror.com/?post_type=app_release&searchtype=apk&s=$encodedPkg"
        sources += TrustedSourceResult(
            id = "amazon",
            storeName = "Amazon Appstore",
            subtitle = "Search official Amazon Appstore catalog for ${app.appName}.",
            url = "https://www.amazon.com/s?k=$encodedAppName&i=mobile-apps",
            marketUri = if (hasAmazonClient) "amzn://apps/android?p=$encodedPkg" else null,
            availability = SourceAvailability.WEB_ARCHIVE,
            isClientInstalled = hasAmazonClient,
            trustTier = "Official Store",
        )
        sources += TrustedSourceResult(
            id = "apkmirror",
            storeName = "APKMirror Archive",
            subtitle = "Signature-verified release archive. Match SHA-256 above before updating.",
            url = apkMirrorUrl,
            marketUri = null,
            availability = SourceAvailability.WEB_ARCHIVE,
            isClientInstalled = false,
            trustTier = "Web Archive",
        )

        emitLog(TerminalLogLevel.DONE, "Probe complete: ${sources.size} source link(s) prepared. Zero APKs downloaded.")
        emit(SourceSearchEvent.Progress(1f))
        emit(
            SourceSearchEvent.Complete(
                SourceSearchSummary(
                    packageName = pkg,
                    appName = app.appName,
                    installedVersionName = app.versionName,
                    installedVersionCode = app.versionCode,
                    sha256Signature = sha256,
                    sources = sources,
                ),
            ),
        )
    }.flowOn(Dispatchers.IO)

    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    private fun readSigningCertSha256(packageName: String): String? {
        return runCatching {
            val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val flags = PackageManager.GET_SIGNING_CERTIFICATES
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, flags)
                }
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }

            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = info.signingInfo ?: return null
                val sigs = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return null

            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.joinToString(":") { String.format(Locale.US, "%02X", it) }
        }.getOrNull()
    }

    private fun httpHeadStatus(urlString: String): Int {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AppGuard-Compatibility-Monitor/1.0")
            }
            conn.responseCode
        } catch (_: Exception) {
            -1
        } finally {
            conn?.disconnect()
        }
    }

    private sealed interface FdroidResult {
        data class Found(val suggestedVersionCode: Long?, val releaseCount: Int) : FdroidResult
        data object NotFound : FdroidResult
        data class Error(val reason: String) : FdroidResult
    }

    private fun queryFdroidApi(urlString: String): FdroidResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AppGuard-Compatibility-Monitor/1.0")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code == 404) return FdroidResult.NotFound
            if (code !in 200..299) return FdroidResult.Error("HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val suggested = if (json.has("suggestedVersionCode") && !json.isNull("suggestedVersionCode")) {
                json.optLong("suggestedVersionCode").takeIf { it > 0L }
            } else {
                null
            }
            val releaseCount = json.optJSONArray("packages")?.length() ?: 0
            FdroidResult.Found(suggestedVersionCode = suggested, releaseCount = releaseCount)
        } catch (e: Exception) {
            FdroidResult.Error(e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }
}
