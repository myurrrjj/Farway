package `in`.dtu.voltroute.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.dtu.voltroute.data.EvVehicle
import `in`.dtu.voltroute.data.TrafficMode
import `in`.dtu.voltroute.engine.PlannerParams
import `in`.dtu.voltroute.engine.VoltRouteEngine
import `in`.dtu.voltroute.theme.ExpressiveCapsuleSlider
import `in`.dtu.voltroute.theme.VoltColors
import `in`.dtu.voltroute.ui.VoltRouteUiState
import `in`.dtu.voltroute.ui.components.InfoTopic
import `in`.dtu.voltroute.ui.components.MetricPill
import `in`.dtu.voltroute.ui.components.MetricPillRow
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleScreen(
    state: VoltRouteUiState,
    onSelectVehicle: (String) -> Unit,
    onAddVehicleToGarage: (String) -> Unit,
    onRemoveVehicleFromGarage: (String) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onReserveChange: (Float) -> Unit,
    onDrivingStyleChange: (Float) -> Unit,
    onToggleAutoJudge: () -> Unit,
    onPassengerChange: (Int) -> Unit,
    onLuggageChange: (Float) -> Unit,
    onManualTempChange: (Float?) -> Unit,
    onTrafficModeChange: (TrafficMode) -> Unit,
    onToggleAvoidSingleGun: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    onResetDefaults: () -> Unit,
    onBackToRoute: () -> Unit,
    onOpenInfo: (InfoTopic) -> Unit
) {
    var showAddEvSheet by remember { mutableStateOf(false) }
    val activeEv = state.selectedVehicle
    val estRangeKm = remember(
        activeEv, state.cruiseSpeed, state.drivingStylePct, state.passengerCount, state.luggageKg, state.effectiveAmbientTempC
    ) {
        VoltRouteEngine.estimatedRealRangeKm(
            vehicle = activeEv,
            params = PlannerParams(
                vehicle = activeEv,
                cruiseSpeedKmh = state.cruiseSpeed.toDouble(),
                drivingStyleMultiplier = state.drivingStylePct / 100.0,
                passengerCount = state.passengerCount,
                luggageKg = state.luggageKg.toDouble(),
                ambientTempC = state.effectiveAmbientTempC
            )
        )
    }

    val garageVehicles = remember(state.vehicles, state.garageVehicleIds) {
        state.garageVehicleIds.mapNotNull { id -> state.vehicles.firstOrNull { it.id == id } }
            .ifEmpty { state.vehicles.take(4) }
    }

    val gradColors = if (state.darkTheme) {
        listOf(Color(0xFF0E3D2E), Color(0xFF155741))
    } else {
        listOf(VoltColors.ForestPrimary, VoltColors.ForestBright)
    }

    val thermalCapPct = (VoltRouteEngine.thermalCapacityFactor(state.effectiveAmbientTempC) * 100.0).roundToInt()
    val thermalChargePct = (VoltRouteEngine.thermalChargeDerating(state.effectiveAmbientTempC) * 100.0).roundToInt()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "garage_header") {
            Text("Garage & Preferences", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        }

        item(key = "active_ev_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(gradColors))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(activeEv.brand.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color(0xFFD0F4DF))
                            Text(
                                activeEv.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.18f)) {
                            Text(
                                "~${estRangeKm.roundToInt()} km real",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    MetricPillRow {
                        HeroLightPill("${activeEv.battery} kWh")
                        HeroLightPill("Peak ${activeEv.maxKw.roundToInt()} kW DC")
                        HeroLightPill("${activeEv.mass.roundToInt()} kg")
                        HeroLightPill("Cd ${activeEv.cd}")
                    }
                }
            }
        }

        item(key = "my_garage_grid") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("My garage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${garageVehicles.size} / ${state.vehicles.size} EVs",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val tiles: List<EvVehicle?> = garageVehicles + listOf(null)
                    tiles.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { ev ->
                                if (ev != null) {
                                    val selected = ev.id == state.selectedVehicleId
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceContainer
                                            )
                                            .border(
                                                width = if (selected) 1.5.dp else 0.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .clickable { onSelectVehicle(ev.id) }
                                            .padding(12.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    ev.brand,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (garageVehicles.size > 1) {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = "Remove",
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { onRemoveVehicleFromGarage(ev.id) },
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Text(
                                                ev.short,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                "${ev.battery} kWh · ${ev.maxKw.roundToInt()} kW",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(78.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .clickable { showAddEvSheet = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                            Text("Add EV", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item(key = "cabin_weather_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Cabin Load & Weather", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Occupants", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..5).forEach { count ->
                                val active = state.passengerCount == count
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable { onPassengerChange(count) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "$count",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Luggage Weight", style = MaterialTheme.typography.bodyMedium)
                            Text("${state.luggageKg.roundToInt()} kg", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        ExpressiveCapsuleSlider(
                            value = state.luggageKg,
                            onValueChange = onLuggageChange,
                            valueRange = 0f..150f
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ambient Temp", style = MaterialTheme.typography.bodyMedium)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = state.manualTempC == null,
                                    onClick = {
                                        if (state.manualTempC == null) onManualTempChange(state.effectiveAmbientTempC.toFloat())
                                        else onManualTempChange(null)
                                    },
                                    label = { Text("Auto Live", style = MaterialTheme.typography.labelSmall) },
                                    shape = CircleShape
                                )
                                Text(
                                    "${state.effectiveAmbientTempC.roundToInt()}°C",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        ExpressiveCapsuleSlider(
                            value = state.effectiveAmbientTempC.toFloat().coerceIn(0f, 48f),
                            onValueChange = { onManualTempChange(it) },
                            valueRange = 0f..48f
                        )
                        MetricPillRow {
                            MetricPill("Usable Cap $thermalCapPct%")
                            MetricPill("DC Rate $thermalChargePct%")
                        }
                    }
                }
            }
        }

        item(key = "driving_traffic_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Driving & Traffic", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Auto-Judge Telemetry", style = MaterialTheme.typography.bodyMedium)
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = "Auto-Judge info",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp).clickable { onOpenInfo(InfoTopic.AUTOJUDGE) }
                            )
                        }
                        Switch(checked = state.autoJudgeEnabled, onCheckedChange = { onToggleAutoJudge() })
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Highway Traffic Model", style = MaterialTheme.typography.bodyMedium)
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = "Traffic info",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp).clickable { onOpenInfo(InfoTopic.TRAFFIC) }
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TrafficMode.entries.forEach { mode ->
                                val active = state.trafficMode == mode
                                Surface(
                                    onClick = { onTrafficModeChange(mode) },
                                    shape = CircleShape,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            mode.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Highway Cruise Speed", style = MaterialTheme.typography.bodyMedium)
                            Text("${state.cruiseSpeed.roundToInt()} km/h", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        ExpressiveCapsuleSlider(
                            value = state.cruiseSpeed,
                            onValueChange = onSpeedChange,
                            valueRange = 70f..115f
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Min Arrival Reserve", style = MaterialTheme.typography.bodyMedium)
                            Text("${state.minReserveSoc.roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        ExpressiveCapsuleSlider(
                            value = state.minReserveSoc,
                            onValueChange = onReserveChange,
                            valueRange = 10f..25f
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val styleLabel = when {
                            state.drivingStylePct <= 92f -> "Eco (${state.drivingStylePct.roundToInt()}%)"
                            state.drivingStylePct >= 112f -> "Sport (${state.drivingStylePct.roundToInt()}%)"
                            else -> "Normal (${state.drivingStylePct.roundToInt()}%)"
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Driving Style", style = MaterialTheme.typography.bodyMedium)
                            Text(styleLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        ExpressiveCapsuleSlider(
                            value = state.drivingStylePct,
                            onValueChange = onDrivingStyleChange,
                            valueRange = 85f..125f
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Avoid 1-Gun Chargers", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.avoidSingleGun, onCheckedChange = { onToggleAvoidSingleGun() })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Dark Theme", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.darkTheme, onCheckedChange = { onToggleDarkTheme() })
                    }
                }
            }
        }

        item(key = "bottom_actions") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onResetDefaults,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = CircleShape
                ) {
                    Text("Reset Defaults", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onBackToRoute,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = CircleShape
                ) {
                    Text("Back to Route", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (showAddEvSheet) {
        AddEvModalSheet(
            allVehicles = state.vehicles,
            garageIds = state.garageVehicleIds,
            onAdd = { id ->
                onAddVehicleToGarage(id)
                showAddEvSheet = false
            },
            onDismiss = { showAddEvSheet = false }
        )
    }
}

@Composable
private fun HeroLightPill(text: String) {
    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.14f)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEvModalSheet(
    allVehicles: List<EvVehicle>,
    garageIds: List<String>,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedBrand by remember { mutableStateOf("All") }
    val brands = remember(allVehicles) { listOf("All") + allVehicles.map { it.brand }.distinct().sorted() }
    val filtered = remember(allVehicles, query, selectedBrand) {
        allVehicles.filter { ev ->
            (selectedBrand == "All" || ev.brand.equals(selectedBrand, ignoreCase = true)) &&
                (query.isBlank() || ev.name.contains(query, ignoreCase = true) || ev.brand.contains(query, ignoreCase = true))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Add EV to My Garage", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search 28 Indian EVs (Tata, MG, Mahindra...)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(brands, key = { it }) { brand ->
                    FilterChip(
                        selected = selectedBrand == brand,
                        onClick = { selectedBrand = brand },
                        label = { Text(brand, style = MaterialTheme.typography.labelSmall) },
                        shape = CircleShape
                    )
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { ev ->
                    val inGarage = ev.id in garageIds
                    Surface(
                        onClick = { onAdd(ev.id) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(ev.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${ev.battery} kWh · Peak ${ev.maxKw.roundToInt()} kW DC · ${ev.mass.roundToInt()} kg",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            MetricPill(
                                text = if (inGarage) "Select" else "+ Add",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}
