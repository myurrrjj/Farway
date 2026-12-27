package `in`.dtu.voltroute.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.dtu.voltroute.theme.VoltColors
import `in`.dtu.voltroute.ui.VoltRouteUiState
import `in`.dtu.voltroute.ui.components.ChargingCurveCard
import `in`.dtu.voltroute.ui.components.MetricPill
import `in`.dtu.voltroute.ui.components.fmtDur
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(state: VoltRouteUiState) {
    val plan = state.plan
    if (plan == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Plan a route to view trip insights", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    val pctFaster = if (plan.conventionalTotalMin > 0.0) {
        ((plan.timeSavedMin / plan.conventionalTotalMin) * 100.0).coerceIn(0.0, 50.0)
    } else 0.0
    val gradColors = if (state.darkTheme) {
        listOf(Color(0xFF0E3D2E), Color(0xFF155741))
    } else {
        listOf(VoltColors.ForestPrimary, VoltColors.ForestBright)
    }

    val homeKwh = (plan.energyBreakdown.netTotalKwh - plan.stops.sumOf { it.energyAddedKwh }).coerceAtLeast(0.0)
    val dcKwh = plan.stops.sumOf { it.energyAddedKwh }
    val evTripCostInr = homeKwh * 8.0 + dcKwh * 20.0
    val petrolCostInr = (plan.totalDistanceKm / 14.0) * 95.0
    val fuelSavingsInr = (petrolCostInr - evTripCostInr).coerceAtLeast(0.0)
    val co2SavedKg = plan.totalDistanceKm * 0.145

    val maxBarMin = maxOf(plan.conventionalTotalMin, plan.totalMin, 1.0)
    val convSlowTaperMin = (plan.conventionalTotalMin - plan.driveMin - plan.chargeMin - plan.waitMin).coerceAtLeast(0.0)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "insights_header") {
            Text("Trip Insights", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        }

        item(key = "hero_savings") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(gradColors))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Estimated time saved", style = MaterialTheme.typography.labelMedium, color = Color(0xFFD0F4DF))
                            Text(
                                if (plan.timeSavedMin >= 1.0) "${plan.timeSavedMin.roundToInt()} min" else "Optimal Direct",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.16f)) {
                            Text(
                                "${pctFaster.roundToInt()}% faster",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    ComparisonBarRow(
                        label = "Standard 98% Fill Trip",
                        totalLabel = fmtDur(plan.conventionalTotalMin),
                        driveFrac = (plan.driveMin / maxBarMin).toFloat(),
                        fastFrac = (plan.chargeMin / maxBarMin).toFloat(),
                        taperFrac = (convSlowTaperMin / maxBarMin).toFloat(),
                        queueFrac = (plan.waitMin / maxBarMin).toFloat()
                    )

                    ComparisonBarRow(
                        label = "VoltRoute Predictive Plan",
                        totalLabel = fmtDur(plan.totalMin),
                        driveFrac = (plan.driveMin / maxBarMin).toFloat(),
                        fastFrac = (plan.chargeMin / maxBarMin).toFloat(),
                        taperFrac = 0f,
                        queueFrac = (plan.waitMin / maxBarMin).toFloat()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LegendDot(Color(0xFF99F4CC), "Drive")
                        LegendDot(Color(0xFF34D399), "Fast Charge")
                        LegendDot(Color(0xFFFBBF24), "80–98% Taper")
                        LegendDot(Color(0xFFF87171), "Queue")
                    }
                }
            }
        }

        item(key = "time_breakdown") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BreakdownCard("Driving", fmtDur(plan.driveMin), Modifier.weight(1f))
                BreakdownCard("DC Charge", fmtDur(plan.chargeMin), Modifier.weight(1f))
                BreakdownCard("Queue + Detour", fmtDur(plan.waitMin + plan.detourMin), Modifier.weight(1f))
            }
        }

        item(key = "charging_curve") {
            ChargingCurveCard(vehicle = state.selectedVehicle, ambientTempC = plan.ambientTempC)
        }

        item(key = "cost_emissions") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Cost & Emissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CostCol(
                            icon = Icons.Rounded.Bolt,
                            label = "EV Trip Cost",
                            value = "₹${evTripCostInr.roundToInt()}",
                            sub = "₹8 home · ₹20 DC",
                            modifier = Modifier.weight(1f)
                        )
                        CostCol(
                            icon = Icons.Rounded.LocalGasStation,
                            label = "vs Petrol",
                            value = "Save ₹${fuelSavingsInr.roundToInt()}",
                            sub = "₹95/L @ 14 km/L",
                            modifier = Modifier.weight(1f)
                        )
                        CostCol(
                            icon = Icons.Rounded.Eco,
                            label = "CO₂ Saved",
                            value = "${co2SavedKg.roundToInt()} kg",
                            sub = "0.145 kg/km",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (plan.stops.isNotEmpty()) {
            item(key = "stop_comparison") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Charging Stop Comparison", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        plan.stops.forEachIndexed { idx, stop ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${idx + 1}. ${stop.station.name}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${stop.arriveSocPct.roundToInt()}% → ${stop.departSocPct.roundToInt()}% · +${"%.1f".format(stop.energyAddedKwh)} kWh",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MetricPill(
                                    text = "${stop.chargeMin.roundToInt()}m · ₹${stop.costInr.roundToInt()}",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (idx < plan.stops.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }

        item(key = "how_calculated") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("How the route is calculated", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    MethodologyRow(1, "Physics Energy Model", "Computes rolling resistance, aerodynamic drag, SRTM road grade, regen capture, and HVAC draw at ${plan.ambientTempC.roundToInt()}°C (${plan.energyBreakdown.whPerKm.roundToInt()} Wh/km).")
                    MethodologyRow(2, "CC-CV Taper Avoidance", "Stops charging near the 80% taper knee instead of waiting through slow 80–98% CV trickle.")
                    MethodologyRow(3, "M/M/c Queueing Model", "Estimates highway wait times from charger gun count, peak IST arrival rates, and station uptime.")
                    MethodologyRow(4, "Multi-State Dijkstra", "Optimizes station selection and depart SoC jointly to minimize total door-to-door trip minutes.")
                }
            }
        }
    }
}

@Composable
private fun ComparisonBarRow(
    label: String,
    totalLabel: String,
    driveFrac: Float,
    fastFrac: Float,
    taperFrac: Float,
    queueFrac: Float
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFD0F4DF))
            Text(totalLabel, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            if (driveFrac > 0.01f) Box(Modifier.fillMaxHeight().weight(driveFrac.coerceAtLeast(0.01f)).background(Color(0xFF99F4CC)))
            if (fastFrac > 0.01f) Box(Modifier.fillMaxHeight().weight(fastFrac.coerceAtLeast(0.01f)).background(Color(0xFF34D399)))
            if (taperFrac > 0.01f) Box(Modifier.fillMaxHeight().weight(taperFrac.coerceAtLeast(0.01f)).background(Color(0xFFFBBF24)))
            if (queueFrac > 0.01f) Box(Modifier.fillMaxHeight().weight(queueFrac.coerceAtLeast(0.01f)).background(Color(0xFFF87171)))
            val rem = (1f - driveFrac - fastFrac - taperFrac - queueFrac).coerceAtLeast(0f)
            if (rem > 0.01f) Spacer(Modifier.weight(rem))
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFD0F4DF))
    }
}

@Composable
private fun BreakdownCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun CostCol(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MethodologyRow(step: Int, title: String, desc: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("$step", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
