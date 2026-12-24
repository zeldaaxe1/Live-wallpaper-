package com.example.data.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class OpenMeteoResponse(
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val elevation: Double = 0.0,
  @Json(name = "utc_offset_seconds") val utcOffsetSeconds: Int = 0,
  val timezone: String = "UTC",
  @Json(name = "timezone_abbreviation") val timezoneAbbreviation: String = "UTC",
  val current: CurrentDto? = null,
  val hourly: HourlyDto? = null,
  val daily: DailyDto? = null,
)

@JsonClass(generateAdapter = true)
data class CurrentDto(
  val time: Long = 0L,
  @Json(name = "temperature_2m") val temperature2m: Double = 0.0,
  @Json(name = "relative_humidity_2m") val relativeHumidity2m: Int = 0,
  @Json(name = "apparent_temperature") val apparentTemperature: Double = 0.0,
  @Json(name = "is_day") val isDay: Int = 1,
  val precipitation: Double = 0.0,
  @Json(name = "weather_code") val weatherCode: Int = 0,
  @Json(name = "cloud_cover") val cloudCover: Int = 0,
  @Json(name = "surface_pressure") val surfacePressure: Double = 1013.25,
  @Json(name = "wind_speed_10m") val windSpeed10m: Double = 0.0,
  @Json(name = "wind_direction_10m") val windDirection10m: Int = 0,
  @Json(name = "wind_gusts_10m") val windGusts10m: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class HourlyDto(
  val time: List<Long> = emptyList(),
  @Json(name = "temperature_2m") val temperature2m: List<Double?> = emptyList(),
  @Json(name = "relative_humidity_2m") val relativeHumidity2m: List<Int?> = emptyList(),
  @Json(name = "apparent_temperature") val apparentTemperature: List<Double?> = emptyList(),
  @Json(name = "precipitation_probability") val precipitationProbability: List<Int?> = emptyList(),
  val precipitation: List<Double?> = emptyList(),
  @Json(name = "weather_code") val weatherCode: List<Int?> = emptyList(),
  @Json(name = "surface_pressure") val surfacePressure: List<Double?> = emptyList(),
  @Json(name = "cloud_cover") val cloudCover: List<Int?> = emptyList(),
  val visibility: List<Double?> = emptyList(),
  @Json(name = "wind_speed_10m") val windSpeed10m: List<Double?> = emptyList(),
  @Json(name = "wind_direction_10m") val windDirection10m: List<Int?> = emptyList(),
  @Json(name = "uv_index") val uvIndex: List<Double?> = emptyList(),
  @Json(name = "is_day") val isDay: List<Int?> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class DailyDto(
  val time: List<Long> = emptyList(),
  @Json(name = "weather_code") val weatherCode: List<Int?> = emptyList(),
  @Json(name = "temperature_2m_max") val temperature2mMax: List<Double?> = emptyList(),
  @Json(name = "temperature_2m_min") val temperature2mMin: List<Double?> = emptyList(),
  val sunrise: List<Long?> = emptyList(),
  val sunset: List<Long?> = emptyList(),
  @Json(name = "daylight_duration") val daylightDuration: List<Double?> = emptyList(),
  @Json(name = "sunshine_duration") val sunshineDuration: List<Double?> = emptyList(),
  @Json(name = "uv_index_max") val uvIndexMax: List<Double?> = emptyList(),
  @Json(name = "precipitation_sum") val precipitationSum: List<Double?> = emptyList(),
  @Json(name = "precipitation_probability_max") val precipitationProbabilityMax: List<Int?> = emptyList(),
  @Json(name = "wind_speed_10m_max") val windSpeed10mMax: List<Double?> = emptyList(),
  @Json(name = "wind_direction_10m_dominant") val windDirection10mDominant: List<Int?> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GeocodingResponse(
  val results: List<GeocodingResultDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GeocodingResultDto(
  val id: Long = 0L,
  val name: String = "",
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val country: String? = null,
  val admin1: String? = null,
  val timezone: String? = null,
)
