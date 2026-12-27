package com.example.data.remote

import android.util.Log
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargingStation
import com.example.domain.model.EvVehicle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.roundToInt

private const val TAG = "NexVoltAiService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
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

data class AiChargerRecommendation(
    val stationId: String,
    val stationName: String,
    val headline: String,
    val reason: String,
    val estimatedMinutes: Int,
    val batteryTip: String,
)

data class VoltAiContextSnapshot(
    val vehicle: EvVehicle,
    val socPercent: Int,
    val locality: String,
    val nearbyStations: List<ChargingStation>,
) {
    fun toPromptContext(): String {
        val estRange = EvRouteEngine.estimatedRangeKm(vehicle, socPercent).roundToInt()
        val stationLines = nearbyStations.take(8).joinToString("\n") { stn ->
            val plugs = stn.connectors.joinToString(", ") {
                "${it.type.label} ${it.maxPowerKw.roundToInt()}kW ₹${it.pricePerKwhInr.roundToInt()}/kWh (${it.availableCount}/${it.totalCount} free)"
            }
            val dist = if (stn.distanceKm > 0.0) "%.1f km".format(stn.distanceKm) else "Pune"
            val tag = if (stn.demoData) "estimated availability" else "live map"
            "- id=${stn.id} | ${stn.name} (${stn.locality}) | $dist | $plugs | $tag"
        }
        return """
            Active EV: ${vehicle.name} (${vehicle.batteryCapacityKwh.roundToInt()} kWh, ${vehicle.efficiencyKmPerKwh} km/kWh, max DC ${vehicle.maxDcPowerKw.roundToInt()} kW, plug ${vehicle.connectorEnum().label})
            Current Battery: $socPercent% (approx $estRange km range)
            Location: ${locality.ifBlank { "Pune" }}
            Available Stations:
            ${stationLines.ifBlank { "No nearby stations loaded yet." }}
        """.trimIndent()
    }
}

/**
 * Gemini-powered EV assistant and structured charger recommendation service
 * built on Firebase AI Logic with App Check attestation and automatic
 * gemini-4-hydrogen -> gemini-3.5-flash-lite failover on transient errors.
 */
object NexVoltAiService {

    private val assistantSystemInstruction: Content by lazy {
        content {
            text(
                """
                You are VoltAI, a concise, friendly EV charging & route assistant inside the NexVolt app for Pune & PCMC drivers.
                Rules:
                - Keep replies short, scannable, and easy to read (max 4 concise bullet points or 3 short sentences).
                - Always use the driver's real active EV, battery %, and station list provided in context.
                - Use ₹ (INR) for cost estimates and km / kW / min units.
                - If bay counts are labeled "estimated availability", note that exact plug availability may vary on arrival.
                - Never invent stations outside the provided list when recommending a specific station.
                """.trimIndent()
            )
        }
    }

    private val chargerPickSchema = Schema.obj(
        properties = mapOf(
            "stationId" to Schema.string(description = "Exact station id chosen from the provided list"),
            "stationName" to Schema.string(description = "Display name of the chosen station"),
            "headline" to Schema.string(description = "Short 4-6 word recommendation headline"),
            "reason" to Schema.string(description = "One clear sentence explaining why this charger fits the EV and battery level"),
            "estimatedMinutes" to Schema.integer(description = "Estimated charging time in minutes to reach 80%"),
            "batteryTip" to Schema.string(description = "One short actionable range or battery care tip"),
        ),
    )

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
        maxOutputTokens = 1024
    }

    private fun pickConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = chargerPickSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = assistantSystemInstruction,
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = assistantSystemInstruction,
        )
    }

    private val primaryPickModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = pickConfig(ThinkingLevel.LOW),
            systemInstruction = assistantSystemInstruction,
        )
    }

    private val fallbackPickModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = pickConfig(ThinkingLevel.MINIMAL),
            systemInstruction = assistantSystemInstruction,
        )
    }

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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Streams a multi-turn reply from VoltAI grounded in the active EV and nearby stations.
     */
    suspend fun sendChatMessageStream(
        history: List<Content>,
        userMessage: String,
        snapshot: VoltAiContextSnapshot,
        onPartialText: (String) -> Unit,
    ): String {
        val groundedPrompt = """
            Driver Context:
            ${snapshot.toPromptContext()}

            Driver Question: $userMessage
        """.trimIndent()

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(groundedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    /**
     * Picks the best matching charger from real nearby Pune/PCMC stations as strict JSON.
     */
    suspend fun recommendBestCharger(
        snapshot: VoltAiContextSnapshot,
    ): AiChargerRecommendation {
        val prompt = """
            Pick the single best charging station from the driver's list below for their active EV and current battery level.
            Prefer matching connector (${snapshot.vehicle.connectorEnum().label}), fast speed, reasonable ₹/kWh price, and short distance.
            Copy the exact stationId and stationName from the list.

            ${snapshot.toPromptContext()}
        """.trimIndent()

        val rawJson = runWithFallback(primaryPickModel, fallbackPickModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty recommendation.")
        }

        val json = JSONObject(rawJson)
        return AiChargerRecommendation(
            stationId = json.getString("stationId"),
            stationName = json.getString("stationName"),
            headline = json.getString("headline"),
            reason = json.getString("reason"),
            estimatedMinutes = json.optInt("estimatedMinutes", 35).coerceIn(5, 240),
            batteryTip = json.optString("batteryTip", "Charge to 80% on DC fast chargers for optimal battery health."),
        )
    }
}
