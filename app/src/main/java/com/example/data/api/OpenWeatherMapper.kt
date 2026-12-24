package com.example.data.api

import com.example.domain.model.CurrentConditions
import com.example.domain.model.DailyForecast
import com.example.domain.model.ForecastBundle
import com.example.domain.model.HourlyForecast
import com.example.domain.model.SavedPlace
import com.example.domain.model.WmoCondition
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

object OpenWeatherMapper {

  /**
   * Maps OpenWeatherMap weather condition IDs (2xx–8xx) to WMO weather codes so existing
   * sky animations, icons, and severe weather alerts work unchanged.
   */
  fun owmIdToWmoCode(id: Int): Int = when (id) {
    in 200..232 -> 95                 // Thunderstorm
    300 -> 51                         // Light drizzle
    301, 310, 311 -> 53               // Moderate drizzle
    302, 312, 313, 314, 321 -> 55     // Dense drizzle
    500 -> 61                         // Light rain
    501 -> 63                         // Moderate rain
    502, 503, 504 -> 65               // Heavy / extreme rain
    511 -> 66                         // Freezing rain
    520 -> 80                         // Light shower rain
    521 -> 81                         // Shower rain
    522, 531 -> 82                    // Heavy / ragged shower rain
    600 -> 71                         // Light snow
    601 -> 73                         // Snow
    602 -> 75                         // Heavy snow
    611, 612, 613, 615, 616 -> 66     // Sleet / rain & snow
    620, 621, 622 -> 85               // Snow showers
    in 701..781 -> 45                 // Mist / fog / haze / smoke
    800 -> 0                          // Clear sky
    801 -> 1                          // Few clouds
    802 -> 2                          // Scattered clouds
    803, 804 -> 3                     // Broken / overcast clouds
    else -> 2
  }

  fun mapToForecastBundle(
    place: SavedPlace,
    current: OwmCurrentResponseDto,
    forecast: OwmForecastResponseDto,
  ): ForecastBundle {
    val curMain = current.main ?: error("OpenWeatherMap missing current main payload")
    val curWeather = current.weather.firstOrNull()
    val utcOffsetSec = forecast.city?.timezoneOffsetSec ?: current.timezoneOffsetSec
    val tzAbbrev = formatUtcOffset(utcOffsetSec)

    val lat = current.coord?.lat ?: place.latitude
    val lon = current.coord?.lon ?: place.longitude
    val nowSec = current.dt.takeIf { it > 0L } ?: (System.currentTimeMillis() / 1000L)
    val baseSunrise = current.sys?.sunrise ?: forecast.city?.sunrise ?: (nowSec - 18_000L)
    val baseSunset = current.sys?.sunset ?: forecast.city?.sunset ?: (nowSec + 18_000L)
    val isDayNow = curWeather?.icon?.endsWith("d") ?: (nowSec in baseSunrise..baseSunset)

    val curWindKmh = (current.wind?.speedMs ?: 0.0) * 3.6
    val curGustKmh = (current.wind?.gustMs ?: current.wind?.speedMs ?: 0.0) * 3.6
    val curWindDeg = current.wind?.deg ?: 0
    val curPrecipMm = (current.rain?.oneHour ?: 0.0) + (current.snow?.oneHour ?: 0.0)
    val curCloudCover = (current.clouds?.all ?: 0).coerceIn(0, 100)
    val curVisMeters = (current.visibilityMeters ?: 10_000).toDouble()
    val curHumidity = curMain.humidity.coerceIn(0, 100)
    val curWmo = WmoCondition.fromCode(owmIdToWmoCode(curWeather?.id ?: 800))

    val hourlyList = forecast.list.map { item ->
      val m = item.main ?: curMain
      val w = item.weather.firstOrNull()
      val precipMm = (item.rain?.threeHours ?: 0.0) + (item.snow?.threeHours ?: 0.0)
      val precipPct = ((item.pop ?: 0.0) * 100.0).roundToInt().coerceIn(0, 100)
      val itemIsDay = when (item.sys?.partOfDay) {
        "d" -> true
        "n" -> false
        else -> w?.icon?.endsWith("d") ?: isDayNow
      }
      HourlyForecast(
        timeEpochSec = item.dt,
        temperatureC = m.temp,
        apparentTempC = m.feelsLike,
        humidityPercent = m.humidity.coerceIn(0, 100),
        precipProbability = precipPct,
        precipitationMm = precipMm / 3.0,
        condition = WmoCondition.fromCode(owmIdToWmoCode(w?.id ?: curWeather?.id ?: 800)),
        pressureHpa = m.pressure,
        cloudCoverPercent = (item.clouds?.all ?: curCloudCover).coerceIn(0, 100),
        visibilityMeters = (item.visibilityMeters ?: current.visibilityMeters ?: 10_000).toDouble(),
        windSpeedKmh = (item.wind?.speedMs ?: 0.0) * 3.6,
        windDirectionDeg = item.wind?.deg ?: curWindDeg,
        uvIndex = 0.0,
        isDay = itemIsDay,
      )
    }

    // Group 3-hour entries by local calendar day to synthesize daily min/max/precip/wind summaries.
    val groupedByDay = forecast.list.groupBy { item ->
      Math.floorDiv(item.dt + utcOffsetSec.toLong(), 86_400L)
    }.toSortedMap()

    val baseDayIndex = Math.floorDiv(baseSunrise + utcOffsetSec.toLong(), 86_400L)
    val baseDaylightSec = (baseSunset - baseSunrise).coerceAtLeast(0L).toDouble()

    val dailyList = groupedByDay.entries.take(5).map { (dayKey, items) ->
      val dayOffset = dayKey - baseDayIndex
      val dayStartEpoch = dayKey * 86_400L - utcOffsetSec.toLong()
      val sunrise = baseSunrise + dayOffset * 86_400L
      val sunset = baseSunset + dayOffset * 86_400L

      val rawMin = items.minOfOrNull { it.main?.tempMin ?: it.main?.temp ?: curMain.temp } ?: curMain.tempMin
      val rawMax = items.maxOfOrNull { it.main?.tempMax ?: it.main?.temp ?: curMain.temp } ?: curMain.tempMax
      val tempMin = if (dayOffset == 0L) minOf(rawMin, curMain.tempMin, curMain.temp) else rawMin
      val tempMax = if (dayOffset == 0L) maxOf(rawMax, curMain.tempMax, curMain.temp) else rawMax

      val precipSum = items.sumOf { (it.rain?.threeHours ?: 0.0) + (it.snow?.threeHours ?: 0.0) }
      val precipProbMax = items.maxOfOrNull { ((it.pop ?: 0.0) * 100.0).roundToInt() }?.coerceIn(0, 100) ?: 0
      val maxWindItem = items.maxByOrNull { it.wind?.speedMs ?: 0.0 }

      // Prefer midday entry (near 12:00 local) for representative daily condition icon.
      val noonTarget = dayStartEpoch + 12 * 3600L
      val repItem = items.minByOrNull { abs(it.dt - noonTarget) } ?: items.first()
      val repWmo = WmoCondition.fromCode(owmIdToWmoCode(repItem.weather.firstOrNull()?.id ?: curWeather?.id ?: 800))

      DailyForecast(
        dateEpochSec = dayStartEpoch,
        condition = repWmo,
        tempMaxC = tempMax,
        tempMinC = tempMin,
        sunriseEpochSec = sunrise,
        sunsetEpochSec = sunset,
        daylightDurationSec = baseDaylightSec,
        sunshineDurationSec = 0.0,
        uvIndexMax = 0.0,
        precipitationSumMm = precipSum,
        precipProbabilityMax = precipProbMax,
        windSpeedMaxKmh = (maxWindItem?.wind?.speedMs ?: (curWindKmh / 3.6)) * 3.6,
        windDirectionDeg = maxWindItem?.wind?.deg ?: curWindDeg,
      )
    }

    return ForecastBundle(
      place = place,
      latitude = lat,
      longitude = lon,
      elevationMeters = 0.0,
      timezoneId = tzAbbrev,
      timezoneAbbreviation = tzAbbrev,
      utcOffsetSeconds = utcOffsetSec,
      current = CurrentConditions(
        timeEpochSec = nowSec,
        temperatureC = curMain.temp,
        apparentTempC = curMain.feelsLike,
        humidityPercent = curHumidity,
        isDay = isDayNow,
        precipitationMm = curPrecipMm,
        condition = curWmo,
        cloudCoverPercent = curCloudCover,
        surfacePressureHpa = curMain.pressure,
        windSpeedKmh = curWindKmh,
        windDirectionDeg = curWindDeg,
        windGustsKmh = curGustKmh,
        dewPointC = calculateDewPointC(curMain.temp, curHumidity),
      ),
      hourly = hourlyList,
      daily = dailyList,
      fetchedAtEpochMs = System.currentTimeMillis(),
      providerName = "OpenWeatherMap",
    )
  }

  private fun formatUtcOffset(offsetSeconds: Int): String {
    if (offsetSeconds == 0) return "UTC"
    val sign = if (offsetSeconds >= 0) "+" else "-"
    val totalMin = abs(offsetSeconds) / 60
    val hours = totalMin / 60
    val mins = totalMin % 60
    return if (mins == 0) {
      "UTC$sign$hours"
    } else {
      String.format(Locale.US, "UTC%s%d:%02d", sign, hours, mins)
    }
  }

  fun calculateDewPointC(tempC: Double, humidityPercent: Int): Double {
    val rh = humidityPercent.coerceIn(1, 100) / 100.0
    val a = 17.27
    val b = 237.7
    val alpha = ((a * tempC) / (b + tempC)) + ln(rh)
    return (b * alpha) / (a - alpha)
  }
}
