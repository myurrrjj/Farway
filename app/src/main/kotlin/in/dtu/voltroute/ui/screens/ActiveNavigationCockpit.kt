package `in`.dtu.voltroute.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.dtu.voltroute.theme.ExpressiveCapsuleSlider
import `in`.dtu.voltroute.theme.VoltColors
import `in`.dtu.voltroute.ui.NavMode
import `in`.dtu.voltroute.ui.VoltRouteUiState
import `in`.dtu.voltroute.ui.components.InfoTopic
import `in`.dtu.voltroute.ui.components.MetricPill
import `in`.dtu.voltroute.ui.components.NativeRouteMap
import `in`.dtu.voltroute.ui.components.fmtDur
import kotlin.math.roundToInt

@Composable
fun ActiveNavigationCockpit(
    state: VoltRouteUiState,
    onCycleMapLayer: () -> Unit,
    onToggleTraffic: () -> Unit,
    onStopNav: () -> Unit,
    onToggleSimPause: () -> Unit,
    onSetSimSpeed: (Float) -> Unit,
    onToggleVoiceMute: () -> Unit,
    onToggleFollow: () -> Unit,
    onCalibrateLiveSoc: (Double) -> Unit,
    onResetLiveSoc: () -> Unit,
    onApplyDrift: () -> Unit,
    onReportPrimaryDown: () -> Unit,
    onOpenInfo: (InfoTopic) -> Unit
) {
    val plan = state.plan
    val remKm = ((plan?.totalDistanceKm ?: 0.0) - state.navProgressKm).coerceAtLeast(0.0)
    val remMin = (remKm / state.cruiseSpeed.toDouble().coerceAtLeast(30.0)) * 60.0
    val nextStop = plan?.stops?.firstOrNull { it.kmAlongRoute >= state.navProgressKm - 0.5 }
    val nextStep = plan?.steps?.firstOrNull { it.cumulativeKm > state.navProgressKm + 0.6 }
    var controlsExpanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        NativeRouteMap(
            plan = plan,
            mapLayer = state.mapLayer,
            showTraffic = state.showTrafficOverlay,
            puckCoord = state.navPuckCoord,
            followPuck = state.followPuck,
            isNavigating = true,
            onCycleLayer = onCycleMapLayer,
            onToggleTraffic = onToggleTraffic,
            onRecenter = onToggleFollow,
            modifier = Modifier.fillMaxSize()
        )

        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(22.dp),
            color = VoltColors.BannerGreen,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (state.navChargingActiveStop != null) Icons.Rounded.Bolt else Icons.Rounded.TurnRight,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.navBannerInstruction.ifBlank { "Continue on highway" },
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${state.navBannerRoad} · ${"%.1f".format(state.navNextManeuverDistKm)} km",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD0F4DF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (state.navChargingActiveStop != null) VoltColors.WarnAmber else Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            if (state.navChargingActiveStop != null) "CHARGING" else "CRUISING",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(onClick = onToggleVoiceMute, modifier = Modifier.size(34.dp)) {
                        Icon(
                            if (state.voiceMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = "Toggle voice",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (nextStep != null && state.navChargingActiveStop == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Then:", style = MaterialTheme.typography.labelSmall, color = Color(0xFFA7F3D0))
                        Text(
                            nextStep.instruction,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.size(66.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "${state.navCurrentSpeedKmh.roundToInt()}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("km/h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(12.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.97f),
            shadowElevation = 10.dp
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "${fmtDur(remMin)} · ${remKm.roundToInt()} km left",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            if (nextStop != null) "Next EV Stop: ${nextStop.station.name} (${(nextStop.kmAlongRoute - state.navProgressKm).coerceAtLeast(0.0).roundToInt()} km)"
                            else "Direct to ${plan?.destination?.name ?: "Destination"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = onStopNav,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Exit", style = MaterialTheme.typography.labelLarge)
                    }
                }

                state.navChargingActiveStop?.let { charging ->
                    val frac = ((state.navLiveSocPct - charging.arriveSocPct) /
                        (charging.departSocPct - charging.arriveSocPct).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Fast Charging at ${charging.station.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${state.navLiveSocPct.roundToInt()}% / ${charging.departSocPct.roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Live Battery", style = MaterialTheme.typography.labelMedium)
                            MetricPill(
                                text = if (state.navManualSocOverride) "Manual" else "Auto-Est",
                                containerColor = if (state.navManualSocOverride) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (state.navManualSocOverride) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = "Live battery info",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp).clickable { onOpenInfo(InfoTopic.AUTOJUDGE) }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.navManualSocOverride) {
                                Text(
                                    "Reset",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable(onClick = onResetLiveSoc)
                                )
                            }
                            Text(
                                "${state.navLiveSocPct.roundToInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    ExpressiveCapsuleSlider(
                        value = state.navLiveSocPct.toFloat(),
                        onValueChange = { onCalibrateLiveSoc(it.toDouble()) },
                        valueRange = 5f..100f
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { controlsExpanded = !controlsExpanded }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (state.navMode == NavMode.SIMULATING) "Controls · ${state.simSpeedMultiplier}× Sim" else "Live GPS Controls",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Icon(
                        if (controlsExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = controlsExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.navMode == NavMode.SIMULATING) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0.5f, 1f, 2f, 4f, 8f).forEach { sp ->
                                    val active = state.simSpeedMultiplier == sp
                                    Surface(
                                        onClick = { onSetSimSpeed(sp) },
                                        shape = CircleShape,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                "${if (sp < 1f) "0.5" else sp.toInt()}×",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (state.navMode == NavMode.SIMULATING) {
                                OutlinedButton(
                                    onClick = onToggleSimPause,
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(if (state.simPaused) "Resume" else "Pause", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            OutlinedButton(
                                onClick = onToggleFollow,
                                modifier = Modifier.weight(1f).height(38.dp),
                                shape = CircleShape,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(if (state.followPuck) "Following" else "Free Pan", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = onApplyDrift,
                                modifier = Modifier.weight(1f).height(38.dp),
                                shape = CircleShape,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("-6% Drift", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = onReportPrimaryDown,
                                modifier = Modifier.weight(1f).height(38.dp),
                                shape = CircleShape,
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Down", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
