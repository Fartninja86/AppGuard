package com.example.data.model

import androidx.compose.runtime.Immutable

enum class TerminalLogLevel(val tag: String) {
    CMD("CMD "),
    INFO("INFO"),
    OK(" OK "),
    WARN("WARN"),
    MISS("MISS"),
    ERR("ERR "),
    DONE("DONE"),
}

@Immutable
data class TerminalLogEntry(
    val id: Long,
    val timestamp: String,
    val level: TerminalLogLevel,
    val message: String,
)

enum class SourceAvailability {
    UPDATE_AVAILABLE,
    UP_TO_DATE,
    LISTING_LIVE,
    CLIENT_ONLY,
    WEB_ARCHIVE,
    NOT_FOUND,
    OFFLINE_ERROR,
}

@Immutable
data class TrustedSourceResult(
    val id: String,
    val storeName: String,
    val subtitle: String,
    val url: String,
    val marketUri: String? = null,
    val availability: SourceAvailability,
    val isClientInstalled: Boolean,
    val trustTier: String,
    val reportedVersionCode: Long? = null,
)

@Immutable
data class SourceSearchSummary(
    val packageName: String,
    val appName: String,
    val installedVersionName: String,
    val installedVersionCode: Long,
    val sha256Signature: String?,
    val sources: List<TrustedSourceResult>,
)
