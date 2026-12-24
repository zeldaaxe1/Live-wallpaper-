package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.alerts.WeatherAlert
import com.example.data.alerts.WeatherAlertHelper
import com.example.data.location.GpsLocationTracker
import com.example.data.preferences.SolisPreferencesStore
import com.example.data.repository.WeatherRepository
import com.example.domain.model.ForecastBundle
import com.example.domain.model.GpsFixState
import com.example.domain.model.GpsPermissionStatus
import com.example.domain.model.GpsTelemetry
import com.example.domain.model.PlaceWeatherSummary
import com.example.domain.model.PressureUnit
import com.example.domain.model.SavedPlace
import com.example.domain.model.TemperatureUnit
import com.example.domain.model.UserPreferences
import com.example.domain.model.WallpaperSettings
import com.example.domain.model.WallpaperSnapshot
import com.example.domain.model.WindUnit
import com.example.domain.solar.SolarEngine
import com.example.domain.solar.SolarStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SolisTab(val label: String) {
  FORECAST("Forecast"),
  DAYLIGHT("Daylight"),
  PLACES("Places"),
}

data class SolisUiState(
  val activeTab: SolisTab = SolisTab.FORECAST,
  val nowEpochSec: Long = System.currentTimeMillis() / 1000L,
  val scrubEpochSec: Long? = null,
  val preferences: UserPreferences = UserPreferences(),
  val permissionStatus: GpsPermissionStatus = GpsPermissionStatus.UNKNOWN,
  val isLocationEnabled: Boolean = true,
  val gpsFixState: GpsFixState = GpsFixState.IDLE,
  val gpsTelemetry: GpsTelemetry? = null,
  val activePlace: SavedPlace? = null,
  val activeForecast: ForecastBundle? = null,
  val activeSolarStatus: SolarStatus? = null,
  val isLoadingForecast: Boolean = false,
  val isRefreshing: Boolean = false,
  val forecastError: String? = null,
  val savedPlaces: List<SavedPlace> = emptyList(),
  val placeSummaries: Map<String, PlaceWeatherSummary> = emptyMap(),
  val gpsSummary: PlaceWeatherSummary? = null,
  val searchQuery: String = "",
  val searchResults: List<SavedPlace> = emptyList(),
  val isSearching: Boolean = false,
  val searchError: String? = null,
  val showGpsSheet: Boolean = false,
  val showSettingsSheet: Boolean = false,
  val showWallpaperSheet: Boolean = false,
  val wallpaperSettings: WallpaperSettings = WallpaperSettings(),
  val isWallpaperActive: Boolean = false,
  val activeAlerts: List<WeatherAlert> = emptyList(),
) {
  val effectiveEpochSec: Long
    get() = scrubEpochSec ?: nowEpochSec

  val isScrubbing: Boolean
    get() = scrubEpochSec != null

  val effectiveHourly: com.example.domain.model.HourlyForecast?
    get() {
      val f = activeForecast ?: return null
      if (!isScrubbing) return null
      return f.hourly.minByOrNull { kotlin.math.abs(it.timeEpochSec - effectiveEpochSec) }
    }
}

class SolisViewModel(application: Application) : AndroidViewModel(application) {

  private val gpsTracker = GpsLocationTracker(application)
  private val weatherRepo = WeatherRepository(application)
  private val prefsStore = SolisPreferencesStore(application)

  private val _uiState = MutableStateFlow(SolisUiState())
  val uiState: StateFlow<SolisUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null
  private var locationStreamJob: Job? = null
  private var hasAttemptedAutoGps = false

  init {
    startLiveClock()
    startAutoWeatherRefresh()
    observePreferencesAndPlaces()
    bootstrapInitialState()
  }

  private fun startLiveClock() {
    viewModelScope.launch {
      while (true) {
        val nowSec = System.currentTimeMillis() / 1000L
        _uiState.update { state ->
          val effSec = state.scrubEpochSec ?: nowSec
          val nextSolar = state.activeForecast?.let { SolarEngine.computeSolarStatus(it, effSec) }
          state.copy(nowEpochSec = nowSec, activeSolarStatus = nextSolar)
        }
        delay(1_000L)
      }
    }
  }

  private fun startAutoWeatherRefresh() {
    viewModelScope.launch {
      while (true) {
        val intervalMs = _uiState.value.wallpaperSettings.refreshIntervalMinutes.coerceIn(5, 60) * 60L * 1000L
        delay(intervalMs)
        refreshGpsAndForecast(setAsActive = false)
      }
    }
  }

  private fun observePreferencesAndPlaces() {
    viewModelScope.launch {
      prefsStore.preferencesFlow.collect { prefs ->
        _uiState.update { it.copy(preferences = prefs) }
      }
    }
    viewModelScope.launch {
      prefsStore.wallpaperSettingsFlow.collect { settings ->
        _uiState.update { it.copy(wallpaperSettings = settings) }
      }
    }
    viewModelScope.launch {
      prefsStore.savedPlacesFlow.collect { places ->
        _uiState.update { it.copy(savedPlaces = places) }
        refreshSummariesForSavedPlaces(places)
      }
    }
  }

  private fun bootstrapInitialState() {
    viewModelScope.launch {
      val perm = gpsTracker.checkPermissionStatus()
      val locEnabled = gpsTracker.isLocationEnabled()
      val saved = prefsStore.savedPlacesFlow.first()
      val selectedId = prefsStore.selectedPlaceIdFlow.first()

      _uiState.update {
        it.copy(
          permissionStatus = perm,
          isLocationEnabled = locEnabled,
          savedPlaces = saved,
        )
      }

      if (perm != GpsPermissionStatus.DENIED && locEnabled && selectedId == null) {
        hasAttemptedAutoGps = true
        lockGpsAndLoad(setAsActive = true)
        startLocationUpdates()
      } else {
        val initialPlace = saved.firstOrNull { it.id == selectedId } ?: saved.firstOrNull()
        if (initialPlace != null) {
          selectPlace(initialPlace, persist = false)
        }
        if (perm != GpsPermissionStatus.DENIED && locEnabled) {
          hasAttemptedAutoGps = true
          lockGpsAndLoad(setAsActive = false)
          startLocationUpdates()
        } else if (perm == GpsPermissionStatus.DENIED) {
          _uiState.update { it.copy(gpsFixState = GpsFixState.PERMISSION_NEEDED) }
        } else {
          _uiState.update { it.copy(gpsFixState = GpsFixState.DISABLED) }
        }
      }
    }
  }

  fun onPermissionResult(grantedAny: Boolean) {
    val perm = gpsTracker.checkPermissionStatus()
    val locEnabled = gpsTracker.isLocationEnabled()
    _uiState.update {
      it.copy(
        permissionStatus = perm,
        isLocationEnabled = locEnabled,
        gpsFixState = if (grantedAny && locEnabled) GpsFixState.LOCKING
        else if (!grantedAny) GpsFixState.PERMISSION_NEEDED
        else GpsFixState.DISABLED,
      )
    }
    if (grantedAny && locEnabled) {
      hasAttemptedAutoGps = true
      lockGpsAndLoad(setAsActive = true)
      startLocationUpdates()
    }
  }

  fun recheckLocationStatus() {
    val perm = gpsTracker.checkPermissionStatus()
    val locEnabled = gpsTracker.isLocationEnabled()
    val prevPerm = _uiState.value.permissionStatus
    _uiState.update { it.copy(permissionStatus = perm, isLocationEnabled = locEnabled) }
    if (perm != GpsPermissionStatus.DENIED && locEnabled && (prevPerm == GpsPermissionStatus.DENIED || !hasAttemptedAutoGps)) {
      hasAttemptedAutoGps = true
      lockGpsAndLoad(setAsActive = _uiState.value.activePlace == null || _uiState.value.activePlace?.isCurrentGps == true)
      startLocationUpdates()
    } else if (perm == GpsPermissionStatus.DENIED) {
      _uiState.update { it.copy(gpsFixState = GpsFixState.PERMISSION_NEEDED) }
    } else if (!locEnabled) {
      _uiState.update { it.copy(gpsFixState = GpsFixState.DISABLED) }
    }
  }

  fun refreshGpsAndForecast(setAsActive: Boolean = false) {
    val perm = gpsTracker.checkPermissionStatus()
    val locEnabled = gpsTracker.isLocationEnabled()
    _uiState.update {
      it.copy(
        permissionStatus = perm,
        isLocationEnabled = locEnabled,
        isRefreshing = true,
      )
    }
    val active = _uiState.value.activePlace
    if (perm != GpsPermissionStatus.DENIED && locEnabled && (setAsActive || active == null || active.isCurrentGps)) {
      lockGpsAndLoad(setAsActive = setAsActive || active == null || active.isCurrentGps)
    } else if (active != null) {
      loadForecastForPlace(active, isRefresh = true)
    } else {
      _uiState.update { it.copy(isRefreshing = false) }
    }
    refreshSummariesForSavedPlaces(_uiState.value.savedPlaces)
  }

  fun lockGpsAndLoad(setAsActive: Boolean = true) {
    viewModelScope.launch {
      val perm = gpsTracker.checkPermissionStatus()
      val locEnabled = gpsTracker.isLocationEnabled()
      if (perm == GpsPermissionStatus.DENIED) {
        _uiState.update { it.copy(gpsFixState = GpsFixState.PERMISSION_NEEDED, isRefreshing = false) }
        return@launch
      }
      if (!locEnabled) {
        _uiState.update { it.copy(gpsFixState = GpsFixState.DISABLED, isRefreshing = false) }
        return@launch
      }

      _uiState.update { it.copy(gpsFixState = GpsFixState.LOCKING) }
      val telemetry = gpsTracker.getAccurateLocation(highAccuracy = _uiState.value.preferences.highAccuracyGps)
      if (telemetry == null) {
        _uiState.update { state ->
          val fallback = state.activePlace ?: state.savedPlaces.firstOrNull()
          state.copy(
            gpsFixState = GpsFixState.UNAVAILABLE,
            isRefreshing = false,
          ).also {
            if (state.activePlace == null && fallback != null) {
              selectPlace(fallback, persist = false)
            }
          }
        }
        return@launch
      }

      val gpsPlace = SavedPlace(
        id = GPS_PLACE_ID,
        name = telemetry.placeName,
        region = telemetry.regionName,
        country = telemetry.countryName,
        latitude = telemetry.latitude,
        longitude = telemetry.longitude,
        isCurrentGps = true,
      )

      _uiState.update {
        it.copy(
          gpsTelemetry = telemetry,
          gpsFixState = GpsFixState.LOCKED,
          gpsSummary = it.gpsSummary?.copy(place = gpsPlace, isLoading = true)
            ?: PlaceWeatherSummary(place = gpsPlace, forecast = null, isLoading = true),
        )
      }

      if (setAsActive) {
        _uiState.update { it.copy(activePlace = gpsPlace, scrubEpochSec = null) }
        prefsStore.setSelectedPlaceId(null)
        loadForecastForPlace(gpsPlace, isRefresh = true)
      } else {
        fetchGpsSummary(gpsPlace)
      }
    }
  }

  private fun startLocationUpdates() {
    locationStreamJob?.cancel()
    locationStreamJob = viewModelScope.launch {
      gpsTracker.observeLocationUpdates(highAccuracy = _uiState.value.preferences.highAccuracyGps)
        .collect { rawTelemetry ->
          val geo = gpsTracker.reverseGeocode(rawTelemetry.latitude, rawTelemetry.longitude)
          val enriched = rawTelemetry.copy(
            placeName = geo.first,
            regionName = geo.second,
            countryName = geo.third,
          )
          val gpsPlace = SavedPlace(
            id = GPS_PLACE_ID,
            name = enriched.placeName,
            region = enriched.regionName,
            country = enriched.countryName,
            latitude = enriched.latitude,
            longitude = enriched.longitude,
            isCurrentGps = true,
          )
          _uiState.update { state ->
            state.copy(
              gpsTelemetry = enriched,
              gpsFixState = GpsFixState.LOCKED,
              activePlace = if (state.activePlace?.isCurrentGps == true) gpsPlace else state.activePlace,
            )
          }
        }
    }
  }

  private fun fetchGpsSummary(gpsPlace: SavedPlace) {
    viewModelScope.launch {
      weatherRepo.fetchForecast(gpsPlace, preferOpenWeather = false).onSuccess { bundle ->
        _uiState.update {
          it.copy(gpsSummary = PlaceWeatherSummary(place = gpsPlace, forecast = bundle, isLoading = false))
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            gpsSummary = PlaceWeatherSummary(
              place = gpsPlace,
              forecast = it.gpsSummary?.forecast,
              isLoading = false,
              error = err.message,
            )
          )
        }
      }
    }
  }

  fun selectPlace(place: SavedPlace, persist: Boolean = true) {
    _uiState.update {
      it.copy(
        activePlace = place,
        activeTab = SolisTab.FORECAST,
        scrubEpochSec = null,
        forecastError = null,
      )
    }
    if (persist) {
      viewModelScope.launch {
        prefsStore.setSelectedPlaceId(if (place.isCurrentGps) null else place.id)
      }
    }
    val cached = if (place.isCurrentGps) {
      _uiState.value.gpsSummary?.forecast
    } else {
      _uiState.value.placeSummaries[place.id]?.forecast
    }
    if (cached != null) {
      val effSec = _uiState.value.nowEpochSec
      _uiState.update {
        it.copy(
          activeForecast = cached.copy(place = place),
          activeSolarStatus = SolarEngine.computeSolarStatus(cached.copy(place = place), effSec),
        )
      }
    }
    loadForecastForPlace(place, isRefresh = cached != null)
  }

  private fun loadForecastForPlace(place: SavedPlace, isRefresh: Boolean = false) {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoadingForecast = !isRefresh || it.activeForecast == null,
          isRefreshing = isRefresh,
          forecastError = null,
        )
      }
      weatherRepo.fetchForecast(place)
        .onSuccess { bundle ->
          val effSec = _uiState.value.scrubEpochSec ?: (System.currentTimeMillis() / 1000L)
          val solar = SolarEngine.computeSolarStatus(bundle, effSec)
          _uiState.update { state ->
            val updatedSummaries = if (place.isCurrentGps) {
              state.placeSummaries
            } else {
              state.placeSummaries + (place.id to PlaceWeatherSummary(place, bundle))
            }
            val updatedGpsSummary = if (place.isCurrentGps) {
              PlaceWeatherSummary(place, bundle)
            } else {
              state.gpsSummary
            }
            val isActive = state.activePlace?.id == place.id
            val alerts = if (isActive) WeatherAlertHelper.evaluateAlerts(bundle) else state.activeAlerts
            if (isActive) {
              persistWallpaperSnapshot(place, bundle)
              if (state.preferences.weatherAlertsEnabled) {
                WeatherAlertHelper.notifyIfNeeded(getApplication(), bundle)
              }
            }
            state.copy(
              activeForecast = if (isActive) bundle else state.activeForecast,
              activeSolarStatus = if (isActive) solar else state.activeSolarStatus,
              activeAlerts = alerts,
              placeSummaries = updatedSummaries,
              gpsSummary = updatedGpsSummary,
              isLoadingForecast = false,
              isRefreshing = false,
              forecastError = null,
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingForecast = false,
              isRefreshing = false,
              forecastError = err.message ?: "Unable to reach weather service. Check your connection.",
            )
          }
        }
    }
  }

  private fun refreshSummariesForSavedPlaces(places: List<SavedPlace>) {
    viewModelScope.launch {
      coroutineScope {
        places.map { place ->
          async {
            val result = weatherRepo.fetchForecast(place, preferOpenWeather = false)
            result.getOrNull()?.let { bundle ->
              _uiState.update { state ->
                state.copy(
                  placeSummaries = state.placeSummaries + (place.id to PlaceWeatherSummary(place, bundle))
                )
              }
            }
          }
        }.awaitAll()
      }
    }
  }

  fun onSearchQueryChanged(query: String) {
    _uiState.update { it.copy(searchQuery = query, searchError = null) }
    searchJob?.cancel()
    if (query.trim().length < 2) {
      _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
      return
    }
    searchJob = viewModelScope.launch {
      delay(320L)
      _uiState.update { it.copy(isSearching = true, searchError = null) }
      weatherRepo.searchPlaces(query)
        .onSuccess { results ->
          _uiState.update { it.copy(searchResults = results, isSearching = false) }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(isSearching = false, searchError = err.message ?: "Search failed")
          }
        }
    }
  }

  fun addAndSelectPlace(place: SavedPlace) {
    viewModelScope.launch {
      val current = _uiState.value.savedPlaces
      val updated = if (current.any { it.id == place.id }) current else listOf(place) + current
      prefsStore.savePlaces(updated)
      _uiState.update {
        it.copy(
          savedPlaces = updated,
          searchQuery = "",
          searchResults = emptyList(),
        )
      }
      selectPlace(place)
    }
  }

  fun removePlace(placeId: String) {
    viewModelScope.launch {
      val updated = _uiState.value.savedPlaces.filterNot { it.id == placeId }
      prefsStore.savePlaces(updated)
      _uiState.update { state ->
        state.copy(
          savedPlaces = updated,
          placeSummaries = state.placeSummaries - placeId,
        )
      }
    }
  }

  fun selectTab(tab: SolisTab) {
    _uiState.update { it.copy(activeTab = tab) }
  }

  fun scrubToEpoch(epochSec: Long) {
    _uiState.update { state ->
      val nextSolar = state.activeForecast?.let { SolarEngine.computeSolarStatus(it, epochSec) }
      state.copy(scrubEpochSec = epochSec, activeSolarStatus = nextSolar)
    }
  }

  fun returnToLive() {
    _uiState.update { state ->
      val nextSolar = state.activeForecast?.let { SolarEngine.computeSolarStatus(it, state.nowEpochSec) }
      state.copy(scrubEpochSec = null, activeSolarStatus = nextSolar)
    }
  }

  fun setShowGpsSheet(show: Boolean) {
    _uiState.update { it.copy(showGpsSheet = show) }
  }

  fun setShowSettingsSheet(show: Boolean) {
    _uiState.update { it.copy(showSettingsSheet = show) }
  }

  fun setShowWallpaperSheet(show: Boolean) {
    _uiState.update { it.copy(showWallpaperSheet = show) }
  }

  fun setWallpaperActive(active: Boolean) {
    _uiState.update { it.copy(isWallpaperActive = active) }
  }

  fun updateWallpaperSettings(transform: (WallpaperSettings) -> WallpaperSettings) {
    viewModelScope.launch {
      prefsStore.updateWallpaperSettings(transform)
    }
  }

  private fun persistWallpaperSnapshot(place: SavedPlace, bundle: ForecastBundle) {
    val today = bundle.daily.firstOrNull()
    val nowSec = System.currentTimeMillis() / 1000L
    val startIdx = bundle.hourly.indexOfFirst { it.timeEpochSec >= nowSec - 1800L }.coerceAtLeast(0)
    val upcoming = bundle.hourly.drop(startIdx).take(5).map { h ->
      com.example.domain.model.WallpaperHourlyItem(
        timeEpochSec = h.timeEpochSec,
        temperatureC = h.temperatureC,
        weatherCode = h.condition.code,
        precipProbability = h.precipProbability,
        isDay = h.isDay,
      )
    }
    val snap = WallpaperSnapshot(
      placeName = place.name,
      latitude = bundle.latitude,
      longitude = bundle.longitude,
      utcOffsetSeconds = bundle.utcOffsetSeconds,
      timezoneAbbreviation = bundle.timezoneAbbreviation,
      temperatureC = bundle.current.temperatureC,
      weatherCode = bundle.current.condition.code,
      sunriseEpochSec = today?.sunriseEpochSec ?: (bundle.current.timeEpochSec - 18_000L),
      sunsetEpochSec = today?.sunsetEpochSec ?: (bundle.current.timeEpochSec + 18_000L),
      updatedAtEpochMs = System.currentTimeMillis(),
      isCurrentGps = place.isCurrentGps,
      apparentTempC = bundle.current.apparentTempC,
      tempMaxC = today?.tempMaxC,
      tempMinC = today?.tempMinC,
      humidityPercent = bundle.current.humidityPercent,
      windSpeedKmh = bundle.current.windSpeedKmh,
      precipProbability = upcoming.firstOrNull()?.precipProbability ?: today?.precipProbabilityMax,
      hourlyPreview = upcoming,
    )
    viewModelScope.launch {
      prefsStore.saveWallpaperSnapshot(snap)
    }
  }

  fun setTemperatureUnit(unit: TemperatureUnit) {
    viewModelScope.launch {
      prefsStore.updatePreferences { it.copy(temperatureUnit = unit) }
    }
  }

  fun setWindUnit(unit: WindUnit) {
    viewModelScope.launch {
      prefsStore.updatePreferences { it.copy(windUnit = unit) }
    }
  }

  fun setPressureUnit(unit: PressureUnit) {
    viewModelScope.launch {
      prefsStore.updatePreferences { it.copy(pressureUnit = unit) }
    }
  }

  fun setUse24HourTime(use24h: Boolean) {
    viewModelScope.launch {
      prefsStore.updatePreferences { it.copy(use24HourTime = use24h) }
    }
  }

  fun setHighAccuracyGps(enabled: Boolean) {
    viewModelScope.launch {
      prefsStore.updatePreferences { it.copy(highAccuracyGps = enabled) }
      if (_uiState.value.permissionStatus != GpsPermissionStatus.DENIED && _uiState.value.isLocationEnabled) {
        startLocationUpdates()
        lockGpsAndLoad(setAsActive = _uiState.value.activePlace?.isCurrentGps == true)
      }
    }
  }

  fun setWeatherAlertsEnabled(enabled: Boolean) {
    viewModelScope.launch {
      prefsStore.updatePreferences { it.copy(weatherAlertsEnabled = enabled) }
      if (enabled) {
        _uiState.value.activeForecast?.let { bundle ->
          WeatherAlertHelper.notifyIfNeeded(getApplication(), bundle)
        }
      }
    }
  }

  companion object {
    const val GPS_PLACE_ID = "current_gps_location"
  }
}
