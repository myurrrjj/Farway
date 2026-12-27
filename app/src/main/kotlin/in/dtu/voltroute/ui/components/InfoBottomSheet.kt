package `in`.dtu.voltroute.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class InfoTopic(val title: String, val badge: String, val body: String) {
    AUTOJUDGE(
        title = "Live Battery & Auto-Judge",
        badge = "Telemetry",
        body = "Live Battery continuously integrates speed, road slope, ambient temperature, cabin mass, and regen capture. Drag the Live Battery slider anytime during a drive to match your dashboard reading and immediately replan upcoming charging stops."
    ),
    TRAFFIC(
        title = "Estimated Highway Traffic",
        badge = "Live Model",
        body = "Combines OSRM road-edge speed annotations with Indian rush-hour/weekend curves and live Open-Meteo rainfall slowdowns. Slower segments shift both ETA and auxiliary HVAC battery draw."
    ),
    ROUNDTRIP(
        title = "Round-Trip Optimization",
        badge = "2× Corridor",
        body = "Optimizes outbound and return legs in a single Dijkstra pass with mirrored SRTM elevation profiles and mirrored highway chargers, keeping your chosen arrival safety reserve intact back at your starting point."
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoBottomSheet(
    topic: InfoTopic,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(topic.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                MetricPill(
                    text = topic.badge,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                topic.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = CircleShape
            ) {
                Text("Got it")
            }
        }
    }
}
