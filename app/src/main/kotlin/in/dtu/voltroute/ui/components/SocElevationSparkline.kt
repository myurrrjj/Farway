package `in`.dtu.voltroute.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import `in`.dtu.voltroute.data.EvVehicle
import `in`.dtu.voltroute.data.SocPoint
import `in`.dtu.voltroute.engine.VoltRouteEngine

@Composable
fun SocElevationSparkline(
    points: List<SocPoint>,
    reservePct: Double,
    totalKm: Double,
    modifier: Modifier = Modifier
) {
    if (points.size < 2 || totalKm <= 0.0) return

    val primary = MaterialTheme.colorScheme.primary
    val primaryFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val warnColor = MaterialTheme.colorScheme.tertiary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Battery SoC Trajectory", style = MaterialTheme.typography.titleSmall)
                MetricPill(
                    text = "Reserve ${reservePct.toInt()}%",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                val w = size.width
                val h = size.height
                val reserveY = h * (1f - (reservePct.toFloat() / 100f).coerceIn(0f, 1f))
                drawLine(
                    color = warnColor,
                    start = Offset(0f, reserveY),
                    end = Offset(w, reserveY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
                val linePath = Path()
                val fillPath = Path()
                points.forEachIndexed { idx, pt ->
                    val x = ((pt.km / totalKm).toFloat().coerceIn(0f, 1f)) * w
                    val y = h * (1f - (pt.socPct.toFloat() / 100f).coerceIn(0f, 1f))
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(w, h)
                fillPath.close()
                drawPath(fillPath, color = primaryFill)
                drawPath(
                    linePath,
                    color = primary,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0 km", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${(totalKm / 2).toInt()} km", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${totalKm.toInt()} km", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun ChargingCurveCard(
    vehicle: EvVehicle,
    ambientTempC: Double,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("CC-CV Charging Taper Curve", style = MaterialTheme.typography.titleSmall)
                MetricPill(text = "Peak ${vehicle.maxKw.toInt()} kW")
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(84.dp)) {
                val w = size.width
                val h = size.height
                val x80 = w * 0.8f
                drawLine(
                    color = secondary,
                    start = Offset(x80, 0f),
                    end = Offset(x80, h),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
                val path = Path()
                val maxKw = vehicle.maxKw.coerceAtLeast(10.0)
                for (soc in 0..100 step 5) {
                    val kw = VoltRouteEngine.chargingPowerKw(soc.toDouble(), vehicle.maxKw, 120.0, ambientTempC)
                    val x = (soc / 100f) * w
                    val y = h * (1f - (kw / maxKw).toFloat().coerceIn(0f, 1f))
                    if (soc == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = primary, style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("10% SoC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("80% Taper Knee", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                Text("100%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
