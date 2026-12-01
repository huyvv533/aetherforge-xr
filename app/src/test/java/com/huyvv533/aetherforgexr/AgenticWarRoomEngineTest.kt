package com.huyvv533.aetherforgexr

import com.huyvv533.aetherforgexr.agent.AgenticWarRoomEngine
import com.huyvv533.aetherforgexr.agent.FrontierModelAdvisor
import com.huyvv533.aetherforgexr.agent.FrontierModelConfig
import com.huyvv533.aetherforgexr.agent.WarRoomUiState
import com.huyvv533.aetherforgexr.domain.ChaosScenarioId
import com.huyvv533.aetherforgexr.domain.NodeHealth
import com.huyvv533.aetherforgexr.domain.TopologyCatalog
import com.huyvv533.aetherforgexr.domain.TopologyOrbitMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgenticWarRoomEngineTest {

    @Test
    fun initialTopologyHasEightHealthyNodesAndNominalSla() {
        val state = WarRoomUiState()
        assertEquals(8, state.nodes.size)
        assertEquals(8, state.healthyCount)
        assertEquals(0, state.criticalCount)
        assertEquals(0, state.degradedCount)
        assertEquals(99.98, state.clusterSlaPercent, 0.01)
    }

    @Test
    fun chaosInjectionCascadesDegradationAcrossAllThreeScenarios() {
        for (scenario in ChaosScenarioId.entries) {
            val degraded = AgenticWarRoomEngine.injectChaos(WarRoomUiState(), scenario)
            assertEquals(scenario, degraded.activeScenario)
            assertEquals(scenario.rootNodeId, degraded.selectedNodeId)
            assertEquals(1, degraded.criticalCount)
            assertTrue("Expected downstream degraded nodes for $scenario", degraded.degradedCount >= 2)
            assertTrue("Expected SLA drop under $scenario", degraded.clusterSlaPercent < 95.0)
            val root = degraded.nodes.first { it.spec.id == scenario.rootNodeId }
            assertEquals(NodeHealth.CRITICAL, root.health)
        }
    }

    @Test
    fun fourAgentRcaAndAutonomousFixRestoreFullHealthAndSla() {
        val incident = AgenticWarRoomEngine.injectChaos(
            WarRoomUiState(),
            ChaosScenarioId.VECTOR_CASCADE,
        )
        val rca = AgenticWarRoomEngine.runFourAgentRca(incident)
        assertTrue(rca.rcaExecuted)
        assertFalse(rca.remediated)
        assertEquals(4, rca.agentTraces.size)
        assertNotNull(rca.frontierAdvice)
        assertTrue(rca.frontierAdvice!!.runbookCommand.contains("hnsw"))

        val healed = AgenticWarRoomEngine.executeAutonomousFix(rca)
        assertTrue(healed.remediated)
        assertEquals(8, healed.healthyCount)
        assertEquals(0, healed.criticalCount)
        assertEquals(0, healed.degradedCount)
        assertEquals(99.98, healed.clusterSlaPercent, 0.01)
        assertEquals("HEALED", healed.agentTraces.last().stage)

        val reset = AgenticWarRoomEngine.resetCluster(healed)
        assertNull(reset.activeScenario)
        assertFalse(reset.remediated)
    }

    @Test
    fun frontierAdvisorParsesLiveJsonAndFallsBackGracefullyOffline() {
        val validJson =
            """{"rootCause":"HNSW compaction lock","runbookCommand":"promote read-replica","verificationMetric":"p99 < 25ms"}"""
        val live = FrontierModelAdvisor.advise(
            scenario = ChaosScenarioId.TOKEN_STORM,
            config = FrontierModelConfig(endpointUrl = "https://example.invalid/v1", apiKey = "k"),
            httpPost = { _, _, _ -> validJson },
        )
        assertEquals("HNSW compaction lock", live.rootCause)
        assertEquals("promote read-replica", live.runbookCommand)

        val fallback = FrontierModelAdvisor.advise(
            scenario = ChaosScenarioId.TOKEN_STORM,
            config = FrontierModelConfig(endpointUrl = "https://example.invalid/v1", apiKey = "k"),
            httpPost = { _, _, _ -> throw RuntimeException("network timeout") },
        )
        assertTrue(fallback.source.contains("Offline"))
        assertTrue(fallback.runbookCommand.contains("inference-gpu"))
    }

    @Test
    fun spatialOrbitsAdvanceUnlessPausedAndSelectionSwitchesCleanly() {
        val angles = TopologyOrbitMath.initialAngles()
        val before = angles.getValue("vector_memory")
        assertTrue(TopologyOrbitMath.advanceAngles(angles, TopologyCatalog.specs, 0.05f, paused = false))
        assertTrue(angles.getValue("vector_memory") > before)

        val after = angles.getValue("vector_memory")
        assertFalse(TopologyOrbitMath.advanceAngles(angles, TopologyCatalog.specs, 0.05f, paused = true))
        assertEquals(after, angles.getValue("vector_memory"), 0.0001f)

        val selected = AgenticWarRoomEngine.selectNode(WarRoomUiState(), "inference_gpu", via3D = true)
        assertEquals("inference_gpu", selected.selectedNodeId)
        assertTrue(selected.statusBanner.contains("Inference GPU"))
    }
}
