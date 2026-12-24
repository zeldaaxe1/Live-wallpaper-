package com.example

import android.Manifest
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.alerts.WeatherAlertHelper
import com.example.domain.model.GpsPermissionStatus
import com.example.domain.model.WeatherCategory
import com.example.domain.solar.SolarPhase
import com.example.ui.components.GpsTelemetrySheet
import com.example.ui.components.LiveWallpaperSheet
import com.example.ui.components.LivingSkyBackground
import com.example.ui.components.SettingsSheet
import com.example.wallpaper.SolisLiveWallpaperService
import com.example.ui.screens.DaylightScreen
import com.example.ui.screens.ForecastScreen
import com.example.ui.screens.PlacesScreen
import com.example.ui.theme.SkyMidnightTop
import com.example.ui.theme.SolarGold
import com.example.ui.theme.SolisTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextTertiary
import com.example.ui.viewmodel.SolisTab
import com.example.ui.viewmodel.SolisViewModel

class MainActivity : ComponentActivity() {
  private val viewModel: SolisViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      SolisTheme {
        SolisApp(viewModel = viewModel)
      }
    }
  }
}

private data class NavDestination(
  val tab: SolisTab,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val Destinations = listOf(
  NavDestination(SolisTab.FORECAST, Icons.Rounded.Cloud, Icons.Outlined.Cloud, "nav_forecast"),
  NavDestination(SolisTab.DAYLIGHT, Icons.Rounded.WbTwilight, Icons.Outlined.WbTwilight, "nav_daylight"),
  NavDestination(SolisTab.PLACES, Icons.Rounded.LocationOn, Icons.Outlined.LocationOn, "nav_places"),
)

@Composable
fun SolisApp(viewModel: SolisViewModel) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { results ->
    val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    viewModel.onPermissionResult(granted)
  }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    viewModel.setWeatherAlertsEnabled(granted)
  }

  fun requestGpsOrOpenSettings() {
    if (state.permissionStatus == GpsPermissionStatus.DENIED || state.permissionStatus == GpsPermissionStatus.UNKNOWN) {
      permissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        )
      )
    } else if (!state.isLocationEnabled) {
      runCatching {
        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
      }
    } else if (state.permissionStatus == GpsPermissionStatus.GRANTED_APPROXIMATE) {
      permissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        )
      )
    } else {
      viewModel.lockGpsAndLoad(setAsActive = true)
    }
  }

  fun checkWallpaperActive(): Boolean = try {
    val info = WallpaperManager.getInstance(context).wallpaperInfo
    info?.packageName == context.packageName &&
      info.serviceName == SolisLiveWallpaperService::class.java.name
  } catch (_: Exception) {
    false
  }

  fun launchLiveWallpaperPicker() {
    val component = ComponentName(context, SolisLiveWallpaperService::class.java)
    val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
      putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
    }
    val fallbackIntent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
    runCatching {
      context.startActivity(directIntent)
    }.onFailure {
      runCatching { context.startActivity(fallbackIntent) }
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.recheckLocationStatus()
        viewModel.setWallpaperActive(checkWallpaperActive())
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Handle back press on secondary tabs to return to Forecast
  BackHandler(enabled = state.activeTab != SolisTab.FORECAST) {
    viewModel.selectTab(SolisTab.FORECAST)
  }

  val skyPhase = state.activeSolarStatus?.phase ?: SolarPhase.NIGHT
  val skyCategory = state.effectiveHourly?.condition?.category
    ?: state.activeForecast?.current?.condition?.category
    ?: WeatherCategory.CLEAR
  val daylightProg = state.activeSolarStatus?.daylightProgress ?: 0.5f
  val nightProg = state.activeSolarStatus?.nighttimeProgress ?: 0.5f

  Box(modifier = Modifier.fillMaxSize()) {
    // Full-bleed Living Sky Canvas
    LivingSkyBackground(
      phase = skyPhase,
      weatherCategory = skyCategory,
      daylightProgress = daylightProg,
      nighttimeProgress = nightProg,
      modifier = Modifier.fillMaxSize(),
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useRail = maxWidth >= 600.dp

      if (useRail) {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
          NavigationRail(
            containerColor = SkyMidnightTop.copy(alpha = 0.55f),
            contentColor = TextPrimary,
          ) {
            Destinations.forEach { dest ->
              val selected = state.activeTab == dest.tab
              NavigationRailItem(
                selected = selected,
                onClick = { viewModel.selectTab(dest.tab) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.tab.label,
                  )
                },
                label = { Text(dest.tab.label) },
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = SolarGold,
                  selectedTextColor = SolarGold,
                  indicatorColor = SolarGold.copy(alpha = 0.18f),
                  unselectedIconColor = TextTertiary,
                  unselectedTextColor = TextTertiary,
                ),
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            SolisTabContent(
              state = state,
              viewModel = viewModel,
              onRequestGpsOrSettings = ::requestGpsOrOpenSettings,
            )
          }
        }
      } else {
        Scaffold(
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets.statusBars,
          bottomBar = {
            NavigationBar(
              containerColor = SkyMidnightTop.copy(alpha = 0.72f),
              contentColor = TextPrimary,
              windowInsets = WindowInsets.navigationBars,
            ) {
              Destinations.forEach { dest ->
                val selected = state.activeTab == dest.tab
                NavigationBarItem(
                  selected = selected,
                  onClick = { viewModel.selectTab(dest.tab) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = dest.tab.label,
                    )
                  },
                  label = { Text(dest.tab.label) },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SolarGold,
                    selectedTextColor = SolarGold,
                    indicatorColor = SolarGold.copy(alpha = 0.18f),
                    unselectedIconColor = TextTertiary,
                    unselectedTextColor = TextTertiary,
                  ),
                  modifier = Modifier.testTag(dest.testTag),
                )
              }
            }
          },
        ) { innerPadding ->
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
          ) {
            SolisTabContent(
              state = state,
              viewModel = viewModel,
              onRequestGpsOrSettings = ::requestGpsOrOpenSettings,
            )
          }
        }
      }
    }

    if (state.showGpsSheet) {
      GpsTelemetrySheet(
        permissionStatus = state.permissionStatus,
        isLocationEnabled = state.isLocationEnabled,
        gpsFixState = state.gpsFixState,
        telemetry = state.gpsTelemetry,
        elevationMeters = state.activeForecast?.elevationMeters,
        nowMillis = System.currentTimeMillis(),
        onDismiss = { viewModel.setShowGpsSheet(false) },
        onRefreshGps = { viewModel.lockGpsAndLoad(setAsActive = true) },
        onRequestPermission = {
          permissionLauncher.launch(
            arrayOf(
              Manifest.permission.ACCESS_FINE_LOCATION,
              Manifest.permission.ACCESS_COARSE_LOCATION,
            )
          )
        },
        onOpenLocationSettings = {
          runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        },
      )
    }

    if (state.showSettingsSheet) {
      SettingsSheet(
        preferences = state.preferences,
        activeProviderName = state.activeForecast?.providerName,
        onTemperatureUnitChange = viewModel::setTemperatureUnit,
        onWindUnitChange = viewModel::setWindUnit,
        onPressureUnitChange = viewModel::setPressureUnit,
        onUse24HourChange = viewModel::setUse24HourTime,
        onHighAccuracyGpsChange = viewModel::setHighAccuracyGps,
        onWeatherAlertsChange = { enabled ->
          if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WeatherAlertHelper.hasNotificationPermission(context)
          ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          } else {
            viewModel.setWeatherAlertsEnabled(enabled)
          }
        },
        onDismiss = { viewModel.setShowSettingsSheet(false) },
      )
    }

    if (state.showWallpaperSheet) {
      LiveWallpaperSheet(
        forecast = state.activeForecast,
        solarStatus = state.activeSolarStatus,
        preferences = state.preferences,
        settings = state.wallpaperSettings,
        isWallpaperActive = state.isWallpaperActive,
        onSettingsChange = viewModel::updateWallpaperSettings,
        onApplyWallpaper = ::launchLiveWallpaperPicker,
        onDismiss = { viewModel.setShowWallpaperSheet(false) },
      )
    }
  }
}

@Composable
private fun SolisTabContent(
  state: com.example.ui.viewmodel.SolisUiState,
  viewModel: SolisViewModel,
  onRequestGpsOrSettings: () -> Unit,
) {
  Crossfade(targetState = state.activeTab, label = "tab_crossfade") { tab ->
    when (tab) {
      SolisTab.FORECAST -> ForecastScreen(
        state = state,
        onRefresh = { viewModel.refreshGpsAndForecast() },
        onRequestGpsPermission = onRequestGpsOrSettings,
        onOpenGpsSheet = { viewModel.setShowGpsSheet(true) },
        onOpenPlaces = { viewModel.selectTab(SolisTab.PLACES) },
        onOpenWallpaper = { viewModel.setShowWallpaperSheet(true) },
        onScrubToEpoch = viewModel::scrubToEpoch,
        onReturnToLive = viewModel::returnToLive,
      )
      SolisTab.DAYLIGHT -> DaylightScreen(state = state)
      SolisTab.PLACES -> PlacesScreen(
        state = state,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onAddAndSelectPlace = viewModel::addAndSelectPlace,
        onSelectPlace = { viewModel.selectPlace(it) },
        onRemovePlace = viewModel::removePlace,
        onUseGpsClick = {
          if (state.permissionStatus == GpsPermissionStatus.DENIED || !state.isLocationEnabled) {
            onRequestGpsOrSettings()
          } else {
            val gpsPlace = state.gpsSummary?.place
            if (gpsPlace != null) {
              viewModel.selectPlace(gpsPlace)
            } else {
              viewModel.lockGpsAndLoad(setAsActive = true)
              viewModel.selectTab(SolisTab.FORECAST)
            }
          }
        },
        onOpenSettings = { viewModel.setShowSettingsSheet(true) },
        onOpenWallpaper = { viewModel.setShowWallpaperSheet(true) },
      )
    }
  }
}
