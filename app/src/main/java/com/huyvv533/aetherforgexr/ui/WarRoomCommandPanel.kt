package com.huyvv533.aetherforgexr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huyvv533.aetherforgexr.agent.WarRoomUiState
import com.huyvv533.aetherforgexr.domain.ChaosScenarioId
import com.huyvv533.aetherforgexr.domain.NodeHealth
import com.huyvv533.aetherforgexr.domain.ServiceNodeRuntime
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TitleBar

@Composable
fun WarRoomCommandPanel(
    uiState: WarRoomUiState,
    onInjectChaos: (ChaosScenarioId) -> Unit,
    onRunRca: () -> Unit,
    onExecuteFix: () -> Unit,
    onTogglePause: () -> Unit,
    onResetCluster: () -> Unit,
    onSelectNode: (String) -> Unit,
) {
    val azure = Color(0xFF0284C7)
    val solarAmber = Color(0xFFD97706)
    val emerald = Color(0xFF059669)
    val crimson = Color(0xFFDC2626)

    val slaColor = when {
        uiState.criticalCount > 0 -> crimson
        uiState.degradedCount > 0 -> solarAmber
        else -> emerald
    }

    Column(
        modifier = Modifier
            .size(width = 600.dp, height = 780.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xF7F8FAFC))
            .border(2.dp, Color(0xFFCBD5E1), RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TitleBar(
            title = {
                Text(
                    text = "AetherForge XR · Agentic SRE",
                    style = PicoTheme.typography.titleLarge,
                    color = Color(0xFF0F172A),
                )
            }
        )

        // Status + Live Telemetry Row
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    when {
                        uiState.criticalCount > 0 -> Color(0xFFFEE2E2)
                        uiState.degradedCount > 0 -> Color(0xFFFEF3C7)
                        else -> Color(0xFFDCFCE7)
                    }
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(
                text = uiState.statusBanner,
                fontSize = 13.sp,
                color = Color(0xFF0F172A),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KpiBadge(
                label = "Cluster SLA",
                value = "${"%.2f".format(uiState.clusterSlaPercent)}%",
                accent = slaColor,
                modifier = Modifier.weight(1f),
            )
            KpiBadge(
                label = "Nodes Healthy",
                value = "${uiState.healthyCount}/${uiState.nodes.size}",
                accent = slaColor,
                modifier = Modifier.weight(1f),
            )
            KpiBadge(
                label = "Avg Latency",
                value = "${uiState.averageLatencyMs} ms",
                accent = azure,
                modifier = Modifier.weight(1f),
            )
            KpiBadge(
                label = "Throughput",
                value = "${uiState.totalTokensPerSec} tok/s",
                accent = azure,
                modifier = Modifier.weight(1f),
            )
        }

        // Chaos Fault Injection Row
        Text(
            text = "1. Chaos Fault Injection",
            fontSize = 12.sp,
            color = Color(0xFF475569),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (scenario in ChaosScenarioId.entries) {
                val active = uiState.activeScenario == scenario && !uiState.remediated
                Button(
                    modifier = Modifier.weight(1f),
                    size = ButtonDefaults.Small,
                    onClick = { onInjectChaos(scenario) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (active) crimson else Color(0xFF1E293B),
                        contentColor = Color.White,
                    ),
                ) {
                    Text(
                        text = scenario.shortLabel,
                        fontSize = 12.sp,
                        maxLines = 1,
                        color = Color.White,
                    )
                }
            }
        }

        // Multi-Agent Actions & Simulation Controls
        Text(
            text = "2. Autonomous 4-Agent Remediation",
            fontSize = 12.sp,
            color = Color(0xFF475569),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                modifier = Modifier.weight(1f),
                size = ButtonDefaults.Small,
                onClick = onRunRca,
                colors = ButtonDefaults.buttonColors(
                    containerColor = azure,
                    contentColor = Color.White,
                ),
            ) {
                Text("Run 4-Agent RCA", fontSize = 12.sp, maxLines = 1, color = Color.White)
            }
            Button(
                modifier = Modifier.weight(1f),
                size = ButtonDefaults.Small,
                onClick = onExecuteFix,
                colors = ButtonDefaults.buttonColors(
                    containerColor = emerald,
                    contentColor = Color.White,
                ),
            ) {
                Text("Execute Autonomous Fix", fontSize = 12.sp, maxLines = 1, color = Color.White)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                modifier = Modifier.weight(1f),
                size = ButtonDefaults.Small,
                onClick = onTogglePause,
                colors = ButtonDefaults.buttonColors(
                    containerColor = solarAmber,
                    contentColor = Color.White,
                ),
            ) {
                Text(
                    text = if (uiState.isTelemetryPaused) "Resume Telemetry" else "Pause Telemetry",
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = Color.White,
                )
            }
            Button(
                modifier = Modifier.weight(1f),
                size = ButtonDefaults.Small,
                onClick = onResetCluster,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF475569),
                    contentColor = Color.White,
                ),
            ) {
                Text("Reset Cluster", fontSize = 12.sp, maxLines = 1, color = Color.White)
            }
        }

        // 8 Node Selector Buttons (4 rows x 2 columns so every service name is unclipped)
        Text(
            text = "3. Spatial Topology Nodes (Tap 3D sphere or button)",
            fontSize = 12.sp,
            color = Color(0xFF475569),
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (pair in uiState.nodes.chunked(2)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (node in pair) {
                        NodeSelectorButton(
                            node = node,
                            isSelected = node.spec.id == uiState.selectedNodeId,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectNode(node.spec.id) },
                        )
                    }
                }
            }
        }

        // Scrollable Node Inspector & 4-Agent Reasoning Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val selected = uiState.selectedNode
            if (selected != null) {
                Text(
                    text = "${selected.spec.name} [${selected.health.name}] · ${selected.latencyMs}ms · ${"%.2f".format(selected.errorPercent)}% err",
                    style = PicoTheme.typography.titleMedium,
                    color = when (selected.health) {
                        NodeHealth.CRITICAL -> crimson
                        NodeHealth.DEGRADED -> solarAmber
                        NodeHealth.HEALTHY -> azure
                    },
                )
                Text(
                    text = "${selected.spec.role} · ${selected.tokensPerSec} tok/s · ${selected.diagnosticNote}",
                    fontSize = 13.sp,
                    color = Color(0xFF334155),
                )
            }

            if (uiState.frontierAdvice != null) {
                val advice = uiState.frontierAdvice
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEFF6FF))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(text = advice.source, fontSize = 12.sp, color = azure)
                    Text(text = "Runbook: ${advice.runbookCommand}", fontSize = 12.sp, color = Color(0xFF0F172A))
                    Text(text = "Verify: ${advice.verificationMetric}", fontSize = 12.sp, color = emerald)
                }
            }

            for (step in uiState.agentTraces) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "${step.agentName} [${step.stage}] (${step.confidencePercent}% conf)",
                        fontSize = 12.sp,
                        color = azure,
                    )
                    Text(
                        text = step.finding,
                        fontSize = 12.sp,
                        color = Color(0xFF1E293B),
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiBadge(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(text = label, fontSize = 11.sp, color = Color(0xFF64748B))
        Text(text = value, fontSize = 14.sp, color = accent)
    }
}

@Composable
private fun NodeSelectorButton(
    node: ServiceNodeRuntime,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = when {
        node.health == NodeHealth.CRITICAL -> Color(0xFFDC2626)
        node.health == NodeHealth.DEGRADED -> Color(0xFFD97706)
        isSelected -> Color(0xFF0284C7)
        else -> Color(0xFFE2E8F0)
    }
    val fg = if (isSelected || node.health != NodeHealth.HEALTHY) Color.White else Color(0xFF0F172A)
    Button(
        modifier = modifier,
        size = ButtonDefaults.Small,
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
    ) {
        Text(text = node.spec.name, fontSize = 12.sp, maxLines = 1, color = fg)
    }
}
