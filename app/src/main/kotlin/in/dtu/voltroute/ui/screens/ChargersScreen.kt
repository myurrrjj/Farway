package `in`.dtu.voltroute.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.dtu.voltroute.data.ChargingStation
import `in`.dtu.voltroute.ui.VoltRouteUiState
import `in`.dtu.voltroute.ui.components.MetricPill
import `in`.dtu.voltroute.ui.components.MetricPillRow
import kotlin.math.roundToInt

private enum class ChargerFilter(val label: String) {
    ALL("All"),
    PLANNED("Planned"),
    MAPS("Maps listing"),
    FAST60("60+ kW"),
    MULTIPORT("Multi-port")
}

@Composable
fun ChargersScreen(
    state: VoltRouteUiState,
    onRefreshOsm: () -> Unit,
    onToggleOffline: (String) -> Unit,
    onResetOffline: () -> Unit,
    onOpenMaps: (ChargingStation) -> Unit
) {
    val plan = state.plan
    var selectedFilter by remember { mutableStateOf(ChargerFilter.ALL) }
    val plannedIds = remember(plan) { plan?.stops?.map { it.station.id }?.toSet().orEmpty() }

    val filtered = remember(plan, selectedFilter, plannedIds) {
        val all = plan?.corridorChargers.orEmpty()
        when (selectedFilter) {
            ChargerFilter.ALL -> all
            ChargerFilter.PLANNED -> all.filter { it.station.id in plannedIds }
            ChargerFilter.MAPS -> all.filter { !it.station.gmapsQuery.isNullOrBlank() || !it.station.placeId.isNullOrBlank() }
            ChargerFilter.FAST60 -> all.filter { it.station.maxKw >= 60.0 }
            ChargerFilter.MULTIPORT -> all.filter { it.station.ports >= 2 }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "chargers_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Chargers", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${state.origin.name} → ${state.destination.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                MetricPill(
                    text = "${filtered.size} hubs",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        item(key = "osm_refresh_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.EvStation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Highway 4W CCS2 Directory", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${state.liveStationCount} verified stations · OpenStreetMap 3-mirror failover",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onRefreshOsm,
                        enabled = !state.refreshingChargers,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (state.refreshingChargers) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Refresh", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        item(key = "filter_chips") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ChargerFilter.entries, key = { it.name }) { filter ->
                    val active = selectedFilter == filter
                    FilterChip(
                        selected = active,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                        shape = CircleShape
                    )
                }
            }
        }

        if (state.offlineStationIds.isNotEmpty()) {
            item(key = "offline_reset") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${state.offlineStationIds.size} station(s) marked offline",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        TextButton(onClick = onResetOffline) {
                            Text("Restore All", color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty_chargers") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column(
                        Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.EvStation, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("No matching 4W CCS2 hubs", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Try switching to All or refreshing live OpenStreetMap chargers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { "${it.station.id}_${it.isReturnLeg}" }) { proj ->
                val st = proj.station
                val isPlanned = st.id in plannedIds
                val isOffline = st.id in state.offlineStationIds

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    st.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${st.cpo} · ${st.compat}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            if (isOffline) {
                                MetricPill(
                                    "Offline",
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            } else if (isPlanned) {
                                MetricPill(
                                    "Planned",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        MetricPillRow {
                            MetricPill("${st.maxKw.roundToInt()} kW DC", icon = Icons.Rounded.Bolt)
                            MetricPill("${st.ports} gun${if (st.ports == 1) "" else "s"}")
                            MetricPill("At ${proj.kmAlongRoute.roundToInt()} km")
                            MetricPill("Detour ${"%.1f".format(proj.detourKm)} km")
                            MetricPill("Queue ~${proj.estWaitMin.roundToInt()}m")
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onOpenMaps(st) },
                                modifier = Modifier.weight(1f).height(40.dp),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Open Maps", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { onToggleOffline(st.id) },
                                modifier = Modifier.weight(1f).height(40.dp),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (isOffline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(
                                    if (isOffline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(if (isOffline) "Restore" else "Mark Down", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
