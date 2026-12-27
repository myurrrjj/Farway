package `in`.dtu.voltroute

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.net.toUri
import androidx.car.app.*
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.*
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import org.json.JSONObject

class VoltRouteCarService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.Builder(this)
        .addAllowedHosts(R.array.projection_hosts).build()
    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = Stations(carContext)
    }
}

private fun SharedPreferences.activeStations(): List<JSONObject>? {
    val age = System.currentTimeMillis() - getLong("updated", 0)
    if (age !in 0L..86_400_000L) return null
    val raw = getString("plan", null) ?: return null
    val items = runCatching { JSONObject(raw).getJSONArray("stations") }.getOrNull() ?: return null
    val seen = mutableSetOf<Pair<Double, Double>>()
    return buildList {
        for (index in 0 until minOf(24, items.length())) {
            val item = items.optJSONObject(index) ?: continue
            val lat = item.optDouble("lat")
            val lng = item.optDouble("lng")
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) continue
            if (item.isNull("name") || item.optString("name").isBlank()) continue
            if (seen.add(lat to lng)) add(item)
        }
    }
}

internal class Stations(context: CarContext) : Screen(context), DefaultLifecycleObserver {
    private val prefs = context.getSharedPreferences("trip", Context.MODE_PRIVATE)
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == "plan" || key == "updated") invalidate() }
    init { lifecycle.addObserver(this) }
    override fun onStart(owner: LifecycleOwner) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        invalidate()
    }
    override fun onStop(owner: LifecycleOwner) = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    override fun onGetTemplate(): Template {
        val stations = prefs.activeStations()
        val limit = carContext.getCarService(ConstraintManager::class.java)
            .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_PLACE_LIST).coerceIn(1, 6)
        val empty = if (stations == null) "Plan a trip on your phone while parked." else "No listed chargers on this route."
        val list = ItemList.Builder().setNoItemsMessage(empty)
        stations.orEmpty().take(limit).forEachIndexed { i, item ->
            val lat = item.getDouble("lat")
            val lng = item.getDouble("lng")
            val name = item.getString("name").trim().take(60)
            val detail = item.optString("detail").trim().ifBlank { "Charging station" }.take(56)
            val power = item.optInt("kw")
            val subtitle = if (power > 0) "$detail · $power kW" else detail
            val marker = PlaceMarker.Builder().setLabel((i + 1).toString()).setColor(CarColor.GREEN).build()
            val place = Place.Builder(CarLocation.create(lat, lng)).setMarker(marker).build()
            list.addItem(Row.Builder().setTitle(name)
                .setMetadata(Metadata.Builder().setPlace(place).build())
                .addText(subtitle)
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(Station(carContext, name, lat, lng, subtitle)) }
                .build())
        }
        return PlaceListMapTemplate.Builder().setTitle("VoltRoute chargers")
            .setHeaderAction(Action.APP_ICON).setItemList(list.build()).build()
    }
}

internal class Station(context: CarContext, val name: String, val lat: Double, val lng: Double, val detail: String) : Screen(context) {
    override fun onGetTemplate(): Template {
        val action = Action.Builder().setTitle("Navigate").setOnClickListener {
            val current = carContext.getSharedPreferences("trip", Context.MODE_PRIVATE).activeStations()
            if (current.orEmpty().none { it.getDouble("lat") == lat && it.getDouble("lng") == lng }) {
                CarToast.makeText(carContext, "Stop removed or plan expired. Check your trip.", CarToast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val uri = "geo:0,0?q=$lat,$lng".toUri()
            runCatching { carContext.startCarApp(Intent(CarContext.ACTION_NAVIGATE, uri)) }
                .onFailure { CarToast.makeText(carContext, "Navigation unavailable", CarToast.LENGTH_SHORT).show() }
        }.build()
        val pane = Pane.Builder().addRow(Row.Builder().setTitle(name).addText(detail)
            .addText("Check charger availability").build()).addAction(action).build()
        return PaneTemplate.Builder(pane).setHeader(Header.Builder().setTitle("Charging stop")
            .setStartHeaderAction(Action.BACK).build()).build()
    }
}
