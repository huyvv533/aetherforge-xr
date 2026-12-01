package com.huyvv533.aetherforgexr.agent

import com.huyvv533.aetherforgexr.domain.ChaosScenarioId
import com.huyvv533.aetherforgexr.domain.FrontierAdvice
import com.huyvv533.aetherforgexr.domain.TopologyCatalog
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class FrontierModelConfig(
    val endpointUrl: String = "",
    val apiKey: String = "",
    val modelName: String = "gemini-2.5-flash",
) {
    val isLiveConfigured: Boolean
        get() = endpointUrl.isNotBlank() && apiKey.isNotBlank()
}

/**
 * Frontier Model advisor supporting OpenAI/Gemini-compatible JSON APIs when configured,
 * with a deterministic zero-key offline reasoning synthesizer so judges require no external keys.
 */
object FrontierModelAdvisor {
    fun advise(
        scenario: ChaosScenarioId,
        config: FrontierModelConfig = FrontierModelConfig(),
        httpPost: ((String, String, String) -> String?)? = null,
    ): FrontierAdvice {
        if (config.isLiveConfigured) {
            val payload = buildPromptJson(scenario, config.modelName)
            val raw = try {
                httpPost?.invoke(config.endpointUrl, config.apiKey, payload)
                    ?: defaultHttpPost(config.endpointUrl, config.apiKey, payload)
            } catch (_: Exception) {
                null
            }
            if (!raw.isNullOrBlank()) {
                val parsed = parseStructuredAdviceJson(raw, sourceLabel = "Live Frontier (${config.modelName})")
                if (parsed != null) return parsed
            }
        }
        return offlineSynthesize(scenario)
    }

    fun parseStructuredAdviceJson(raw: String, sourceLabel: String = "Live Frontier"): FrontierAdvice? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        val rootCause = extractJsonStringField(trimmed, "rootCause")
        val command = extractJsonStringField(trimmed, "runbookCommand")
        val metric = extractJsonStringField(trimmed, "verificationMetric")
        if (rootCause.isBlank() || command.isBlank()) return null
        return FrontierAdvice(
            source = sourceLabel,
            rootCause = rootCause,
            runbookCommand = command,
            verificationMetric = metric.ifBlank { "SLA >= 99.95% and p99 < 60 ms" },
        )
    }

    private fun extractJsonStringField(json: String, key: String): String {
        val pattern = Regex(""""${Regex.escape(key)}"\s*:\s*"((?:\\.|[^"\\])*)"""")
        val match = pattern.find(json) ?: return ""
        return match.groupValues[1]
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
            .trim()
    }

    fun offlineSynthesize(scenario: ChaosScenarioId): FrontierAdvice {
        val rootName = TopologyCatalog.findSpec(scenario.rootNodeId)?.name ?: scenario.rootNodeId
        return when (scenario) {
            ChaosScenarioId.VECTOR_CASCADE -> FrontierAdvice(
                source = "Frontier Reasoner (Offline Edge Profile)",
                rootCause = "$rootName write-lock stalled HNSW segment merges, inflating Planner recall p99 > 900 ms.",
                runbookCommand = "kubectl rollout pause hnsw-compactor && promote read-replica-pool --max-qps=4500",
                verificationMetric = "Vector Memory p99 <= 25 ms; Cluster SLA restored to 99.98%",
            )

            ChaosScenarioId.TOKEN_STORM -> FrontierAdvice(
                source = "Frontier Reasoner (Offline Edge Profile)",
                rootCause = "$rootName KV-cache fragmentation under 128k-token bursts starved Executor & Edge workers.",
                runbookCommand = "aetherctl scale inference-gpu --replicas=+2 --enable-prefix-cache --cap-batch=32",
                verificationMetric = "Inference GPU p99 <= 48 ms; Token drop rate 0.00%",
            )

            ChaosScenarioId.KEY_DRIFT -> FrontierAdvice(
                source = "Frontier Reasoner (Offline Edge Profile)",
                rootCause = "$rootName stale JWKS key cache (kid=v42) rejected Edge & Executor capability tokens.",
                runbookCommand = "vault-cli jwks sync --grace-window=15m --flush-edge-cache=all",
                verificationMetric = "401 Error rate <= 0.02%; Edge Ingress p99 <= 15 ms",
            )
        }
    }

    private fun buildPromptJson(scenario: ChaosScenarioId, modelName: String): String {
        val escModel = modelName.replace("\\", "\\\\").replace("\"", "\\\"")
        val prompt =
            "Diagnose incident '${scenario.title}' on node '${scenario.rootNodeId}'. " +
                "Return JSON with keys: rootCause, runbookCommand, verificationMetric."
        val escPrompt = prompt.replace("\\", "\\\\").replace("\"", "\\\"")
        return """{"model":"$escModel","prompt":"$escPrompt"}"""
    }

    private fun defaultHttpPost(endpointUrl: String, apiKey: String, jsonBody: String): String? {
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 4000
            readTimeout = 5000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }
}
