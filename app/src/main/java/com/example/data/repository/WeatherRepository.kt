package com.example.data.repository

import android.content.Context
import com.example.BuildConfig
import com.example.data.api.NetworkModule
import com.example.data.api.OpenMeteoForecastApi
import com.example.data.api.OpenMeteoGeocodingApi
import com.example.data.api.OpenMeteoResponse
import com.example.data.api.OpenWeatherApi
import com.example.data.api.OpenWeatherMapper
import com.example.domain.model.CurrentConditions
import com.example.domain.model.DailyForecast
import com.example.domain.model.ForecastBundle
import com.example.domain.model.HourlyForecast
import com.example.domain.model.SavedPlace
import com.example.domain.model.WmoCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

class WeatherRepository(
  @Suppress("UNUSED_PARAMETER") context: Context? = null,
  private val forecastApi: OpenMeteoForecastApi = NetworkModule.forecastApi,
  private val geocodingApi: OpenMeteoGeocodingApi = NetworkModule.geocodingApi,
  private val openWeatherApi: OpenWeatherApi = NetworkModule.openWeatherApi,
) {

  suspend fun fetchForecast(
    place: SavedPlace,
    preferOpenWeather: Boolean = true,
  ): Result<ForecastBundle> = withContext(Dispatchers.IO) {
    val apiKey = activeOpenWeatherKey()
    var fellBackFromOpenWeather = false

    if (preferOpenWeather && apiKey != null) {
      val owmResult = runCatching { fetchFromOpenWeather(place, apiKey) }
      if (owmResult.isSuccess) {
        return@withContext owmResult
      }
      fellBackFromOpenWeather = true
    }

    runCatching {
      val response = forecastApi.getForecast(
        latitude = place.latitude,
        longitude = place.longitude,
      )
      val provider = if (fellBackFromOpenWeather) PROVIDER_OPEN_METEO_FALLBACK else PROVIDER_OPEN_METEO
      mapOpenMeteoResponse(place, response, provider)
    }
  }

  private suspend fun fetchFromOpenWeather(
    place: SavedPlace,
    apiKey: String,
  ): ForecastBundle = coroutineScope {
    val currentDeferred = async {
      openWeatherApi.getCurrentWeather(
        lat = place.latitude,
        lon = place.longitude,
        apiKey = apiKey,
      )
    }
    val forecastDeferred = async {
      openWeatherApi.getForecast5Day(
        lat = place.latitude,
        lon = place.longitude,
        apiKey = apiKey,
      )
    }

    OpenWeatherMapper.mapToForecastBundle(
      place = place,
      current = currentDeferred.await(),
      forecast = forecastDeferred.await(),
    )
  }

  suspend fun searchPlaces(query: String): Result<List<SavedPlace>> = withContext(Dispatchers.IO) {
    val trimmed = query.trim()
    if (trimmed.length < 2) return@withContext Result.success(emptyList())
    runCatching {
      val response = geocodingApi.searchPlaces(query = trimmed, count = 10)
      response.results.orEmpty().map { dto ->
        SavedPlace(
          id = "geo_${dto.id}",
          name = dto.name,
          region = dto.admin1.orEmpty(),
          country = dto.country.orEmpty(),
          latitude = dto.latitude,
          longitude = dto.longitude,
          isCurrentGps = false,
        )
      }
    }
  }

  private fun mapOpenMeteoResponse(
    place: SavedPlace,
    dto: OpenMeteoResponse,
    providerName: String,
  ): ForecastBundle {
    val cur = dto.current ?: error("Missing current weather payload")
    val hourlyDto = dto.hourly
    val dailyDto = dto.daily

    val hourlyList = buildList {
      val times = hourlyDto?.time.orEmpty()
      for (i in times.indices) {
        add(
          HourlyForecast(
            timeEpochSec = times[i],
            temperatureC = hourlyDto?.temperature2m?.getOrNull(i) ?: cur.temperature2m,
            apparentTempC = hourlyDto?.apparentTemperature?.getOrNull(i) ?: cur.apparentTemperature,
            humidityPercent = hourlyDto?.relativeHumidity2m?.getOrNull(i) ?: cur.relativeHumidity2m,
            precipProbability = hourlyDto?.precipitationProbability?.getOrNull(i) ?: 0,
            precipitationMm = hourlyDto?.precipitation?.getOrNull(i) ?: 0.0,
            condition = WmoCondition.fromCode(hourlyDto?.weatherCode?.getOrNull(i) ?: cur.weatherCode),
            pressureHpa = hourlyDto?.surfacePressure?.getOrNull(i) ?: cur.surfacePressure,
            cloudCoverPercent = hourlyDto?.cloudCover?.getOrNull(i) ?: cur.cloudCover,
            visibilityMeters = hourlyDto?.visibility?.getOrNull(i) ?: 10_000.0,
            windSpeedKmh = hourlyDto?.windSpeed10m?.getOrNull(i) ?: cur.windSpeed10m,
            windDirectionDeg = hourlyDto?.windDirection10m?.getOrNull(i) ?: cur.windDirection10m,
            uvIndex = hourlyDto?.uvIndex?.getOrNull(i) ?: 0.0,
            isDay = (hourlyDto?.isDay?.getOrNull(i) ?: cur.isDay) == 1,
          )
        )
      }
    }

    val dailyList = buildList {
      val times = dailyDto?.time.orEmpty()
      for (i in times.indices) {
        val sunrise = dailyDto?.sunrise?.getOrNull(i) ?: (times[i] + 6 * 3600L)
        val sunset = dailyDto?.sunset?.getOrNull(i) ?: (times[i] + 18 * 3600L)
        val daylight = dailyDto?.daylightDuration?.getOrNull(i) ?: (sunset - sunrise).coerceAtLeast(0L).toDouble()
        add(
          DailyForecast(
            dateEpochSec = times[i],
            condition = WmoCondition.fromCode(dailyDto?.weatherCode?.getOrNull(i) ?: cur.weatherCode),
            tempMaxC = dailyDto?.temperature2mMax?.getOrNull(i) ?: cur.temperature2m,
            tempMinC = dailyDto?.temperature2mMin?.getOrNull(i) ?: cur.temperature2m,
            sunriseEpochSec = sunrise,
            sunsetEpochSec = sunset,
            daylightDurationSec = daylight,
            sunshineDurationSec = dailyDto?.sunshineDuration?.getOrNull(i) ?: 0.0,
            uvIndexMax = dailyDto?.uvIndexMax?.getOrNull(i) ?: 0.0,
            precipitationSumMm = dailyDto?.precipitationSum?.getOrNull(i) ?: 0.0,
            precipProbabilityMax = dailyDto?.precipitationProbabilityMax?.getOrNull(i) ?: 0,
            windSpeedMaxKmh = dailyDto?.windSpeed10mMax?.getOrNull(i) ?: cur.windSpeed10m,
            windDirectionDeg = dailyDto?.windDirection10mDominant?.getOrNull(i) ?: cur.windDirection10m,
          )
        )
      }
    }

    return ForecastBundle(
      place = place,
      latitude = dto.latitude,
      longitude = dto.longitude,
      elevationMeters = dto.elevation,
      timezoneId = dto.timezone,
      timezoneAbbreviation = dto.timezoneAbbreviation,
      utcOffsetSeconds = dto.utcOffsetSeconds,
      current = CurrentConditions(
        timeEpochSec = cur.time,
        temperatureC = cur.temperature2m,
        apparentTempC = cur.apparentTemperature,
        humidityPercent = cur.relativeHumidity2m,
        isDay = cur.isDay == 1,
        precipitationMm = cur.precipitation,
        condition = WmoCondition.fromCode(cur.weatherCode),
        cloudCoverPercent = cur.cloudCover,
        surfacePressureHpa = cur.surfacePressure,
        windSpeedKmh = cur.windSpeed10m,
        windDirectionDeg = cur.windDirection10m,
        windGustsKmh = cur.windGusts10m,
        dewPointC = OpenWeatherMapper.calculateDewPointC(cur.temperature2m, cur.relativeHumidity2m),
      ),
      hourly = hourlyList,
      daily = dailyList,
      fetchedAtEpochMs = System.currentTimeMillis(),
      providerName = providerName,
    )
  }

  companion object {
    const val PROVIDER_OPENWEATHER = "OpenWeatherMap"
    const val PROVIDER_OPEN_METEO = "Open-Meteo"
    const val PROVIDER_OPEN_METEO_FALLBACK = "Open-Meteo (fallback)"

    fun activeOpenWeatherKey(): String? {
      val key = BuildConfig.OPENWEATHER_API_KEY.trim()
      if (key.isEmpty()) return null
      if (key == "MY_OPENWEATHER_API_KEY") return null
      if (key.startsWith("YOUR_")) return null
      return key
    }

    fun isOpenWeatherConfigured(): Boolean = activeOpenWeatherKey() != null
  }
}
