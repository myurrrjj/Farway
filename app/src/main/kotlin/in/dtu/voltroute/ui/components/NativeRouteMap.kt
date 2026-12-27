package `in`.dtu.voltroute.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import `in`.dtu.voltroute.data.*
import `in`.dtu.voltroute.theme.VoltColors
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

private fun esriTileSource(mode: MapLayerMode): OnlineTileSourceBase {
    val path = when (mode) {
        MapLayerMode.STREET -> "World_Street_Map"
        MapLayerMode.TOPO -> "World_Topo_Map"
        MapLayerMode.SATELLITE -> "World_Imagery"
        MapLayerMode.DARK -> "Canvas/World_Dark_Gray_Base"
    }
    return object : OnlineTileSourceBase(
        "Esri_$path",
        2,
        16,
        256,
        ".jpg",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/$path/MapServer/tile/")
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }
}

@Composable
fun NativeRouteMap(
    plan: TripPlanResult?,
    mapLayer: MapLayerMode,
    showTraffic: Boolean,
    puckCoord: GeoCoord?,
    followPuck: Boolean,
    isNavigating: Boolean,
    onCycleLayer: () -> Unit,
    onToggleTraffic: () -> Unit,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var lastFittedKey by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        Configuration.getInstance().userAgentValue = context.packageName
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setMultiTouchControls(true)
                    isTilesScaledToDpi = true
                    minZoomLevel = 4.0
                    maxZoomLevel = 19.0
                    setTileSource(esriTileSource(mapLayer))
                    controller.setZoom(7.0)
                    controller.setCenter(GeoPoint(28.0, 76.6))
                }
            },
            update = { mapView ->
                val desiredName = "Esri_" + when (mapLayer) {
                    MapLayerMode.STREET -> "World_Street_Map"
                    MapLayerMode.TOPO -> "World_Topo_Map"
                    MapLayerMode.SATELLITE -> "World_Imagery"
                    MapLayerMode.DARK -> "Canvas/World_Dark_Gray_Base"
                }
                if (mapView.tileProvider.tileSource.name() != desiredName) {
                    mapView.setTileSource(esriTileSource(mapLayer))
                }

                mapView.overlays.clear()

                if (plan != null && plan.polyline.size >= 2) {
                    val casing = Polyline(mapView).apply {
                        setPoints(plan.polyline.map { GeoPoint(it.lat, it.lng) })
                        outlinePaint.color = AndroidColor.parseColor("#0B2A20")
                        outlinePaint.strokeWidth = 15f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                    }
                    mapView.overlays.add(casing)

                    if (showTraffic) {
                        for (seg in plan.trafficSegments) {
                            val line = Polyline(mapView).apply {
                                setPoints(seg.points.map { GeoPoint(it.lat, it.lng) })
                                outlinePaint.color = when {
                                    seg.isReturnLeg -> AndroidColor.parseColor("#D97706")
                                    seg.level == TrafficLevel.HEAVY -> AndroidColor.parseColor("#CE3F50")
                                    seg.level == TrafficLevel.MODERATE -> AndroidColor.parseColor("#DF890C")
                                    else -> AndroidColor.parseColor("#169366")
                                }
                                outlinePaint.strokeWidth = if (seg.isReturnLeg) 7f else 10f
                                outlinePaint.strokeCap = Paint.Cap.ROUND
                                outlinePaint.strokeJoin = Paint.Join.ROUND
                            }
                            mapView.overlays.add(line)
                        }
                    } else {
                        val solid = Polyline(mapView).apply {
                            setPoints(plan.polyline.map { GeoPoint(it.lat, it.lng) })
                            outlinePaint.color = AndroidColor.parseColor("#136549")
                            outlinePaint.strokeWidth = 10f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                        }
                        mapView.overlays.add(solid)
                    }

                    mapView.overlays.add(
                        Marker(mapView).apply {
                            position = GeoPoint(plan.origin.lat, plan.origin.lng)
                            title = "Start: ${plan.origin.name}"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                    )
                    mapView.overlays.add(
                        Marker(mapView).apply {
                            position = GeoPoint(plan.destination.lat, plan.destination.lng)
                            title = "Destination: ${plan.destination.name}"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                    )

                    plan.stops.forEachIndexed { idx, stop ->
                        mapView.overlays.add(
                            Marker(mapView).apply {
                                position = GeoPoint(stop.station.lat, stop.station.lng)
                                title = "Stop ${idx + 1}: ${stop.station.name}"
                                snippet = "${stop.station.cpo} · ${stop.arriveSocPct.toInt()}% → ${stop.departSocPct.toInt()}% · ${stop.station.maxKw.toInt()} kW"
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            }
                        )
                    }

                    if (puckCoord != null && isNavigating) {
                        mapView.overlays.add(
                            Marker(mapView).apply {
                                position = GeoPoint(puckCoord.lat, puckCoord.lng)
                                title = "Your EV"
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            }
                        )
                        if (followPuck) {
                            mapView.controller.animateTo(GeoPoint(puckCoord.lat, puckCoord.lng))
                        }
                    } else {
                        val fitKey = "${plan.origin.lat},${plan.destination.lat},${plan.polyline.size},$recenterTrigger"
                        if (fitKey != lastFittedKey) {
                            lastFittedKey = fitKey
                            val lats = plan.polyline.map { it.lat }
                            val lngs = plan.polyline.map { it.lng }
                            val box = BoundingBox(
                                (lats.maxOrNull() ?: 28.6) + 0.15,
                                (lngs.maxOrNull() ?: 77.2) + 0.15,
                                (lats.minOrNull() ?: 26.9) - 0.15,
                                (lngs.minOrNull() ?: 75.7) - 0.15
                            )
                            mapView.post { runCatching { mapView.zoomToBoundingBox(box, false, 72) } }
                        }
                    }
                }
                mapView.invalidate()
            }
        )

        if (!isNavigating) {
            Column(
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MapCircleBtn(
                    icon = Icons.Rounded.Layers,
                    desc = mapLayer.label,
                    active = false,
                    onClick = onCycleLayer
                )
                MapCircleBtn(
                    icon = Icons.Rounded.Traffic,
                    desc = "Toggle traffic",
                    active = showTraffic,
                    onClick = onToggleTraffic
                )
            }

            MapCircleBtn(
                icon = Icons.Rounded.MyLocation,
                desc = "Fit route",
                active = false,
                onClick = {
                    recenterTrigger++
                    onRecenter()
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
            )

            if (showTraffic) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 30.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrafficDot(VoltColors.TrafficFast, "Fast")
                    TrafficDot(VoltColors.WarnAmber, "Slow")
                    TrafficDot(VoltColors.DangerRed, "Heavy")
                }
            }
        }
    }
}

@Composable
private fun MapCircleBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shadowElevation = 4.dp,
        modifier = modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = desc,
                tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TrafficDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
