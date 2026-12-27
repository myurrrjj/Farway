package `in`.dtu.voltroute.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.dtu.voltroute.data.ChargingStation
import `in`.dtu.voltroute.data.ChargingStopPlan
import `in`.dtu.voltroute.data.TripPlanResult
import `in`.dtu.voltroute.theme.VoltColors
import kotlin.math.roundToInt

fun fmtDur(min: Double): String {
    val total = min.roundToInt().coerceAtLeast(0)
    val h = total / 60
    val m = total % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

@Composable
fun RouteFieldsBox(
    originName: String,
    destName: String,
    onOpenRoutePicker: () -> Unit,
    onUseMyLocation: () -> Unit,
    onSwapEndpoints: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp)) {
            Canvas(
                modifier = Modifier
                    .padding(start = 24.dp)
                    .align(Alignment.CenterStart)
                    .width(2.dp)
                    .height(30.dp)
            ) {
                drawLine(
                    color = dotColor,
                    start = Offset(size.width / 2f, 0f),
                    end = Offset(size.width / 2f, size.height),
                    strokeWidth = 5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onOpenRoutePicker)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .padding(3.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Start", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                originName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onUseMyLocation, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Rounded.MyLocation,
                                contentDescription = "Use GPS",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(start = 46.dp, end = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onOpenRoutePicker)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = VoltColors.DestCoral,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Destination", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                destName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    onClick = onSwapEndpoints,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    modifier = Modifier.padding(end = 8.dp).size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.SwapVert,
                            contentDescription = "Swap start and destination",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HeroEtaCard(
    plan: TripPlanResult,
    darkTheme: Boolean,
    onOpenInsights: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val pillBg = if (darkTheme) VoltColors.DarkPillBg else VoltColors.PillWhite
    val pillText = if (darkTheme) VoltColors.DarkForestText else VoltColors.ForestDeepText

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenInsights),
        shape = RoundedCornerShape(24.dp),
        color = container
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        fmtDur(plan.totalMin),
                        fontSize = 27.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                        color = onContainer
                    )
                    Text(
                        "${plan.totalDistanceKm.roundToInt()} km",
                        style = MaterialTheme.typography.titleSmall,
                        color = onContainer.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                if (plan.timeSavedMin >= 1.0) {
                    Surface(shape = CircleShape, color = pillBg) {
                        Text(
                            "Saves ${plan.timeSavedMin.roundToInt()}m",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = pillText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EtaStatCol(Icons.Rounded.DirectionsCar, fmtDur(plan.driveMin), "Drive time", onContainer, Modifier.weight(1f))
                EtaStatCol(Icons.Rounded.Bolt, "${plan.stops.size} · ${fmtDur(plan.chargeMin)}", "Charging", onContainer, Modifier.weight(1f))
                EtaStatCol(Icons.Rounded.BatteryChargingFull, "${plan.arrivalSocPct.roundToInt()}%", "Arrive · ₹${plan.totalCostInr.roundToInt()}", onContainer, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EtaStatCol(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = tint, maxLines = 1)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint.copy(alpha = 0.8f), maxLines = 1)
    }
}

@Composable
fun ExpandableStopAccordion(
    index: Int,
    stop: ChargingStopPlan,
    darkTheme: Boolean,
    onOpenMaps: (ChargingStation) -> Unit,
    onMarkDown: (String) -> Unit
) {
    var expanded by remember(stop.station.id) { mutableStateOf(false) }
    val badgeBg = if (darkTheme) VoltColors.DarkMintBadge else VoltColors.MintBadge
    val badgeFg = if (darkTheme) VoltColors.DarkForestText else VoltColors.ForestDeepText
    val barStart = if (darkTheme) VoltColors.BarStartDark else VoltColors.BarStartLight

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(badgeBg, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = badgeFg, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stop.station.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (expanded) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${stop.arriveSocPct.roundToInt()}% → ${stop.departSocPct.roundToInt()}% · ${stop.station.maxKw.roundToInt()} kW · At ${stop.kmAlongRoute.roundToInt()} km",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "${stop.chargeMin.roundToInt()}m",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = badgeFg
                )
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val arriveFrac = (stop.arriveSocPct / 100.0).toFloat().coerceIn(0.02f, 0.95f)
                    val gainFrac = ((stop.departSocPct - stop.arriveSocPct) / 100.0).toFloat().coerceIn(0.02f, 1f - arriveFrac)
                    val remFrac = (1f - arriveFrac - gainFrac).coerceAtLeast(0.01f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        Box(Modifier.fillMaxHeight().weight(arriveFrac).background(barStart))
                        Box(Modifier.fillMaxHeight().weight(gainFrac).background(MaterialTheme.colorScheme.primary))
                        Spacer(Modifier.weight(remFrac))
                    }

                    MetricPillRow {
                        MetricPill(stop.station.cpo)
                        MetricPill("Queue ~${stop.waitMin.roundToInt()}m")
                        MetricPill("₹${stop.costInr.roundToInt()}")
                        if (stop.isReturnLeg) {
                            MetricPill(
                                "Return Leg",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { onOpenMaps(stop.station) },
                            shape = RoundedCornerShape(15.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(6.dp))
                                Text("Google Maps", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Surface(
                            onClick = { onMarkDown(stop.station.id) },
                            shape = RoundedCornerShape(15.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(Icons.Rounded.WifiOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = VoltColors.DangerRed)
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Down", style = MaterialTheme.typography.labelMedium, color = VoltColors.DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }
}
