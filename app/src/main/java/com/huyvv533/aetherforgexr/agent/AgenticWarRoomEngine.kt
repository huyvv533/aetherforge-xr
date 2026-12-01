package com.huyvv533.aetherforgexr.agent

import com.huyvv533.aetherforgexr.domain.AgentTraceStep
import com.huyvv533.aetherforgexr.domain.ChaosScenarioId
import com.huyvv533.aetherforgexr.domain.FrontierAdvice
import com.huyvv533.aetherforgexr.domain.NodeHealth
import com.huyvv533.aetherforgexr.domain.ServiceNodeRuntime
import com.huyvv533.aetherforgexr.domain.TopologyCatalog
import kotlin.math.roundToInt

data class WarRoomUiState(
    val nodes: List<ServiceNodeRuntime> = TopologyCatalog.initialNodes(),
    val selectedNodeId: String? = "orchestrator",
    val activeScenario: ChaosScenarioId? = null,
    val rcaExecuted: Boolean = false,
    val remediated: Boolean = false,
    val isTelemetryPaused: Boolean = false,
    val agentTraces: List<AgentTraceStep> = defaultHealthyTraces(),
    val frontierAdvice: FrontierAdvice? = null,
    val statusBanner: String = "Cluster nominal · All 8 spatial nodes passing p99 SLA",
) {
    val selectedNode: ServiceNodeRuntime?
        get() = nodes.firstOrNull { it.spec.id == selectedNodeId }

    val healthyCount: Int
        get() = nodes.count { it.health == NodeHealth.HEALTHY }

    val degradedCount: Int
        get() = nodes.count { it.health == NodeHealth.DEGRADED }

    val criticalCount: Int
        get() = nodes.count { it.health == NodeHealth.CRITICAL }

    val averageLatencyMs: Int
        get() = if (nodes.isEmpty()) 0 else nodes.map { it.latencyMs }.average().roundToInt()

    val totalTokensPerSec: Int
        get() = nodes.sumOf { it.tokensPerSec }

    val clusterSlaPercent: Double
        get() {
            val penalty = (criticalCount * 4.15) + (degradedCount * 1.45)
            return (99.98 - penalty).coerceIn(50.0, 99.98)
        }
}

private fun defaultHealthyTraces(): List<AgentTraceStep> = listOf(
    AgentTraceStep(
        agentName = "Sentinel Agent",
        stage = "WATCHING",
        finding = "Streaming OTel spans across 8 spatial services · 0 SLA breaches detected.",
        confidencePercent = 99,
    ),
    AgentTraceStep(
        agentName = "CanaryHealer",
        stage = "STANDBY",
        finding = "Autonomous rollback guardrails armed. Inject a chaos scenario to test 4-agent RCA.",
        confidencePercent = 99,
    ),
)

object AgenticWarRoomEngine {

    fun selectNode(state: WarRoomUiState, nodeId: String, via3D: Boolean): WarRoomUiState {
        val node = state.nodes.firstOrNull { it.spec.id == nodeId } ?: return state
        val source = if (via3D) "3D ray select" else "Inspector"
        return state.copy(
            selectedNodeId = node.spec.id,
            statusBanner = "Inspecting ${node.spec.name} (${node.health.name}) via $source",
        )
    }

    fun toggleTelemetryPause(state: WarRoomUiState): WarRoomUiState {
        val nextPaused = !state.isTelemetryPaused
        return state.copy(
            isTelemetryPaused = nextPaused,
            statusBanner = if (nextPaused) {
                "Telemetry simulation paused · Constellation frozen for inspection"
            } else {
                "Telemetry simulation resumed · Live pulses active"
            },
        )
    }

    fun injectChaos(state: WarRoomUiState, scenario: ChaosScenarioId): WarRoomUiState {
        val secondaryIds: Set<String>
        val warningIds: Set<String>

        when (scenario) {
            ChaosScenarioId.VECTOR_CASCADE -> {
                secondaryIds = setOf("planner_agent", "orchestrator")
                warningIds = setOf("inference_gpu", "edge_ingress")
            }

            ChaosScenarioId.TOKEN_STORM -> {
                secondaryIds = setOf("executor_agent", "planner_agent")
                warningIds = setOf("edge_ingress", "orchestrator")
            }

            ChaosScenarioId.KEY_DRIFT -> {
                secondaryIds = setOf("edge_ingress", "executor_agent")
                warningIds = setOf("orchestrator", "telemetry_bus")
            }
        }

        val updatedNodes = state.nodes.map { node ->
            when (node.spec.id) {
                scenario.rootNodeId -> node.copy(
                    health = NodeHealth.CRITICAL,
                    latencyMs = node.spec.baseLatencyMs * 24,
                    errorPercent = 28.4f,
                    tokensPerSec = (node.spec.baseTokensPerSec * 0.25f).roundToInt(),
                    diagnosticNote = "ROOT FAULT: ${scenario.summary}",
                )

                in secondaryIds -> node.copy(
                    health = NodeHealth.DEGRADED,
                    latencyMs = node.spec.baseLatencyMs * 8,
                    errorPercent = 9.6f,
                    tokensPerSec = (node.spec.baseTokensPerSec * 0.55f).roundToInt(),
                    diagnosticNote = "Cascading backpressure from ${scenario.rootNodeId}.",
                )

                in warningIds -> node.copy(
                    health = NodeHealth.DEGRADED,
                    latencyMs = node.spec.baseLatencyMs * 3,
                    errorPercent = 2.8f,
                    tokensPerSec = (node.spec.baseTokensPerSec * 0.80f).roundToInt(),
                    diagnosticNote = "Elevated retry queue observed by Telemetry Bus.",
                )

                else -> node.copy(
                    health = NodeHealth.HEALTHY,
                    latencyMs = node.spec.baseLatencyMs,
                    errorPercent = node.spec.baseErrorPercent,
                    tokensPerSec = node.spec.baseTokensPerSec,
                    diagnosticNote = "${node.spec.role} nominal.",
                )
            }
        }

        val rootSpec = TopologyCatalog.findSpec(scenario.rootNodeId)!!
        val sentinelAlert = listOf(
            AgentTraceStep(
                agentName = "1. Sentinel",
                stage = "ALERT",
                finding = "${scenario.title} breached p99 latency on ${rootSpec.name} (${rootSpec.baseLatencyMs * 24} ms).",
                confidencePercent = 98,
            ),
            AgentTraceStep(
                agentName = "2. CausalTracer",
                stage = "TRACING",
                finding = "Blast radius detected: ${rootSpec.name} -> ${secondaryIds.joinToString(", ")}. Tap 'Run 4-Agent RCA' or 'Execute Autonomous Fix'.",
                confidencePercent = 94,
            ),
        )

        return state.copy(
            nodes = updatedNodes,
            selectedNodeId = scenario.rootNodeId,
            activeScenario = scenario,
            rcaExecuted = false,
            remediated = false,
            agentTraces = sentinelAlert,
            frontierAdvice = null,
            statusBanner = "INCIDENT ACTIVE: ${scenario.title} (Root: ${rootSpec.name})",
        )
    }

    fun runFourAgentRca(
        state: WarRoomUiState,
        frontierConfig: FrontierModelConfig = FrontierModelConfig(),
    ): WarRoomUiState {
        val scenario = state.activeScenario
            ?: return state.copy(
                rcaExecuted = true,
                agentTraces = listOf(
                    AgentTraceStep(
                        agentName = "1. Sentinel",
                        stage = "SCAN",
                        finding = "Full-mesh health probe across 8 nodes confirmed zero anomalies.",
                        confidencePercent = 99,
                    ),
                    AgentTraceStep(
                        agentName = "2. CausalTracer",
                        stage = "CLEAN",
                        finding = "All DAG edges (Ingress -> Orchestrator -> Agents -> GPU/Vector) within nominal bounds.",
                        confidencePercent = 99,
                    ),
                ),
                statusBanner = "4-Agent Audit complete · Cluster 100% healthy",
            )

        val advice = FrontierModelAdvisor.advise(scenario, frontierConfig)
        val rootSpec = TopologyCatalog.findSpec(scenario.rootNodeId)!!
        val fullPipeline = listOf(
            AgentTraceStep(
                agentName = "1. Sentinel",
                stage = "DETECTED",
                finding = "Anomaly spike localized on ${rootSpec.name}; SLA dropped to ${"%.2f".format(state.clusterSlaPercent)}%.",
                confidencePercent = 98,
            ),
            AgentTraceStep(
                agentName = "2. CausalTracer",
                stage = "ROOT_CAUSE",
                finding = advice.rootCause,
                confidencePercent = 96,
            ),
            AgentTraceStep(
                agentName = "3. RunbookArchitect",
                stage = "SYNTHESIZED",
                finding = "Generated reversible canary fix: ${advice.runbookCommand}",
                confidencePercent = 95,
            ),
            AgentTraceStep(
                agentName = "4. CanaryHealer",
                stage = "READY_TO_HEAL",
                finding = "Pre-flight safety check passed. Target verification: ${advice.verificationMetric}",
                confidencePercent = 97,
            ),
        )

        return state.copy(
            rcaExecuted = true,
            agentTraces = fullPipeline,
            frontierAdvice = advice,
            statusBanner = "4-Agent RCA Complete · Root cause: ${rootSpec.name} · Fix staged",
        )
    }

    fun executeAutonomousFix(
        state: WarRoomUiState,
        frontierConfig: FrontierModelConfig = FrontierModelConfig(),
    ): WarRoomUiState {
        val rcaState = if (state.rcaExecuted && state.frontierAdvice != null) {
            state
        } else {
            runFourAgentRca(state, frontierConfig)
        }
        val scenario = rcaState.activeScenario
            ?: return rcaState.copy(statusBanner = "No active incident — cluster already at 99.98% SLA")

        val healedNodes = TopologyCatalog.initialNodes().map { node ->
            if (node.spec.id == scenario.rootNodeId) {
                node.copy(
                    diagnosticNote = "AUTO-HEALED by CanaryHealer (${rcaState.frontierAdvice?.verificationMetric ?: "SLA restored"}).",
                )
            } else {
                node.copy(diagnosticNote = "${node.spec.role} recovered · p99 nominal.")
            }
        }

        val healedTraces = rcaState.agentTraces.dropLast(1) + AgentTraceStep(
            agentName = "4. CanaryHealer",
            stage = "HEALED",
            finding = "Executed runbook on ${TopologyCatalog.findSpec(scenario.rootNodeId)?.name}; canary 100% green -> SLA 99.98%.",
            confidencePercent = 99,
        )

        return rcaState.copy(
            nodes = healedNodes,
            remediated = true,
            agentTraces = healedTraces,
            statusBanner = "SELF-HEALED: ${scenario.title} mitigated · SLA 99.98%",
        )
    }

    fun resetCluster(state: WarRoomUiState): WarRoomUiState =
        WarRoomUiState(isTelemetryPaused = state.isTelemetryPaused)
}
