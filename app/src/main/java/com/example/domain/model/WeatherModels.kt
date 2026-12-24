package com.example.domain.model

import com.squareup.moshi.JsonClass

enum class TemperatureUnit(val symbol: String) {
  CELSIUS("°C"),
  FAHRENHEIT("°F"),
}

enum class WindUnit(val label: String) {
  KMH("km/h"),
  MPH("mph"),
  MS("m/s"),
}

enum class PressureUnit(val label: String) {
  HPA("hPa"),
  INHG("inHg"),
}

@JsonClass(generateAdapter = true)
data class UserPreferences(
  val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
  val windUnit: WindUnit = WindUnit.KMH,
  val pressureUnit: PressureUnit = PressureUnit.HPA,
  val use24HourTime: Boolean = false,
  val highAccuracyGps: Boolean = true,
  val weatherAlertsEnabled: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class WallpaperSettings(
  val showWeatherOverlay: Boolean = true,
  val showPhaseLocation: Boolean = true,
  val showHorizonRidges: Boolean = true,
  val liveWeatherEffects: Boolean = true,
  val subtleParallax: Boolean = true,
  val showHourlyStrip: Boolean = true,
  val showSolarBar: Boolean = true,
  val batterySaverNightMode: Boolean = true,
  val doubleTapToRefresh: Boolean = true,
  val refreshIntervalMinutes: Int = 5,
)

@JsonClass(generateAdapter = true)
data class WallpaperHourlyItem(
  val timeEpochSec: Long,
  val temperatureC: Double,
  val weatherCode: Int,
  val precipProbability: Int,
  val isDay: Boolean,
)

@JsonClass(generateAdapter = true)
data class WallpaperSnapshot(
  val placeName: String,
  val latitude: Double,
  val longitude: Double,
  val utcOffsetSeconds: Int,
  val timezoneAbbreviation: String,
  val temperatureC: Double,
  val weatherCode: Int,
  val sunriseEpochSec: Long,
  val sunsetEpochSec: Long,
  val updatedAtEpochMs: Long,
  val isCurrentGps: Boolean = false,
  val apparentTempC: Double? = null,
  val tempMaxC: Double? = null,
  val tempMinC: Double? = null,
  val humidityPercent: Int? = null,
  val windSpeedKmh: Double? = null,
  val precipProbability: Int? = null,
  val hourlyPreview: List<WallpaperHourlyItem> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SavedPlace(
  val id: String,
  val name: String,
  val region: String = "",
  val country: String = "",
  val latitude: Double,
  val longitude: Double,
  val isCurrentGps: Boolean = false,
) {
  val subtitle: String
    get() = listOf(region, country).filter { it.isNotBlank() }.joinToString(", ")
}

enum class GpsPermissionStatus {
  UNKNOWN,
  GRANTED_PRECISE,
  GRANTED_APPROXIMATE,
  DENIED,
}

enum class GpsFixState {
  IDLE,
  LOCKING,
  LOCKED,
  UNAVAILABLE,
  DISABLED,
  PERMISSION_NEEDED,
}

data class GpsTelemetry(
  val latitude: Double,
  val longitude: Double,
  val accuracyMeters: Float?,
  val altitudeMeters: Double?,
  val provider: String,
  val fixTimeMillis: Long,
  val placeName: String,
  val regionName: String = "",
  val countryName: String = "",
  val isPrecise: Boolean,
)

enum class WeatherCategory {
  CLEAR,
  PARTLY_CLOUDY,
  CLOUDY,
  FOG,
  DRIZZLE,
  RAIN,
  FREEZING_RAIN,
  SNOW,
  SHOWER,
  THUNDERSTORM,
}

data class WmoCondition(
  val code: Int,
  val label: String,
  val shortLabel: String,
  val category: WeatherCategory,
) {
  val isWet: Boolean
    get() = category in setOf(
      WeatherCategory.DRIZZLE,
      WeatherCategory.RAIN,
      WeatherCategory.FREEZING_RAIN,
      WeatherCategory.SHOWER,
      WeatherCategory.THUNDERSTORM,
    )

  val isSnow: Boolean
    get() = category == WeatherCategory.SNOW

  val isOvercast: Boolean
    get() = category in setOf(
      WeatherCategory.CLOUDY,
      WeatherCategory.FOG,
      WeatherCategory.RAIN,
      WeatherCategory.FREEZING_RAIN,
      WeatherCategory.DRIZZLE,
      WeatherCategory.SHOWER,
      WeatherCategory.THUNDERSTORM,
    )

  companion object {
    fun fromCode(code: Int): WmoCondition = when (code) {
      0 -> WmoCondition(code, "Clear Sky", "Clear", WeatherCategory.CLEAR)
      1 -> WmoCondition(code, "Mainly Clear", "Clear", WeatherCategory.CLEAR)
      2 -> WmoCondition(code, "Partly Cloudy", "Partly", WeatherCategory.PARTLY_CLOUDY)
      3 -> WmoCondition(code, "Overcast", "Cloudy", WeatherCategory.CLOUDY)
      45 -> WmoCondition(code, "Fog", "Fog", WeatherCategory.FOG)
      48 -> WmoCondition(code, "Rime Fog", "Fog", WeatherCategory.FOG)
      51 -> WmoCondition(code, "Light Drizzle", "Drizzle", WeatherCategory.DRIZZLE)
      53 -> WmoCondition(code, "Moderate Drizzle", "Drizzle", WeatherCategory.DRIZZLE)
      55 -> WmoCondition(code, "Dense Drizzle", "Drizzle", WeatherCategory.DRIZZLE)
      56, 57 -> WmoCondition(code, "Freezing Drizzle", "Ice", WeatherCategory.FREEZING_RAIN)
      61 -> WmoCondition(code, "Light Rain", "Rain", WeatherCategory.RAIN)
      63 -> WmoCondition(code, "Moderate Rain", "Rain", WeatherCategory.RAIN)
      65 -> WmoCondition(code, "Heavy Rain", "Heavy Rain", WeatherCategory.RAIN)
      66, 67 -> WmoCondition(code, "Freezing Rain", "Ice Rain", WeatherCategory.FREEZING_RAIN)
      71 -> WmoCondition(code, "Light Snow", "Snow", WeatherCategory.SNOW)
      73 -> WmoCondition(code, "Moderate Snow", "Snow", WeatherCategory.SNOW)
      75 -> WmoCondition(code, "Heavy Snow", "Heavy Snow", WeatherCategory.SNOW)
      77 -> WmoCondition(code, "Snow Grains", "Snow", WeatherCategory.SNOW)
      80 -> WmoCondition(code, "Light Showers", "Showers", WeatherCategory.SHOWER)
      81 -> WmoCondition(code, "Rain Showers", "Showers", WeatherCategory.SHOWER)
      82 -> WmoCondition(code, "Violent Showers", "Storm", WeatherCategory.SHOWER)
      85, 86 -> WmoCondition(code, "Snow Showers", "Snow", WeatherCategory.SNOW)
      95 -> WmoCondition(code, "Thunderstorm", "T-Storm", WeatherCategory.THUNDERSTORM)
      96, 99 -> WmoCondition(code, "Thunderstorm & Hail", "Hail Storm", WeatherCategory.THUNDERSTORM)
      else -> WmoCondition(code, "Unknown", "Clear", WeatherCategory.PARTLY_CLOUDY)
    }
  }
}

data class CurrentConditions(
  val timeEpochSec: Long,
  val temperatureC: Double,
  val apparentTempC: Double,
  val humidityPercent: Int,
  val isDay: Boolean,
  val precipitationMm: Double,
  val condition: WmoCondition,
  val cloudCoverPercent: Int,
  val surfacePressureHpa: Double,
  val windSpeedKmh: Double,
  val windDirectionDeg: Int,
  val windGustsKmh: Double,
  val dewPointC: Double,
)

data class HourlyForecast(
  val timeEpochSec: Long,
  val temperatureC: Double,
  val apparentTempC: Double,
  val humidityPercent: Int,
  val precipProbability: Int,
  val precipitationMm: Double,
  val condition: WmoCondition,
  val pressureHpa: Double,
  val cloudCoverPercent: Int,
  val visibilityMeters: Double,
  val windSpeedKmh: Double,
  val windDirectionDeg: Int,
  val uvIndex: Double,
  val isDay: Boolean,
)

data class DailyForecast(
  val dateEpochSec: Long,
  val condition: WmoCondition,
  val tempMaxC: Double,
  val tempMinC: Double,
  val sunriseEpochSec: Long,
  val sunsetEpochSec: Long,
  val daylightDurationSec: Double,
  val sunshineDurationSec: Double,
  val uvIndexMax: Double,
  val precipitationSumMm: Double,
  val precipProbabilityMax: Int,
  val windSpeedMaxKmh: Double,
  val windDirectionDeg: Int,
)

data class ForecastBundle(
  val place: SavedPlace,
  val latitude: Double,
  val longitude: Double,
  val elevationMeters: Double,
  val timezoneId: String,
  val timezoneAbbreviation: String,
  val utcOffsetSeconds: Int,
  val current: CurrentConditions,
  val hourly: List<HourlyForecast>,
  val daily: List<DailyForecast>,
  val fetchedAtEpochMs: Long,
  val providerName: String = "Open-Meteo",
) {
  val currentUvIndex: Double
    get() = hourly.minByOrNull { kotlin.math.abs(it.timeEpochSec - current.timeEpochSec) }?.uvIndex ?: 0.0

  val currentVisibilityMeters: Double
    get() = hourly.minByOrNull { kotlin.math.abs(it.timeEpochSec - current.timeEpochSec) }?.visibilityMeters ?: 10000.0
}

data class PlaceWeatherSummary(
  val place: SavedPlace,
  val forecast: ForecastBundle?,
  val isLoading: Boolean = false,
  val error: String? = null,
)
