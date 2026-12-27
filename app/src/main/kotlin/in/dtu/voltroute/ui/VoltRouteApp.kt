package `in`.dtu.voltroute.ui

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import `in`.dtu.voltroute.data.DriverTab
import `in`.dtu.voltroute.theme.ExpressiveMotion
import `in`.dtu.voltroute.theme.VoltRouteExpressiveTheme
import `in`.dtu.voltroute.ui.components.BrandBar
import `in`.dtu.voltroute.ui.components.FloatingNavBar
import `in`.dtu.voltroute.ui.components.InfoBottomSheet
import `in`.dtu.voltroute.ui.components.InfoTopic
import `in`.dtu.voltroute.ui.screens.ChargersScreen
import `in`.dtu.voltroute.ui.screens.InsightsScreen
import `in`.dtu.voltroute.ui.screens.NavigateScreen
import `in`.dtu.voltroute.ui.screens.RoutePickerScreen
import `in`.dtu.voltroute.ui.screens.VehicleScreen

@Composable
fun VoltRouteApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stateHolder = remember(context) {
        VoltRouteStateHolder(context = context.applicationContext, scope = scope)
    }
    DisposableEffect(stateHolder) {
        onDispose { stateHolder.dispose() }
    }

    val state by stateHolder.uiState.collectAsState()
    var showRoutePicker by remember { mutableStateOf(false) }
    var showCarModeDialog by remember { mutableStateOf(false) }
    var activeInfoTopic by remember { mutableStateOf<InfoTopic?>(null) }

    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !state.darkTheme
        controller.isAppearanceLightNavigationBars = !state.darkTheme
    }

    VoltRouteExpressiveTheme(darkTheme = state.darkTheme) {
        if (showRoutePicker) {
            RoutePickerScreen(
                state = state,
                onClose = { showRoutePicker = false },
                onUseMyLocation = stateHolder::useCurrentLocationAsOrigin,
                onToggleRoundTrip = stateHolder::toggleRoundTrip,
                onSearchPlaces = stateHolder::searchPlaces,
                onSelectOrigin = stateHolder::setOrigin,
                onSelectDest = stateHolder::setDestination,
                onSwapEndpoints = stateHolder::swapEndpoints,
                onSelectPreset = stateHolder::selectPreset
            )
            return@VoltRouteExpressiveTheme
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (state.navMode == NavMode.IDLE) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Box(Modifier.statusBarsPadding()) {
                        BrandBar(
                            darkTheme = state.darkTheme,
                            onOpenCarMode = { showCarModeDialog = true },
                            onToggleTheme = stateHolder::toggleDarkTheme
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = state.activeTab,
                    transitionSpec = {
                        fadeIn(ExpressiveMotion.effectsDefault()) togetherWith fadeOut(ExpressiveMotion.effectsDefault())
                    },
                    label = "driver_tab_transition"
                ) { tab ->
                    when (tab) {
                        DriverTab.NAVIGATE -> NavigateScreen(
                            state = state,
                            onOpenRoutePicker = { showRoutePicker = true },
                            onOpenGarage = { stateHolder.selectTab(DriverTab.GARAGE) },
                            onOpenInsights = { stateHolder.selectTab(DriverTab.INSIGHTS) },
                            onSelectVehicle = stateHolder::selectVehicle,
                            onSwapEndpoints = stateHolder::swapEndpoints,
                            onUseMyLocation = stateHolder::useCurrentLocationAsOrigin,
                            onToggleRoundTrip = stateHolder::toggleRoundTrip,
                            onSocChange = stateHolder::updateStartSoc,
                            onToggleAvoidSingleGun = stateHolder::toggleAvoidSingleGun,
                            onCycleMapLayer = stateHolder::cycleMapLayer,
                            onToggleTraffic = stateHolder::toggleTrafficOverlay,
                            onStartGps = stateHolder::startGpsNavigation,
                            onStartSim = stateHolder::startSimulation,
                            onStopNav = stateHolder::stopNavigation,
                            onToggleSimPause = stateHolder::toggleSimPause,
                            onSetSimSpeed = stateHolder::setSimSpeed,
                            onToggleVoiceMute = stateHolder::toggleVoiceMute,
                            onToggleFollow = stateHolder::toggleFollowPuck,
                            onCalibrateLiveSoc = stateHolder::calibrateLiveSoc,
                            onResetLiveSoc = stateHolder::resetLiveSocOverride,
                            onApplyDrift = { stateHolder.applySocDrift(-6.0) },
                            onToggleStationOffline = stateHolder::toggleStationOffline,
                            onReportPrimaryDown = stateHolder::reportPrimaryStopDown,
                            onResetOffline = stateHolder::resetOfflineStations,
                            onOpenStationMaps = stateHolder::openStationInGoogleMaps,
                            onOpenFullRouteMaps = stateHolder::openFullRouteInGoogleMaps,
                            onOpenInfo = { activeInfoTopic = it }
                        )

                        DriverTab.CHARGERS -> ChargersScreen(
                            state = state,
                            onRefreshOsm = stateHolder::refreshOverpassChargers,
                            onToggleOffline = stateHolder::toggleStationOffline,
                            onResetOffline = stateHolder::resetOfflineStations,
                            onOpenMaps = stateHolder::openStationInGoogleMaps
                        )

                        DriverTab.INSIGHTS -> InsightsScreen(state = state)

                        DriverTab.GARAGE -> VehicleScreen(
                            state = state,
                            onSelectVehicle = stateHolder::selectVehicle,
                            onAddVehicleToGarage = stateHolder::addVehicleToGarage,
                            onRemoveVehicleFromGarage = stateHolder::removeVehicleFromGarage,
                            onSpeedChange = stateHolder::updateCruiseSpeed,
                            onReserveChange = stateHolder::updateMinReserveSoc,
                            onDrivingStyleChange = stateHolder::updateDrivingStyle,
                            onToggleAutoJudge = stateHolder::toggleAutoJudge,
                            onPassengerChange = stateHolder::updatePassengerCount,
                            onLuggageChange = stateHolder::updateLuggageKg,
                            onManualTempChange = stateHolder::setManualTemp,
                            onTrafficModeChange = stateHolder::setTrafficMode,
                            onToggleAvoidSingleGun = stateHolder::toggleAvoidSingleGun,
                            onToggleDarkTheme = stateHolder::toggleDarkTheme,
                            onResetDefaults = stateHolder::resetDrivingDefaults,
                            onBackToRoute = { stateHolder.selectTab(DriverTab.NAVIGATE) },
                            onOpenInfo = { activeInfoTopic = it }
                        )
                    }
                }
            }

            if (state.navMode == NavMode.IDLE) {
                FloatingNavBar(
                    activeTab = state.activeTab,
                    onSelectTab = stateHolder::selectTab
                )
            }
        }

        activeInfoTopic?.let { topic ->
            InfoBottomSheet(
                topic = topic,
                onDismiss = { activeInfoTopic = null }
            )
        }

        if (showCarModeDialog) {
            AlertDialog(
                onDismissRequest = { showCarModeDialog = false },
                title = { Text("Android Auto Ready") },
                text = {
                    val stopCount = state.plan?.stops?.size ?: 0
                    Text(
                        "VoltRoute's native Android Auto service (VoltRouteCarService) is synced with your latest plan (${state.origin.name} → ${state.destination.name}, $stopCount charging stop(s)).\n\nConnect your phone to an Android Auto head unit or DHU to view your verified stops on the car display and launch navigation in one tap."
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showCarModeDialog = false }) { Text("Done") }
                }
            )
        }
    }
}
