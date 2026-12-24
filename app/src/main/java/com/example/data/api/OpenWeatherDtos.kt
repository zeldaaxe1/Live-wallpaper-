package com.example.data.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class OwmCoordDto(
  @Json(name = "lon") val lon: Double = 0.0,
  @Json(name = "lat") val lat: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class OwmWeatherDto(
  @Json(name = "id") val id: Int = 800,
  @Json(name = "main") val main: String = "Clear",
  @Json(name = "description") val description: String = "clear sky",
  @Json(name = "icon") val icon: String = "01d",
)

@JsonClass(generateAdapter = true)
data class OwmMainDto(
  @Json(name = "temp") val temp: Double = 0.0,
  @Json(name = "feels_like") val feelsLike: Double = 0.0,
  @Json(name = "temp_min") val tempMin: Double = 0.0,
  @Json(name = "temp_max") val tempMax: Double = 0.0,
  @Json(name = "pressure") val pressure: Double = 1013.0,
  @Json(name = "humidity") val humidity: Int = 50,
)

@JsonClass(generateAdapter = true)
data class OwmWindDto(
  @Json(name = "speed") val speedMs: Double = 0.0,
  @Json(name = "deg") val deg: Int = 0,
  @Json(name = "gust") val gustMs: Double? = null,
)

@JsonClass(generateAdapter = true)
data class OwmCloudsDto(
  @Json(name = "all") val all: Int = 0,
)

@JsonClass(generateAdapter = true)
data class OwmRainDto(
  @Json(name = "1h") val oneHour: Double? = null,
  @Json(name = "3h") val threeHours: Double? = null,
)

@JsonClass(generateAdapter = true)
data class OwmSnowDto(
  @Json(name = "1h") val oneHour: Double? = null,
  @Json(name = "3h") val threeHours: Double? = null,
)

@JsonClass(generateAdapter = true)
data class OwmSysDto(
  @Json(name = "sunrise") val sunrise: Long? = null,
  @Json(name = "sunset") val sunset: Long? = null,
  @Json(name = "pod") val partOfDay: String? = null,
)

@JsonClass(generateAdapter = true)
data class OwmCurrentResponseDto(
  @Json(name = "coord") val coord: OwmCoordDto? = null,
  @Json(name = "weather") val weather: List<OwmWeatherDto> = emptyList(),
  @Json(name = "main") val main: OwmMainDto? = null,
  @Json(name = "visibility") val visibilityMeters: Int? = null,
  @Json(name = "wind") val wind: OwmWindDto? = null,
  @Json(name = "clouds") val clouds: OwmCloudsDto? = null,
  @Json(name = "rain") val rain: OwmRainDto? = null,
  @Json(name = "snow") val snow: OwmSnowDto? = null,
  @Json(name = "dt") val dt: Long = 0L,
  @Json(name = "sys") val sys: OwmSysDto? = null,
  @Json(name = "timezone") val timezoneOffsetSec: Int = 0,
  @Json(name = "name") val name: String = "",
)

@JsonClass(generateAdapter = true)
data class OwmForecastCityDto(
  @Json(name = "timezone") val timezoneOffsetSec: Int = 0,
  @Json(name = "sunrise") val sunrise: Long? = null,
  @Json(name = "sunset") val sunset: Long? = null,
)

@JsonClass(generateAdapter = true)
data class OwmForecastItemDto(
  @Json(name = "dt") val dt: Long = 0L,
  @Json(name = "main") val main: OwmMainDto? = null,
  @Json(name = "weather") val weather: List<OwmWeatherDto> = emptyList(),
  @Json(name = "clouds") val clouds: OwmCloudsDto? = null,
  @Json(name = "wind") val wind: OwmWindDto? = null,
  @Json(name = "visibility") val visibilityMeters: Int? = null,
  @Json(name = "pop") val pop: Double? = null,
  @Json(name = "rain") val rain: OwmRainDto? = null,
  @Json(name = "snow") val snow: OwmSnowDto? = null,
  @Json(name = "sys") val sys: OwmSysDto? = null,
)

@JsonClass(generateAdapter = true)
data class OwmForecastResponseDto(
  @Json(name = "list") val list: List<OwmForecastItemDto> = emptyList(),
  @Json(name = "city") val city: OwmForecastCityDto? = null,
)
