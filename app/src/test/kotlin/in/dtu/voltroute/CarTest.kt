package `in`.dtu.voltroute

import android.content.Context
import androidx.car.app.CarContext
import androidx.car.app.OnDoneCallback
import androidx.car.app.model.*
import androidx.car.app.testing.TestCarContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CarTest {
    private lateinit var car: TestCarContext

    @Before fun setup() {
        car = TestCarContext.createCarContext(RuntimeEnvironment.getApplication())
        car.getSharedPreferences("trip", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun seed(age: Long = 0L, lat: Double = 27.8) {
        val json = """{"stations":[{"name":"Behror","lat":$lat,"lng":76.3,"kw":60,"detail":"30% to 65%"}]}"""
        car.getSharedPreferences("trip", Context.MODE_PRIVATE).edit().putString("plan", json)
            .putLong("updated", System.currentTimeMillis() - age).commit()
    }

    private fun rows() = (Stations(car).onGetTemplate() as PlaceListMapTemplate).itemList!!.items

    @Test fun noTrip() { assertTrue(rows().isEmpty()) }
    @Test fun expiredTrip() { seed(86_401_000); assertTrue(rows().isEmpty()) }
    @Test fun invalidPin() { seed(lat = 100.0); assertTrue(rows().isEmpty()) }

    @Test fun producesPlaceAndChargeTarget() {
        seed()
        val row = rows().single() as Row
        assertEquals("Behror", row.title.toString())
        assertTrue(row.texts.single().toString().contains("60 kW"))
        assertTrue(row.isBrowsable)
        assertNotNull(row.metadata?.place)
    }

    @Test fun detailHasJustOneDrivingAction() {
        val pane = (Station(car, "Behror", 27.8, 76.3, "30% to 65%").onGetTemplate() as PaneTemplate).pane
        assertEquals("Navigate", pane.actions.single().title.toString())
    }

    @Test fun navigationIntentUsesSelectedCoordinates() {
        seed()
        val template = Station(car, "Behror", 27.8, 76.3, "30% to 65%").onGetTemplate() as PaneTemplate
        template.pane.actions.single().onClickDelegate!!.sendClick(object : OnDoneCallback {})
        val intent = car.startCarAppIntents.single()
        assertEquals(CarContext.ACTION_NAVIGATE, intent.action)
        assertEquals("geo:0,0?q=27.8,76.3", intent.dataString)
    }

    @Test fun malformedTripShowsEmptyState() {
        seed()
        car.getSharedPreferences("trip", Context.MODE_PRIVATE).edit().putString("plan", "broken").commit()
        assertTrue(rows().isEmpty())
    }

    @Test fun invalidRowsDoNotConsumeHostSlots() {
        val bad = """{"name":"Bad","lat":96,"lng":76}"""
        val good = """{"name":"Behror","lat":27.8,"lng":76.3,"detail":"Charge here"}"""
        val json = """{"stations":[${List(6) { bad }.joinToString(",")},$good,$good]}"""
        car.getSharedPreferences("trip", Context.MODE_PRIVATE).edit().putString("plan", json)
            .putLong("updated", System.currentTimeMillis()).commit()
        val row = rows().single() as Row
        assertEquals("Behror", row.title.toString())
        assertEquals("Charge here", row.texts.single().toString())
        assertEquals("1", row.metadata?.place?.marker?.label?.toString())
        assertEquals(CarColor.GREEN, row.metadata?.place?.marker?.color)
    }

    @Test fun staleDetailCannotLaunchNavigation() {
        seed()
        val template = Station(car, "Behror", 27.8, 76.3, "30% to 65%").onGetTemplate() as PaneTemplate
        seed(lat = 28.1)
        template.pane.actions.single().onClickDelegate!!.sendClick(object : OnDoneCallback {})
        assertTrue(car.startCarAppIntents.isEmpty())
    }

    @Test fun expiredDetailCannotLaunchNavigation() {
        seed()
        val template = Station(car, "Behror", 27.8, 76.3, "30% to 65%").onGetTemplate() as PaneTemplate
        seed(age = 86_401_000)
        template.pane.actions.single().onClickDelegate!!.sendClick(object : OnDoneCallback {})
        assertTrue(car.startCarAppIntents.isEmpty())
    }
}
