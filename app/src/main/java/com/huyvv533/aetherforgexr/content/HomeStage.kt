package com.huyvv533.aetherforgexr.content

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.huyvv533.aetherforgexr.agent.AgenticWarRoomEngine
import com.huyvv533.aetherforgexr.agent.WarRoomUiState
import com.huyvv533.aetherforgexr.domain.NodeHealth
import com.huyvv533.aetherforgexr.domain.TopologyCatalog
import com.huyvv533.aetherforgexr.domain.TopologyOrbitMath
import com.huyvv533.aetherforgexr.ui.WarRoomCommandPanel
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.AccessibilityComponent
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.event.SceneEvents
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.content.setAccessibilityActions
import com.pico.spatial.ui.foundation.gesture.SpatialPointerInfo
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialPointerEvent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val COMMAND_PANEL_ID = "war_room_command_panel"

private class TopologyStageHandles(
    val rootEntity: Entity = Entity(),
    val nodeEntities: MutableMap<String, Entity> = mutableMapOf(),
    val nodeMaterials: MutableMap<String, PhysicallyBasedMaterial> = mutableMapOf(),
    val nodeIdByEntityId: MutableMap<Long, String> = mutableMapOf(),
    val ringMaterials: MutableList<UnlitMaterial> = mutableListOf(),
    val pulseEntities: MutableList<Pair<Entity, Float>> = mutableListOf(),
    val angles: MutableMap<String, Float> = TopologyOrbitMath.initialAngles(),
)

@Composable
fun HomeStage() {
    var uiState by remember { mutableStateOf(WarRoomUiState()) }
    val stateRef = remember { mutableStateOf(uiState) }
    stateRef.value = uiState

    val context = LocalContext.current
    val density = LocalDensity.current
    val panelSizePx = remember(density) {
        with(density) { IntSize(600.dp.roundToPx(), 780.dp.roundToPx()) }
    }
    val handles = remember { TopologyStageHandles() }
    val updateSub = remember { mutableStateOf<Cancellable?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            updateSub.value?.cancel()
            updateSub.value = null
            handles.rootEntity.destroy(true)
        }
    }

    val syncVisualHealth: (WarRoomUiState) -> Unit = { current ->
        for (node in current.nodes) {
            val isSelected = node.spec.id == current.selectedNodeId
            val (base, emissive) = colorsForHealth(node.health, node.spec.ringIndex == 0, isSelected)
            handles.nodeMaterials[node.spec.id]?.apply {
                setBaseColor(base)
                setEmissiveColor(emissive)
                setRoughness(if (isSelected) 0.16f else 0.36f)
            }
            handles.nodeEntities[node.spec.id]?.components?.get<TransformComponent>()?.apply {
                val scale = when {
                    isSelected -> 1.38f
                    node.health == NodeHealth.CRITICAL -> 1.24f
                    else -> 1.0f
                }
                scaleVector = Vector3(scale, scale, scale)
            }
        }
        val ringColor = when {
            current.criticalCount > 0 -> Color4(0.95f, 0.25f, 0.25f, 0.90f)
            current.degradedCount > 0 -> Color4(0.96f, 0.68f, 0.15f, 0.85f)
            else -> Color4(0.14f, 0.72f, 0.96f, 0.85f)
        }
        for (ringMat in handles.ringMaterials) {
            ringMat.setBaseColor(ringColor)
        }
    }

    SpatialView(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectSpatialPointerEvent(
                    context = context,
                    targetedToEntity = TargetEntity.any(),
                    onEvent = { events: List<SpatialPointerInfo> ->
                        val first = events.firstOrNull() ?: return@detectSpatialPointerEvent false
                        val hit = first.targetedEntity
                        if (first.isDownEvent() && hit != null) {
                            val nodeId = handles.nodeIdByEntityId[hit.id]
                            if (nodeId != null) {
                                val next = AgenticWarRoomEngine.selectNode(stateRef.value, nodeId, via3D = true)
                                uiState = next
                                syncVisualHealth(next)
                                return@detectSpatialPointerEvent true
                            }
                        }
                        false
                    },
                )
            },
        attachments = {
            AttachmentPanel(id = COMMAND_PANEL_ID, size = panelSizePx) {
                WarRoomCommandPanel(
                    uiState = uiState,
                    onInjectChaos = { scenario ->
                        val next = AgenticWarRoomEngine.injectChaos(uiState, scenario)
                        uiState = next
                        syncVisualHealth(next)
                    },
                    onRunRca = {
                        val next = AgenticWarRoomEngine.runFourAgentRca(uiState)
                        uiState = next
                        syncVisualHealth(next)
                    },
                    onExecuteFix = {
                        val next = AgenticWarRoomEngine.executeAutonomousFix(uiState)
                        uiState = next
                        syncVisualHealth(next)
                    },
                    onTogglePause = {
                        val next = AgenticWarRoomEngine.toggleTelemetryPause(uiState)
                        uiState = next
                    },
                    onResetCluster = {
                        val next = AgenticWarRoomEngine.resetCluster(uiState)
                        uiState = next
                        syncVisualHealth(next)
                    },
                    onSelectNode = { nodeId ->
                        val next = AgenticWarRoomEngine.selectNode(uiState, nodeId, via3D = false)
                        uiState = next
                        syncVisualHealth(next)
                    },
                )
            }
        },
        update = { _, _ ->
            syncVisualHealth(uiState)
        },
    ) { content: SpatialViewContent, attachments ->
        handles.rootEntity.apply {
            setName("AetherTopologyRoot")
            components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(-0.48f, 1.42f, -2.32f))
                setEulerAngles(EulerAngles(pitch = 24f, yaw = 0f, roll = 0f))
            }
        }

        val keyLight = Entity().apply {
            setName("WarRoomKeyLight")
            components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(0.4f, 2.7f, -0.5f))
                setEulerAngles(EulerAngles(pitch = -35f, yaw = 20f, roll = 0f))
            }
            components.set(
                DirectionalLightComponent(
                    color = Color4(0.95f, 0.98f, 1.0f, 1.0f),
                    intensity = 2400f,
                    castsShadowEnabled = false,
                )
            )
        }
        content.addEntity(keyLight)

        // Two horizontal XZ torus topology rings (inner agent plane & outer compute/vector tier)
        for (radius in listOf(0.30f, 0.56f)) {
            val mat = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                setBaseColor(Color4(0.14f, 0.72f, 0.96f, 0.85f))
            }
            handles.ringMaterials.add(mat)
            val ring = ModelEntity(
                MeshResource.createTorus(
                    outerRingRadius = radius + 0.0035f,
                    innerRingRadius = radius - 0.0035f,
                ),
                mat,
            ).apply {
                setName("TopologyRing_$radius")
            }
            handles.rootEntity.addChild(ring)
        }

        // Fast-moving telemetry packet beads orbiting the two topology rings
        val pulseMat = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1.0f, 0.84f, 0.24f, 1.0f))
        }
        val packetConfigs = listOf(0.30f to 0f, 0.30f to PI.toFloat(), 0.56f to 0.8f, 0.56f to 3.9f)
        for ((idx, cfg) in packetConfigs.withIndex()) {
            val (r, startAngle) = cfg
            val bead = ModelEntity(MeshResource.createSphere(0.014f), pulseMat).apply {
                setName("TelemetryPulse_$idx")
                components[TransformComponent::class.java]?.setPosition(
                    Vector3(r * cos(startAngle), 0f, r * sin(startAngle))
                )
            }
            handles.rootEntity.addChild(bead)
            handles.pulseEntities.add(bead to startAngle)
        }

        // 8 Interactive AI/Cloud Service Nodes
        for (node in stateRef.value.nodes) {
            val spec = node.spec
            val (base, emissive) = colorsForHealth(node.health, spec.ringIndex == 0, spec.id == uiState.selectedNodeId)
            val mat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                setBaseColor(base)
                setEmissiveColor(emissive)
                setRoughness(0.36f)
                setMetallic(0.18f)
            }
            val startPos = TopologyOrbitMath.positionFor(spec, handles.angles.getValue(spec.id))
            val hitRadius = (spec.nodeRadiusMeters * 1.55f).coerceAtLeast(0.055f)
            val entity = ModelEntity(MeshResource.createSphere(spec.nodeRadiusMeters), mat).apply {
                setName("Node_${spec.id}")
                components[TransformComponent::class.java]?.setPosition(
                    Vector3(startPos.x, startPos.y, startPos.z)
                )
                components.set(InteractableComponent())
                components.set(
                    CollisionComponent(
                        collisionShape = listOf(ShapeResource.createSphere(hitRadius)),
                        physicsMaterial = PhysicsMaterialResource(),
                    )
                )
                components.set(
                    AccessibilityComponent(
                        label = spec.name,
                        value = "${node.health.name} · ${node.latencyMs}ms",
                    )
                )
            }

            if (spec.ringIndex == 0) {
                val haloMat = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color4(0.98f, 0.78f, 0.20f, 1.0f))
                }
                val halo = ModelEntity(
                    MeshResource.createTorus(spec.nodeRadiusMeters * 1.65f, spec.nodeRadiusMeters * 1.42f),
                    haloMat,
                ).apply {
                    setName("OrchestratorHalo")
                    components[TransformComponent::class.java]?.setEulerAngles(
                        EulerAngles(pitch = 22f, yaw = 0f, roll = 15f)
                    )
                }
                entity.addChild(halo)
            }

            handles.rootEntity.addChild(entity)
            handles.nodeEntities[spec.id] = entity
            handles.nodeMaterials[spec.id] = mat
            handles.nodeIdByEntityId[entity.id] = spec.id

            content.setAccessibilityActions(entity, "node_${spec.id}") {
                onClick(label = "Inspect ${spec.name}") {
                    val next = AgenticWarRoomEngine.selectNode(stateRef.value, spec.id, via3D = true)
                    uiState = next
                    syncVisualHealth(next)
                    true
                }
            }
        }

        content.addEntity(handles.rootEntity)

        // Position readable 2D Command Deck cleanly beside the 3D topology stage
        attachments.entity(COMMAND_PANEL_ID)?.let { panelEntity ->
            panelEntity.setName("WarRoomCommandPanel")
            panelEntity.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(0.76f, 1.48f, -2.16f))
                setEulerAngles(EulerAngles(pitch = 0f, yaw = -14f, roll = 0f))
                scaleVector = Vector3(1.42f, 1.42f, 1.42f)
            }
            content.addEntity(panelEntity)
        }

        var packetPhase = 0f
        updateSub.value?.cancel()
        updateSub.value = content.subscribe(SceneEvents.Update::class.java) { event ->
            val current = stateRef.value
            val moved = TopologyOrbitMath.advanceAngles(
                angles = handles.angles,
                specs = TopologyCatalog.specs,
                deltaTimeSec = event.deltaTime,
                paused = current.isTelemetryPaused,
            )
            if (moved) {
                packetPhase += event.deltaTime.coerceAtMost(0.1f) * 1.45f
                for (spec in TopologyCatalog.specs) {
                    if (spec.orbitRadiusMeters <= 0f) continue
                    val p = TopologyOrbitMath.positionFor(spec, handles.angles.getValue(spec.id))
                    handles.nodeEntities[spec.id]?.components?.get<TransformComponent>()?.setPosition(
                        Vector3(p.x, p.y, p.z)
                    )
                }
                for ((idx, pair) in handles.pulseEntities.withIndex()) {
                    val (bead, startAngle) = pair
                    val r = if (idx < 2) 0.30f else 0.56f
                    val ang = startAngle - packetPhase
                    bead.components[TransformComponent::class.java]?.setPosition(
                        Vector3(r * cos(ang), 0f, r * sin(ang))
                    )
                }
            }
        }
    }
}

private fun colorsForHealth(
    health: NodeHealth,
    isCore: Boolean,
    isSelected: Boolean,
): Pair<Color4, Color4> {
    val boost = if (isSelected) 0.85f else 0.30f
    return when (health) {
        NodeHealth.CRITICAL ->
            Color4(0.95f, 0.22f, 0.24f, 1.0f) to Color4(0.95f * boost, 0.16f * boost, 0.18f * boost, 1.0f)

        NodeHealth.DEGRADED ->
            Color4(0.96f, 0.65f, 0.12f, 1.0f) to Color4(0.96f * boost, 0.58f * boost, 0.08f * boost, 1.0f)

        NodeHealth.HEALTHY -> if (isCore) {
            Color4(0.12f, 0.78f, 0.96f, 1.0f) to Color4(0.10f * boost, 0.75f * boost, 0.95f * boost, 1.0f)
        } else {
            Color4(0.08f, 0.78f, 0.58f, 1.0f) to Color4(0.06f * boost, 0.75f * boost, 0.54f * boost, 1.0f)
        }
    }
}
