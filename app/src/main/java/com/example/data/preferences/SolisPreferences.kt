package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.PressureUnit
import com.example.domain.model.SavedPlace
import com.example.domain.model.TemperatureUnit
import com.example.domain.model.UserPreferences
import com.example.domain.model.WallpaperSettings
import com.example.domain.model.WallpaperSnapshot
import com.example.domain.model.WindUnit
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.solisDataStore: DataStore<Preferences> by preferencesDataStore(name = "solis_prefs")

class SolisPreferencesStore(private val context: Context) {

  private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val placeListType = Types.newParameterizedType(List::class.java, SavedPlace::class.java)
  private val placeListAdapter = moshi.adapter<List<SavedPlace>>(placeListType)
  private val snapshotAdapter = moshi.adapter(WallpaperSnapshot::class.java)
  private val wallpaperSettingsAdapter = moshi.adapter(WallpaperSettings::class.java)

  private object Keys {
    val TEMP_UNIT = stringPreferencesKey("temp_unit")
    val WIND_UNIT = stringPreferencesKey("wind_unit")
    val PRESSURE_UNIT = stringPreferencesKey("pressure_unit")
    val USE_24H = booleanPreferencesKey("use_24h")
    val HIGH_ACCURACY_GPS = booleanPreferencesKey("high_accuracy_gps")
    val WEATHER_ALERTS = booleanPreferencesKey("weather_alerts_enabled")
    val SAVED_PLACES = stringPreferencesKey("saved_places_json")
    val SELECTED_PLACE_ID = stringPreferencesKey("selected_place_id")
    val WALLPAPER_SNAPSHOT = stringPreferencesKey("wallpaper_snapshot_json")
    val WALLPAPER_SETTINGS = stringPreferencesKey("wallpaper_settings_json")
  }

  val preferencesFlow: Flow<UserPreferences> = context.solisDataStore.data.map { prefs ->
    UserPreferences(
      temperatureUnit = prefs[Keys.TEMP_UNIT]
        ?.let { runCatching { TemperatureUnit.valueOf(it) }.getOrNull() }
        ?: TemperatureUnit.CELSIUS,
      windUnit = prefs[Keys.WIND_UNIT]
        ?.let { runCatching { WindUnit.valueOf(it) }.getOrNull() }
        ?: WindUnit.KMH,
      pressureUnit = prefs[Keys.PRESSURE_UNIT]
        ?.let { runCatching { PressureUnit.valueOf(it) }.getOrNull() }
        ?: PressureUnit.HPA,
      use24HourTime = prefs[Keys.USE_24H] ?: false,
      highAccuracyGps = prefs[Keys.HIGH_ACCURACY_GPS] ?: true,
      weatherAlertsEnabled = prefs[Keys.WEATHER_ALERTS] ?: false,
    )
  }

  val savedPlacesFlow: Flow<List<SavedPlace>> = context.solisDataStore.data.map { prefs ->
    val json = prefs[Keys.SAVED_PLACES]
    if (json.isNullOrBlank()) {
      defaultPlaces()
    } else {
      runCatching { placeListAdapter.fromJson(json) }.getOrNull() ?: defaultPlaces()
    }
  }

  val selectedPlaceIdFlow: Flow<String?> = context.solisDataStore.data.map { prefs ->
    prefs[Keys.SELECTED_PLACE_ID]
  }

  val wallpaperSnapshotFlow: Flow<WallpaperSnapshot?> = context.solisDataStore.data.map { prefs ->
    val json = prefs[Keys.WALLPAPER_SNAPSHOT] ?: return@map null
    runCatching { snapshotAdapter.fromJson(json) }.getOrNull()
  }

  val wallpaperSettingsFlow: Flow<WallpaperSettings> = context.solisDataStore.data.map { prefs ->
    val json = prefs[Keys.WALLPAPER_SETTINGS] ?: return@map WallpaperSettings()
    runCatching { wallpaperSettingsAdapter.fromJson(json) }.getOrNull() ?: WallpaperSettings()
  }

  suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
    context.solisDataStore.edit { prefs ->
      val current = UserPreferences(
        temperatureUnit = prefs[Keys.TEMP_UNIT]
          ?.let { runCatching { TemperatureUnit.valueOf(it) }.getOrNull() }
          ?: TemperatureUnit.CELSIUS,
        windUnit = prefs[Keys.WIND_UNIT]
          ?.let { runCatching { WindUnit.valueOf(it) }.getOrNull() }
          ?: WindUnit.KMH,
        pressureUnit = prefs[Keys.PRESSURE_UNIT]
          ?.let { runCatching { PressureUnit.valueOf(it) }.getOrNull() }
          ?: PressureUnit.HPA,
        use24HourTime = prefs[Keys.USE_24H] ?: false,
        highAccuracyGps = prefs[Keys.HIGH_ACCURACY_GPS] ?: true,
        weatherAlertsEnabled = prefs[Keys.WEATHER_ALERTS] ?: false,
      )
      val next = transform(current)
      prefs[Keys.TEMP_UNIT] = next.temperatureUnit.name
      prefs[Keys.WIND_UNIT] = next.windUnit.name
      prefs[Keys.PRESSURE_UNIT] = next.pressureUnit.name
      prefs[Keys.USE_24H] = next.use24HourTime
      prefs[Keys.HIGH_ACCURACY_GPS] = next.highAccuracyGps
      prefs[Keys.WEATHER_ALERTS] = next.weatherAlertsEnabled
    }
  }

  suspend fun updateWallpaperSettings(transform: (WallpaperSettings) -> WallpaperSettings) {
    context.solisDataStore.edit { prefs ->
      val current = prefs[Keys.WALLPAPER_SETTINGS]
        ?.let { runCatching { wallpaperSettingsAdapter.fromJson(it) }.getOrNull() }
        ?: WallpaperSettings()
      prefs[Keys.WALLPAPER_SETTINGS] = wallpaperSettingsAdapter.toJson(transform(current))
    }
  }

  suspend fun saveWallpaperSnapshot(snapshot: WallpaperSnapshot) {
    context.solisDataStore.edit { prefs ->
      prefs[Keys.WALLPAPER_SNAPSHOT] = snapshotAdapter.toJson(snapshot)
    }
  }

  suspend fun savePlaces(places: List<SavedPlace>) {
    context.solisDataStore.edit { prefs ->
      prefs[Keys.SAVED_PLACES] = placeListAdapter.toJson(places.filter { !it.isCurrentGps })
    }
  }

  suspend fun setSelectedPlaceId(placeId: String?) {
    context.solisDataStore.edit { prefs ->
      if (placeId == null) prefs.remove(Keys.SELECTED_PLACE_ID)
      else prefs[Keys.SELECTED_PLACE_ID] = placeId
    }
  }

  private fun defaultPlaces(): List<SavedPlace> = listOf(
    SavedPlace(
      id = "city_tokyo",
      name = "Tokyo",
      region = "Tokyo",
      country = "Japan",
      latitude = 35.6762,
      longitude = 139.6503,
    ),
    SavedPlace(
      id = "city_london",
      name = "London",
      region = "England",
      country = "United Kingdom",
      latitude = 51.5072,
      longitude = -0.1276,
    ),
    SavedPlace(
      id = "city_newyork",
      name = "New York",
      region = "New York",
      country = "United States",
      latitude = 40.7128,
      longitude = -74.0060,
    ),
  )
}
