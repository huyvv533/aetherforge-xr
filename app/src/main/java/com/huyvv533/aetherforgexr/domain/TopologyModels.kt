package com.huyvv533.aetherforgexr.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class NodeHealth {
    HEALTHY,
    DEGRADED,
    CRITICAL,
}

enum class ChaosScenarioId(
    val shortLabel: String,
    val title: String,
    val rootNodeId: String,
    val summary: String,
) {
    VECTOR_CASCADE(
        shortLabel = "Vector Cascade",
        title = "Vector Memory HNSW Lock Cascade",
        rootNodeId = "vector_memory",
        summary = "HNSW shard compaction stalls vector queries, queuing Planner & Orchestrator requests.",
    ),
    TOKEN_STORM(
        shortLabel = "Token Storm",
        title = "Inference GPU KV-Cache Storm",
        rootNodeId = "inference_gpu",
        summary = "Long-context batch spike exhausts GPU KV cache, degrading Executor & Edge throughput.",
    ),
    KEY_DRIFT(
        shortLabel = "Key Drift",
        title = "Auth Vault JWKS Rotation Drift",
        rootNodeId = "auth_vault",
        summary = "Asymmetric key rollover mismatch triggers 401 storms at Edge Ingress and Executor.",
    ),
}

data class ServiceNodeSpec(
    val id: String,
    val name: String,
    val role: String,
    val ringIndex: Int, // 0 = center, 1 = inner ring, 2 = outer ring
    val orbitRadiusMeters: Float,
    val nodeRadiusMeters: Float,
    val angularSpeedRadPerSec: Float,
    val initialAngleRad: Float,
    val baseLatencyMs: Int,
    val baseErrorPercent: Float,
    val baseTokensPerSec: Int,
    val downstreamIds: List<String>,
)

data class ServiceNodeRuntime(
    val spec: ServiceNodeSpec,
    val health: NodeHealth,
    val latencyMs: Int,
    val errorPercent: Float,
    val tokensPerSec: Int,
    val diagnosticNote: String,
)

data class AgentTraceStep(
    val agentName: String,
    val stage: String,
    val finding: String,
    val confidencePercent: Int,
)

data class FrontierAdvice(
    val source: String,
    val rootCause: String,
    val runbookCommand: String,
    val verificationMetric: String,
)

data class SpatialCoord3D(val x: Float, val y: Float, val z: Float)

object TopologyCatalog {
    val specs: List<ServiceNodeSpec> = listOf(
        ServiceNodeSpec(
            id = "orchestrator",
            name = "Orchestrator",
            role = "Central DAG Router",
            ringIndex = 0,
            orbitRadiusMeters = 0.0f,
            nodeRadiusMeters = 0.088f,
            angularSpeedRadPerSec = 0.0f,
            initialAngleRad = 0.0f,
            baseLatencyMs = 14,
            baseErrorPercent = 0.02f,
            baseTokensPerSec = 1840,
            downstreamIds = listOf("planner_agent", "executor_agent", "telemetry_bus"),
        ),
        ServiceNodeSpec(
            id = "edge_ingress",
            name = "Edge Ingress",
            role = "Zero-Trust API Gateway",
            ringIndex = 1,
            orbitRadiusMeters = 0.30f,
            nodeRadiusMeters = 0.044f,
            angularSpeedRadPerSec = 0.42f,
            initialAngleRad = 0.4f,
            baseLatencyMs = 11,
            baseErrorPercent = 0.01f,
            baseTokensPerSec = 2400,
            downstreamIds = listOf("auth_vault", "orchestrator"),
        ),
        ServiceNodeSpec(
            id = "auth_vault",
            name = "Auth Vault",
            role = "JWKS & Capability Tokens",
            ringIndex = 1,
            orbitRadiusMeters = 0.30f,
            nodeRadiusMeters = 0.042f,
            angularSpeedRadPerSec = 0.42f,
            initialAngleRad = 1.97f,
            baseLatencyMs = 9,
            baseErrorPercent = 0.00f,
            baseTokensPerSec = 950,
            downstreamIds = listOf("edge_ingress", "executor_agent"),
        ),
        ServiceNodeSpec(
            id = "planner_agent",
            name = "Planner Agent",
            role = "Multi-Step Reasoning DAG",
            ringIndex = 1,
            orbitRadiusMeters = 0.30f,
            nodeRadiusMeters = 0.048f,
            angularSpeedRadPerSec = 0.42f,
            initialAngleRad = 3.54f,
            baseLatencyMs = 38,
            baseErrorPercent = 0.04f,
            baseTokensPerSec = 1520,
            downstreamIds = listOf("vector_memory", "inference_gpu"),
        ),
        ServiceNodeSpec(
            id = "executor_agent",
            name = "Executor Agent",
            role = "Tool & Canary Actuation",
            ringIndex = 1,
            orbitRadiusMeters = 0.30f,
            nodeRadiusMeters = 0.046f,
            angularSpeedRadPerSec = 0.42f,
            initialAngleRad = 5.11f,
            baseLatencyMs = 26,
            baseErrorPercent = 0.03f,
            baseTokensPerSec = 1310,
            downstreamIds = listOf("inference_gpu", "telemetry_bus"),
        ),
        ServiceNodeSpec(
            id = "vector_memory",
            name = "Vector Memory",
            role = "HNSW Semantic Recall",
            ringIndex = 2,
            orbitRadiusMeters = 0.56f,
            nodeRadiusMeters = 0.052f,
            angularSpeedRadPerSec = 0.24f,
            initialAngleRad = 0.9f,
            baseLatencyMs = 19,
            baseErrorPercent = 0.02f,
            baseTokensPerSec = 1120,
            downstreamIds = listOf("planner_agent", "orchestrator"),
        ),
        ServiceNodeSpec(
            id = "inference_gpu",
            name = "Inference GPU",
            role = "Frontier Model Cluster",
            ringIndex = 2,
            orbitRadiusMeters = 0.56f,
            nodeRadiusMeters = 0.056f,
            angularSpeedRadPerSec = 0.24f,
            initialAngleRad = 3.0f,
            baseLatencyMs = 42,
            baseErrorPercent = 0.05f,
            baseTokensPerSec = 3680,
            downstreamIds = listOf("planner_agent", "executor_agent"),
        ),
        ServiceNodeSpec(
            id = "telemetry_bus",
            name = "Telemetry Bus",
            role = "OTel Traces & Alerts",
            ringIndex = 2,
            orbitRadiusMeters = 0.56f,
            nodeRadiusMeters = 0.044f,
            angularSpeedRadPerSec = 0.24f,
            initialAngleRad = 5.05f,
            baseLatencyMs = 8,
            baseErrorPercent = 0.00f,
            baseTokensPerSec = 2900,
            downstreamIds = listOf("orchestrator"),
        ),
    )

    fun initialNodes(): List<ServiceNodeRuntime> = specs.map { spec ->
        ServiceNodeRuntime(
            spec = spec,
            health = NodeHealth.HEALTHY,
            latencyMs = spec.baseLatencyMs,
            errorPercent = spec.baseErrorPercent,
            tokensPerSec = spec.baseTokensPerSec,
            diagnosticNote = "${spec.role} nominal within p99 SLA budget.",
        )
    }

    fun findSpec(id: String?): ServiceNodeSpec? = specs.firstOrNull { it.id == id }
}

object TopologyOrbitMath {
    private const val TWO_PI = (2.0 * PI).toFloat()

    fun initialAngles(specs: List<ServiceNodeSpec> = TopologyCatalog.specs): MutableMap<String, Float> =
        specs.associate { it.id to it.initialAngleRad }.toMutableMap()

    fun advanceAngles(
        angles: MutableMap<String, Float>,
        specs: List<ServiceNodeSpec>,
        deltaTimeSec: Float,
        paused: Boolean,
    ): Boolean {
        if (paused || deltaTimeSec <= 0f) return false
        val dt = deltaTimeSec.coerceAtMost(0.1f)
        for (spec in specs) {
            if (spec.orbitRadiusMeters <= 0f) continue
            var next = (angles[spec.id] ?: spec.initialAngleRad) + spec.angularSpeedRadPerSec * dt
            if (next >= TWO_PI) next -= TWO_PI
            angles[spec.id] = next
        }
        return true
    }

    fun positionFor(spec: ServiceNodeSpec, angleRad: Float): SpatialCoord3D {
        if (spec.orbitRadiusMeters <= 0f) return SpatialCoord3D(0f, 0.03f, 0f)
        val yOffset = if (spec.ringIndex == 2) 0.02f else -0.02f
        return SpatialCoord3D(
            x = spec.orbitRadiusMeters * cos(angleRad),
            y = yOffset,
            z = spec.orbitRadiusMeters * sin(angleRad),
        )
    }
}
