package com.example.ui.viewmodel

import android.os.Build
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.StabilityIncidentEntity
import com.example.data.model.AppDiagnostic
import com.example.data.model.DeviceBaseline
import com.example.data.model.OptimizerSupportStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "TroubleshootVM"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

@Immutable
data class TroubleshootTurn(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
)

sealed interface TroubleshootUiState {
    data object Idle : TroubleshootUiState
    data object Loading : TroubleshootUiState
    data class Streaming(val turns: List<TroubleshootTurn>) : TroubleshootUiState
    data class Success(val turns: List<TroubleshootTurn>) : TroubleshootUiState
    data class Error(val message: String, val turns: List<TroubleshootTurn>) : TroubleshootUiState
}

class TroubleshootViewModel : ViewModel() {

    private val systemPrompt = content {
        text(
            """
            You are AppGuard's Android compatibility and troubleshooting engineer.
            Your job is to diagnose why a specific installed Android application is misbehaving
            on the user's exact device brand, model, OS build number, Android version, and RAM profile,
            and provide a practical, safe, step-by-step workaround.

            Format every initial investigation clearly using plain text headings (no overly dense tables):
            1. Likely Root Cause
               Explain what is likely happening on this specific Android version, OEM skin/brand,
               build number, targetSdk gap, or low-RAM/legacy environment.
            2. Step-by-Step Workaround
               Give exact Android settings paths tailored to the user's brand/OS (e.g., Samsung One UI,
               Pixel UI, Xiaomi MIUI/HyperOS, Motorola, Fire OS, Android Go).
            3. Optional Shizuku Optimization (No Root)
               Provide 1–2 safe non-destructive commands to run through Shizuku only if genuinely helpful (never suggest standalone ADB shell or PC ADB commands, and never wipe user data).
               Put each runnable command inside a markdown code block (```sh ... ```), one exact command per line with no leading '$' prompt so the user can copy each command directly.
            4. Update & Stability Recommendation
               Advise whether to update via Play Store/F-Droid, hold on a stable build, clear cache,
               or use a Lite/web alternative on locked/older Android systems.

            Be concise, concrete, honest, and safety-conscious. Never advise disabling core security
            protections or downloading unverified APK files. Never recommend clearing AppGuard's own
            cache unless AppGuard itself is the malfunctioning app.
            """.trimIndent(),
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen requires LOW or higher (MINIMAL throws HTTP 400).
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _uiState = MutableStateFlow<TroubleshootUiState>(TroubleshootUiState.Idle)
    val uiState: StateFlow<TroubleshootUiState> = _uiState.asStateFlow()

    private val chatHistory = mutableListOf<Content>()
    private val displayTurns = mutableListOf<TroubleshootTurn>()
    private var nextTurnId = 1L
    private var lastFailedPrompt: String? = null
    private var lastFailedUserLabel: String? = null

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun startInvestigation(
        app: AppDiagnostic,
        baseline: DeviceBaseline?,
        optimizerSupport: OptimizerSupportStatus?,
        appIncidents: List<StabilityIncidentEntity>,
        selectedSymptom: String,
        userDescription: String,
    ) {
        val brand = Build.BRAND.replaceFirstChar { it.uppercase() }
        val manufacturer = baseline?.manufacturer ?: Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = baseline?.model ?: Build.MODEL
        val buildDisplay = Build.DISPLAY.ifBlank { "Unknown" }
        val androidRelease = baseline?.androidRelease ?: Build.VERSION.RELEASE ?: "?"
        val sdkInt = baseline?.sdkInt ?: Build.VERSION.SDK_INT
        val securityPatch = baseline?.securityPatch ?: Build.VERSION.SECURITY_PATCH
        val abis = (baseline?.primaryAbis ?: Build.SUPPORTED_ABIS.toList()).joinToString(", ")

        val failedChecks = app.checks.filter { it.status.name != "PASS" }
            .joinToString("\n") { "- [${it.status.name}] ${it.title}: ${it.value} (${it.detail})" }
            .ifBlank { "- All baseline checks passed." }

        val incidentLines = appIncidents.take(5).joinToString("\n") { inc ->
            val stateLabel = if (inc.isResolved) "Resolved" else "Active"
            "- [$stateLabel/${inc.severity}] ${inc.symptomType} on v${inc.versionNameAtLog}: ${inc.note.ifBlank { "No note" }}"
        }.ifBlank { "- None previously logged." }

        val userSummary = buildString {
            append("Symptom: $selectedSymptom")
            if (userDescription.isNotBlank()) append("\nDetails: ${userDescription.trim()}")
        }

        val fullPrompt = buildString {
            appendLine("Please investigate why this app is behaving incorrectly and compile a workaround for this exact device.")
            appendLine()
            appendLine("=== DEVICE & OS BUILD ===")
            appendLine("Manufacturer / Brand: $manufacturer ($brand)")
            appendLine("Model: $model (device: ${Build.DEVICE})")
            appendLine("Android Version: Android $androidRelease (API $sdkInt)")
            appendLine("System Build ID: $buildDisplay")
            appendLine("Security Patch: $securityPatch")
            appendLine("CPU ABIs: $abis")
            appendLine("RAM: ${baseline?.availableMemoryMb ?: "?"} MB free / ${baseline?.totalMemoryMb ?: "?"} MB total")
            appendLine("Legacy Locked OS Mode: ${baseline?.isLegacyOs ?: (sdkInt <= 30)}")
            appendLine("Android Go / Lite Profile: ${baseline?.isLiteProfile ?: false}")
            appendLine("Shizuku Installed: ${optimizerSupport?.isShizukuInstalled ?: false}")
            optimizerSupport?.shizukuVersion?.let { appendLine("Shizuku Version: $it") }
            appendLine("Termux Installed: ${optimizerSupport?.isTermuxInstalled ?: false}")
            appendLine()
            appendLine("=== INSTALLED APP ===")
            appendLine("App Name: ${app.appName}")
            appendLine("Package: ${app.packageName}")
            appendLine("Version: ${app.versionName} (code ${app.versionCode})")
            appendLine("Target SDK: ${app.targetSdk} | Min SDK: ${app.minSdk} | Compile SDK: ${app.compileSdk ?: "Unknown"}")
            appendLine("Days Since Last Update: ${app.daysSinceUpdate}")
            appendLine("Install Source: ${app.installerLabel} (verified=${app.isStoreVerified})")
            appendLine("Size: ${app.apkSizeBytes / (1024L * 1024L)} MB | Splits: ${app.splitCount} | Native Libs: ${app.hasNativeLibs}")
            appendLine("Health Score: ${app.healthScore}/100 (${app.riskLevel.label})")
            appendLine("Flagged Permissions: ${app.flaggedPermissions.joinToString(", ").ifBlank { "None" }}")
            appendLine()
            appendLine("=== DIAGNOSTIC CHECKS ===")
            appendLine(failedChecks)
            appendLine()
            appendLine("=== LOGGED STABILITY INCIDENTS ===")
            appendLine(incidentLines)
            appendLine()
            appendLine("=== USER REPORT ===")
            appendLine("Selected Symptom: $selectedSymptom")
            appendLine("Description: ${userDescription.trim().ifBlank { "No extra description provided." }}")
        }

        chatHistory.clear()
        displayTurns.clear()
        sendTurn(promptForModel = fullPrompt, displayUserText = userSummary)
    }

    fun sendFollowUp(followUpText: String) {
        val cleaned = followUpText.trim()
        if (cleaned.isEmpty()) return
        sendTurn(promptForModel = cleaned, displayUserText = cleaned)
    }

    fun retryLast() {
        val prompt = lastFailedPrompt ?: return
        val label = lastFailedUserLabel ?: prompt
        // Remove the failed trailing user turn if already appended before retrying cleanly.
        if (displayTurns.lastOrNull()?.isUser == true) {
            displayTurns.removeAt(displayTurns.lastIndex)
        }
        sendTurn(promptForModel = prompt, displayUserText = label)
    }

    fun reset() {
        chatHistory.clear()
        displayTurns.clear()
        lastFailedPrompt = null
        lastFailedUserLabel = null
        _uiState.value = TroubleshootUiState.Idle
    }

    private fun sendTurn(promptForModel: String, displayUserText: String) {
        lastFailedPrompt = promptForModel
        lastFailedUserLabel = displayUserText

        val userTurn = TroubleshootTurn(id = nextTurnId++, isUser = true, text = displayUserText)
        displayTurns.add(userTurn)
        val assistantId = nextTurnId++
        val priorHistory = chatHistory.toList()

        _uiState.value = TroubleshootUiState.Loading

        viewModelScope.launch {
            try {
                val replyText = runWithFallback { model ->
                    val chat = model.startChat(history = priorHistory)
                    val buffer = StringBuilder()
                    chat.sendMessageStream(promptForModel).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            val streamingTurn = TroubleshootTurn(
                                id = assistantId,
                                isUser = false,
                                text = buffer.toString(),
                                isStreaming = true,
                            )
                            _uiState.value = TroubleshootUiState.Streaming(displayTurns + streamingTurn)
                        }
                    }
                    buffer.toString()
                }

                if (replyText.isBlank()) {
                    _uiState.value = TroubleshootUiState.Error(
                        message = "The AI service returned an empty response. Please retry.",
                        turns = displayTurns.toList(),
                    )
                } else {
                    chatHistory.add(content("user") { text(promptForModel) })
                    chatHistory.add(content("model") { text(replyText) })
                    displayTurns.add(TroubleshootTurn(id = assistantId, isUser = false, text = replyText))
                    lastFailedPrompt = null
                    lastFailedUserLabel = null
                    _uiState.value = TroubleshootUiState.Success(displayTurns.toList())
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI troubleshoot timed out after fallback attempt", e)
                _uiState.value = TroubleshootUiState.Error(
                    message = "Request timed out while analyzing your device. Check your connection and retry.",
                    turns = displayTurns.toList(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI troubleshoot failed", e)
                _uiState.value = TroubleshootUiState.Error(
                    message = e.localizedMessage ?: "Unable to reach the AI troubleshooter.",
                    turns = displayTurns.toList(),
                )
            }
        }
    }
}
