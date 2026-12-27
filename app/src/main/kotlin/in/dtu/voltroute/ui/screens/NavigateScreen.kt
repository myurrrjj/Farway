package `in`.dtu.voltroute.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.dtu.voltroute.data.ChargingStation
import `in`.dtu.voltroute.theme.ExpressiveCapsuleSlider
import `in`.dtu.voltroute.theme.ExpressiveMotion
import `in`.dtu.voltroute.ui.NavMode
import `in`.dtu.voltroute.ui.VoltRouteUiState
import `in`.dtu.voltroute.ui.components.*
import kotlin.math.roundToInt

@Composable
fun NavigateScreen(
    state: VoltRouteUiState,
    onOpenRoutePicker: () -> Unit,
    onOpenGarage: () -> Unit,
    onOpenInsights: () -> Unit,
    onSelectVehicle: (String) -> Unit,
    onSwapEndpoints: () -> Unit,
    onUseMyLocation: () -> Unit,
    onToggleRoundTrip: () -> Unit,
    onSocChange: (Float) -> Unit,
    onToggleAvoidSingleGun: () -> Unit,
    onCycleMapLayer: () -> Unit,
    onToggleTraffic: () -> Unit,
    onStartGps: () -> Unit,
    onStartSim: () -> Unit,
    onStopNav: () -> Unit,
    onToggleSimPause: () -> Unit,
    onSetSimSpeed: (Float) -> Unit,
    onToggleVoiceMute: () -> Unit,
    onToggleFollow: () -> Unit,
    onCalibrateLiveSoc: (Double) -> Unit,
    onResetLiveSoc: () -> Unit,
    onApplyDrift: () -> Unit,
    onToggleStationOffline: (String) -> Unit,
    onReportPrimaryDown: () -> Unit,
    onResetOffline: () -> Unit,
    onOpenStationMaps: (ChargingStation) -> Unit,
    onOpenFullRouteMaps: () -> Unit,
    onOpenInfo: (InfoTopic) -> Unit
) {
    if (state.navMode != NavMode.IDLE) {
        ActiveNavigationCockpit(
            state = state,
            onCycleMapLayer = onCycleMapLayer,
            onToggleTraffic = onToggleTraffic,
            onStopNav = onStopNav,
            onToggleSimPause = onToggleSimPause,
            onSetSimSpeed = onSetSimSpeed,
            onToggleVoiceMute = onToggleVoiceMute,
            onToggleFollow = onToggleFollow,
            onCalibrateLiveSoc = onCalibrateLiveSoc,
            onResetLiveSoc = onResetLiveSoc,
            onApplyDrift = onApplyDrift,
            onReportPrimaryDown = onReportPrimaryDown,
            onOpenInfo = onOpenInfo
        )
        return
    }

    val plan = state.plan
    var sheetExpanded by remember { mutableStateOf(false) }
    var vehicleMenuOpen by remember { mutableStateOf(false) }
    val mapFraction by animateFloatAsState(
        targetValue = if (sheetExpanded) 0.16f else 0.36f,
        animationSpec = ExpressiveMotion.spatialDefault(),
        label = "map_split_fraction"
    )
    val garageVehicles = state.garageVehicleIds.mapNotNull { id -> state.vehicles.firstOrNull { it.id == id } }
        .ifEmpty { state.vehicles.take(4) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val mapHeight = maxHeight * mapFraction

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(mapHeight + 22.dp)
                .align(Alignment.TopCenter)
        ) {
            NativeRouteMap(
                plan = plan,
                mapLayer = state.mapLayer,
                showTraffic = state.showTrafficOverlay,
                puckCoord = null,
                followPuck = false,
                isNavigating = false,
                onCycleLayer = onCycleMapLayer,
                onToggleTraffic = onToggleTraffic,
                onRecenter = {},
                modifier = Modifier.fillMaxSize()
            )
            if (state.loading) {
                LinearProgressIndicator(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(3.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(top = mapHeight)
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { sheetExpanded = !sheetExpanded }
                        .padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "plan_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Plan a trip",
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.7).sp
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    onClick = onToggleRoundTrip,
                                    shape = CircleShape,
                                    color = if (state.isRoundTrip) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Repeat,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = if (state.isRoundTrip) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            if (state.isRoundTrip) "Round-Trip" else "One-Way",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (state.isRoundTrip) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onOpenInfo(InfoTopic.ROUNDTRIP) }, modifier = Modifier.size(32.dp)) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        contentDescription = "Round trip info",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "route_fields") {
                        RouteFieldsBox(
                            originName = state.origin.name,
                            destName = state.destination.name,
                            onOpenRoutePicker = onOpenRoutePicker,
                            onUseMyLocation = onUseMyLocation,
                            onSwapEndpoints = onSwapEndpoints
                        )
                    }

                    if (plan != null) {
                        item(key = "hero_eta") {
                            HeroEtaCard(
                                plan = plan,
                                darkTheme = state.darkTheme,
                                onOpenInsights = onOpenInsights
                            )
                        }
                    }

                    item(key = "quick_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        onClick = { vehicleMenuOpen = true },
                                        shape = RoundedCornerShape(17.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth().height(52.dp)
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.ElectricCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                            Text(
                                                state.selectedVehicle.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = vehicleMenuOpen,
                                        onDismissRequest = { vehicleMenuOpen = false }
                                    ) {
                                        garageVehicles.forEach { ev ->
                                            DropdownMenuItem(
                                                text = { Text("${ev.name} (${ev.battery} kWh)") },
                                                onClick = {
                                                    onSelectVehicle(ev.id)
                                                    vehicleMenuOpen = false
                                                }
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Manage all 28 EVs in Garage →", fontWeight = FontWeight.Bold) },
                                            onClick = {
                                                vehicleMenuOpen = false
                                                onOpenGarage()
                                            }
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onOpenGarage,
                                    shape = RoundedCornerShape(17.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Tune, contentDescription = "Vehicle preferences", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Starting battery", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${state.startSoc.roundToInt()}%",
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                ExpressiveCapsuleSlider(
                                    value = state.startSoc,
                                    onValueChange = onSocChange,
                                    valueRange = 15f..100f
                                )
                            }
                        }
                    }

                    if (state.errorMsg != null) {
                        item(key = "error_banner") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    state.errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    if (plan != null) {
                        if (plan.warningMessage != null) {
                            item(key = "warning_banner") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Row(
                                        Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
                                        Text(plan.warningMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                    }
                                }
                            }
                        }

                        if (plan.stops.isNotEmpty()) {
                            item(key = "stops_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Charging stops", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                                    if (state.offlineStationIds.isNotEmpty()) {
                                        Text(
                                            "Restore ${state.offlineStationIds.size} offline",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.clickable(onClick = onResetOffline)
                                        )
                                    } else {
                                        Text(
                                            "${plan.ambientTempC.roundToInt()}°C · ${plan.energyBreakdown.whPerKm.roundToInt()} Wh/km",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            items(plan.stops.size, key = { idx -> "${plan.stops[idx].station.id}_${plan.stops[idx].isReturnLeg}_$idx" }) { idx ->
                                ExpandableStopAccordion(
                                    index = idx + 1,
                                    stop = plan.stops[idx],
                                    darkTheme = state.darkTheme,
                                    onOpenMaps = onOpenStationMaps,
                                    onMarkDown = onToggleStationOffline
                                )
                            }
                        } else {
                            item(key = "direct_reach") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                ) {
                                    Row(
                                        Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            "No charging stops needed. Arrive with ${plan.arrivalSocPct.roundToInt()}% battery.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "soc_sparkline") {
                            SocElevationSparkline(
                                points = plan.socProfile,
                                reservePct = state.minReserveSoc.toDouble(),
                                totalKm = plan.totalDistanceKm
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onStartGps,
                        enabled = plan != null,
                        modifier = Modifier.weight(1.24f).height(52.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Navigate", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(
                        onClick = onStartSim,
                        enabled = plan != null,
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Simulate", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Surface(
                        onClick = onOpenFullRouteMaps,
                        enabled = plan != null,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = "Open in Google Maps", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
