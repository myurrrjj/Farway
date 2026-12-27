package `in`.dtu.voltroute.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.dtu.voltroute.data.PlacePoint
import `in`.dtu.voltroute.data.PresetRoute
import `in`.dtu.voltroute.ui.VoltRouteUiState
import `in`.dtu.voltroute.ui.components.MetricPill

private val V28_POPULAR_ROUTES = listOf(
    Triple(PresetRoute("delhi_jaipur", "New Delhi → Jaipur", PlacePoint("New Delhi", 28.6139, 77.2090, "Delhi"), PlacePoint("Jaipur", 26.9124, 75.7873, "Rajasthan")), "New Delhi → Jaipur", "276 km"),
    Triple(PresetRoute("delhi_pune", "New Delhi → Pune", PlacePoint("New Delhi", 28.6139, 77.2090, "Delhi"), PlacePoint("Pune", 18.5204, 73.8567, "Maharashtra")), "New Delhi → Pune", "1,440 km"),
    Triple(PresetRoute("srinagar_kanyakumari", "Srinagar → Kanyakumari", PlacePoint("Srinagar", 34.0837, 74.7973, "J&K"), PlacePoint("Kanyakumari", 8.0883, 77.5385, "Tamil Nadu")), "Srinagar → Kanyakumari", "3,676 km"),
    Triple(PresetRoute("mumbai_goa", "Mumbai → Goa", PlacePoint("Mumbai", 19.0760, 72.8777, "Maharashtra"), PlacePoint("Panaji, Goa", 15.4909, 73.8278, "Goa")), "Mumbai → Goa", "585 km"),
    Triple(PresetRoute("blr_chennai", "Bengaluru → Chennai", PlacePoint("Bengaluru", 12.9716, 77.5946, "Karnataka"), PlacePoint("Chennai", 13.0827, 80.2707, "Tamil Nadu")), "Bengaluru → Chennai", "348 km")
)

@Composable
fun RoutePickerScreen(
    state: VoltRouteUiState,
    onClose: () -> Unit,
    onUseMyLocation: () -> Unit,
    onToggleRoundTrip: () -> Unit,
    onSearchPlaces: (String) -> Unit,
    onSelectOrigin: (PlacePoint) -> Unit,
    onSelectDest: (PlacePoint) -> Unit,
    onSwapEndpoints: () -> Unit,
    onSelectPreset: (PresetRoute) -> Unit
) {
    var originText by remember(state.origin) { mutableStateOf(state.origin.name) }
    var destText by remember(state.destination) { mutableStateOf(state.destination.name) }
    var activeField by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.weight(1f)) {
                Text("Edit route", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Choose a city or search for a place in India.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "gps_toggle") {
                Surface(
                    onClick = {
                        onUseMyLocation()
                        onClose()
                    },
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Use current location", style = MaterialTheme.typography.titleMedium)
                            Text("Use GPS for the starting point", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        MetricPill(text = "GPS")
                    }
                }
            }

            item(key = "search_box") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ModeSegButton("One-Way", !state.isRoundTrip) { if (state.isRoundTrip) onToggleRoundTrip() }
                                ModeSegButton("Round Trip", state.isRoundTrip) { if (!state.isRoundTrip) onToggleRoundTrip() }
                            }
                            Text(
                                if (state.isRoundTrip) "2× return" else "One-way",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("STARTING POINT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = originText,
                                onValueChange = {
                                    originText = it
                                    activeField = "origin"
                                    onSearchPlaces(it)
                                },
                                placeholder = { Text("Origin city in India...") },
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            FilledTonalButton(
                                onClick = {
                                    onSwapEndpoints()
                                    val tmp = originText
                                    originText = destText
                                    destText = tmp
                                },
                                shape = CircleShape
                            ) {
                                Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Swap places")
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("DESTINATION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = destText,
                                onValueChange = {
                                    destText = it
                                    activeField = "dest"
                                    onSearchPlaces(it)
                                },
                                placeholder = { Text("Destination city in India...") },
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (state.searchingPlaces) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }

                        if (activeField != null && state.searchResults.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                state.searchResults.forEach { place ->
                                    ListItem(
                                        headlineContent = { Text(place.name, fontWeight = FontWeight.Bold) },
                                        supportingContent = if (place.subtitle.isNotBlank()) ({ Text(place.subtitle) }) else null,
                                        modifier = Modifier.clickable {
                                            if (activeField == "origin") {
                                                originText = place.name
                                                onSelectOrigin(place)
                                            } else {
                                                destText = place.name
                                                onSelectDest(place)
                                            }
                                            activeField = null
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "popular_header") {
                Text(
                    "POPULAR ROUTES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            items(V28_POPULAR_ROUTES, key = { it.first.id }) { (preset, label, kmLabel) ->
                Surface(
                    onClick = {
                        onSelectPreset(preset)
                        onClose()
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        MetricPill(
                            text = kmLabel,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .padding(16.dp)
        ) {
            Button(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = CircleShape
            ) {
                Text("Plan route", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun ModeSegButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
