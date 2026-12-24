package com.example.domain.solar

import com.example.domain.model.DailyForecast
import com.example.domain.model.ForecastBundle
import com.example.domain.model.PressureUnit
import com.example.domain.model.TemperatureUnit
import com.example.domain.model.UserPreferences
import com.example.domain.model.WindUnit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SolarPhase(val label: String, val isDaylight: Boolean) {
  NIGHT("Night", false),
  NAUTICAL_DAWN("Nautical Dawn", false),
  CIVIL_DAWN("Civil Dawn", false),
  GOLDEN_HOUR_AM("Morning Golden Hour", true),
  MORNING("Morning Daylight", true),
  MIDDAY("Solar Peak", true),
  AFTERNOON("Afternoon Daylight", true),
  GOLDEN_HOUR_PM("Golden Hour", true),
  BLUE_HOUR_PM("Blue Hour", false),
  NAUTICAL_DUSK("Nautical Dusk", false),
}

data class SolarTimeline(
  val solarMidnightEpochSec: Long,
  val nauticalDawnEpochSec: Long,
  val civilDawnEpochSec: Long,
  val sunriseEpochSec: Long,
  val goldenHourAmEndEpochSec: Long,
  val solarNoonEpochSec: Long,
  val goldenHourPmStartEpochSec: Long,
  val sunsetEpochSec: Long,
  val civilDuskEpochSec: Long,
  val nauticalDuskEpochSec: Long,
  val nextSunriseEpochSec: Long,
  val daylightDurationSec: Long,
  val nighttimeDurationSec: Long,
)

data class SolarStatus(
  val phase: SolarPhase,
  val isDaylight: Boolean,
  val daylightProgress: Float, // 0f at sunrise, 1f at sunset (clamped outside)
  val nighttimeProgress: Float, // 0f at sunset, 1f at next sunrise
  val dayFraction24h: Float, // 0f..1f across the active local day (midnight to midnight)
  val solarElevationDeg: Double,
  val countdownLabel: String, // e.g., "Sunset in 2h 14m" or "Sunrise in 6h 08m"
  val countdownDetail: String, // e.g., "14h 12m daylight today"
  val phaseRemainingSec: Long,
  val timeline: SolarTimeline,
  val moonPhase: MoonPhaseInfo,
)

data class MoonPhaseInfo(
  val name: String,
  val illuminationFraction: Float, // 0f..1f
  val ageDays: Double, // 0..29.53
  val isWaxing: Boolean,
  val daysToFullMoon: Int,
  val daysToNewMoon: Int,
)

object SolarEngine {
  private const val DAY_SEC = 86_400L
  private const val SYNODIC_MONTH = 29.530588853
  // Reference new moon: 2000-01-06 18:14 UTC
  private const val REF_NEW_MOON_EPOCH_SEC = 947_182_440L

  fun computeSolarStatus(
    bundle: ForecastBundle,
    nowEpochSec: Long,
  ): SolarStatus {
    val activeDay = findActiveDaily(bundle.daily, nowEpochSec, bundle.utcOffsetSeconds)
    val prevDay = bundle.daily.lastOrNull { it.dateEpochSec < activeDay.dateEpochSec }
    val nextDay = bundle.daily.firstOrNull { it.dateEpochSec > activeDay.dateEpochSec }

    val sunrise = activeDay.sunriseEpochSec
    val sunset = activeDay.sunsetEpochSec
    val nextSunrise = nextDay?.sunriseEpochSec ?: (sunrise + DAY_SEC)
    val prevSunset = prevDay?.sunsetEpochSec ?: (sunset - DAY_SEC)

    val daylightDur = (sunset - sunrise).coerceAtLeast(0L)
    val nighttimeDur = (DAY_SEC - daylightDur).coerceAtLeast(0L)
    val solarNoon = sunrise + daylightDur / 2L
    val solarMidnight = localMidnightEpochSec(nowEpochSec, bundle.utcOffsetSeconds)

    // Twilight / Golden hour offsets (approx for mid-latitudes, gracefully scaled for short/long days)
    val goldenWindow = (daylightDur / 8L).coerceIn(1800L, 3600L)
    val civilTwilight = 1800L // ~30 min
    val nauticalTwilight = 3600L // ~60 min

    val timeline = SolarTimeline(
      solarMidnightEpochSec = solarMidnight,
      nauticalDawnEpochSec = sunrise - nauticalTwilight,
      civilDawnEpochSec = sunrise - civilTwilight,
      sunriseEpochSec = sunrise,
      goldenHourAmEndEpochSec = sunrise + goldenWindow,
      solarNoonEpochSec = solarNoon,
      goldenHourPmStartEpochSec = sunset - goldenWindow,
      sunsetEpochSec = sunset,
      civilDuskEpochSec = sunset + civilTwilight,
      nauticalDuskEpochSec = sunset + nauticalTwilight,
      nextSunriseEpochSec = nextSunrise,
      daylightDurationSec = daylightDur,
      nighttimeDurationSec = nighttimeDur,
    )

    val phase = when {
      nowEpochSec < timeline.nauticalDawnEpochSec -> SolarPhase.NIGHT
      nowEpochSec < timeline.civilDawnEpochSec -> SolarPhase.NAUTICAL_DAWN
      nowEpochSec < timeline.sunriseEpochSec -> SolarPhase.CIVIL_DAWN
      nowEpochSec < timeline.goldenHourAmEndEpochSec -> SolarPhase.GOLDEN_HOUR_AM
      nowEpochSec < solarNoon - 3600L -> SolarPhase.MORNING
      nowEpochSec < solarNoon + 3600L -> SolarPhase.MIDDAY
      nowEpochSec < timeline.goldenHourPmStartEpochSec -> SolarPhase.AFTERNOON
      nowEpochSec < timeline.sunsetEpochSec -> SolarPhase.GOLDEN_HOUR_PM
      nowEpochSec < timeline.civilDuskEpochSec -> SolarPhase.BLUE_HOUR_PM
      nowEpochSec < timeline.nauticalDuskEpochSec -> SolarPhase.NAUTICAL_DUSK
      else -> SolarPhase.NIGHT
    }

    val isDaylight = nowEpochSec in sunrise until sunset
    val daylightProgress = if (daylightDur > 0L) {
      ((nowEpochSec - sunrise).toFloat() / daylightDur.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val nighttimeProgress = when {
      isDaylight -> 0f
      nowEpochSec >= sunset -> {
        val dur = (nextSunrise - sunset).coerceAtLeast(1L)
        ((nowEpochSec - sunset).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
      }
      else -> {
        val dur = (sunrise - prevSunset).coerceAtLeast(1L)
        ((nowEpochSec - prevSunset).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
      }
    }

    val dayFraction24h = ((nowEpochSec - solarMidnight).toFloat() / DAY_SEC.toFloat()).coerceIn(0f, 1f)

    val (countdownLabel, phaseRemainingSec) = when {
      isDaylight -> {
        val rem = (sunset - nowEpochSec).coerceAtLeast(0L)
        "Sunset in ${formatDurationCompact(rem)}" to rem
      }
      nowEpochSec < sunrise -> {
        val rem = (sunrise - nowEpochSec).coerceAtLeast(0L)
        "Sunrise in ${formatDurationCompact(rem)}" to rem
      }
      else -> {
        val rem = (nextSunrise - nowEpochSec).coerceAtLeast(0L)
        "Sunrise in ${formatDurationCompact(rem)}" to rem
      }
    }

    val countdownDetail = if (isDaylight) {
      "${formatDurationCompact(daylightDur)} daylight"
    } else {
      "${formatDurationCompact(nighttimeDur)} night"
    }

    val elevation = estimateSolarElevationDeg(
      epochSec = nowEpochSec,
      latitudeDeg = bundle.latitude,
      longitudeDeg = bundle.longitude,
    )

    return SolarStatus(
      phase = phase,
      isDaylight = isDaylight,
      daylightProgress = daylightProgress,
      nighttimeProgress = nighttimeProgress,
      dayFraction24h = dayFraction24h,
      solarElevationDeg = elevation,
      countdownLabel = countdownLabel,
      countdownDetail = countdownDetail,
      phaseRemainingSec = phaseRemainingSec,
      timeline = timeline,
      moonPhase = computeMoonPhase(nowEpochSec),
    )
  }

  /**
   * NOAA-style solar elevation angle estimate in degrees (-90..+90).
   */
  fun estimateSolarElevationDeg(
    epochSec: Long,
    latitudeDeg: Double,
    longitudeDeg: Double,
  ): Double {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      timeInMillis = epochSec * 1000L
    }
    val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val hourUtc = cal.get(Calendar.HOUR_OF_DAY) +
      cal.get(Calendar.MINUTE) / 60.0 +
      cal.get(Calendar.SECOND) / 3600.0

    val gamma = (2.0 * PI / 365.0) * (dayOfYear - 1 + (hourUtc - 12.0) / 24.0)

    val eqTime = 229.18 * (
      0.000075 +
        0.001868 * cos(gamma) -
        0.032077 * sin(gamma) -
        0.014615 * cos(2 * gamma) -
        0.040849 * sin(2 * gamma)
      )

    val decl = 0.006918 -
      0.399912 * cos(gamma) +
      0.070257 * sin(gamma) -
      0.006758 * cos(2 * gamma) +
      0.000907 * sin(2 * gamma) -
      0.002697 * cos(3 * gamma) +
      0.00148 * sin(3 * gamma)

    val trueSolarTimeMin = (hourUtc * 60.0 + eqTime + 4.0 * longitudeDeg + 1440.0) % 1440.0
    val hourAngleDeg = trueSolarTimeMin / 4.0 - 180.0
    val hourAngleRad = Math.toRadians(hourAngleDeg)
    val latRad = Math.toRadians(latitudeDeg)

    val sinElev = (sin(latRad) * sin(decl) + cos(latRad) * cos(decl) * cos(hourAngleRad))
      .coerceIn(-1.0, 1.0)
    return Math.toDegrees(asin(sinElev))
  }

  fun computeMoonPhase(epochSec: Long): MoonPhaseInfo {
    val daysSinceRef = (epochSec - REF_NEW_MOON_EPOCH_SEC) / 86_400.0
    var age = daysSinceRef % SYNODIC_MONTH
    if (age < 0) age += SYNODIC_MONTH

    val phaseFraction = age / SYNODIC_MONTH // 0 = new, 0.5 = full
    val illumination = ((1.0 - cos(2.0 * PI * phaseFraction)) / 2.0).toFloat().coerceIn(0f, 1f)
    val isWaxing = phaseFraction < 0.5

    val name = when {
      age < 1.85 || age >= 27.68 -> "New Moon"
      age < 5.54 -> "Waxing Crescent"
      age < 9.23 -> "First Quarter"
      age < 12.92 -> "Waxing Gibbous"
      age < 16.61 -> "Full Moon"
      age < 20.30 -> "Waning Gibbous"
      age < 23.99 -> "Last Quarter"
      else -> "Waning Crescent"
    }

    val daysToFull = if (age <= SYNODIC_MONTH / 2.0) {
      (SYNODIC_MONTH / 2.0 - age).roundToInt()
    } else {
      (SYNODIC_MONTH * 1.5 - age).roundToInt()
    }

    val daysToNew = (SYNODIC_MONTH - age).roundToInt().coerceAtLeast(0)

    return MoonPhaseInfo(
      name = name,
      illuminationFraction = illumination,
      ageDays = age,
      isWaxing = isWaxing,
      daysToFullMoon = daysToFull,
      daysToNewMoon = daysToNew,
    )
  }

  fun localMidnightEpochSec(epochSec: Long, utcOffsetSeconds: Int): Long {
    val shifted = epochSec + utcOffsetSeconds
    val dayIndex = Math.floorDiv(shifted, DAY_SEC)
    return dayIndex * DAY_SEC - utcOffsetSeconds
  }

  private fun findActiveDaily(
    daily: List<DailyForecast>,
    nowEpochSec: Long,
    utcOffsetSeconds: Int,
  ): DailyForecast {
    if (daily.isEmpty()) {
      val mid = localMidnightEpochSec(nowEpochSec, utcOffsetSeconds)
      return DailyForecast(
        dateEpochSec = mid,
        condition = com.example.domain.model.WmoCondition.fromCode(0),
        tempMaxC = 20.0,
        tempMinC = 12.0,
        sunriseEpochSec = mid + 6 * 3600L,
        sunsetEpochSec = mid + 18 * 3600L,
        daylightDurationSec = 43_200.0,
        sunshineDurationSec = 36_000.0,
        uvIndexMax = 5.0,
        precipitationSumMm = 0.0,
        precipProbabilityMax = 0,
        windSpeedMaxKmh = 12.0,
        windDirectionDeg = 0,
      )
    }
    val localMid = localMidnightEpochSec(nowEpochSec, utcOffsetSeconds)
    return daily.minByOrNull { kotlin.math.abs(it.dateEpochSec - localMid) } ?: daily.first()
  }

  fun fixedTimeZone(utcOffsetSeconds: Int): TimeZone {
    val sign = if (utcOffsetSeconds >= 0) "+" else "-"
    val abs = kotlin.math.abs(utcOffsetSeconds)
    val h = abs / 3600
    val m = (abs % 3600) / 60
    return TimeZone.getTimeZone(String.format(Locale.US, "GMT%s%02d:%02d", sign, h, m))
  }

  fun formatClockTime(epochSec: Long, utcOffsetSeconds: Int, use24h: Boolean, includeSeconds: Boolean = false): String {
    val pattern = when {
      use24h && includeSeconds -> "HH:mm:ss"
      use24h -> "HH:mm"
      includeSeconds -> "h:mm:ss a"
      else -> "h:mm a"
    }
    val sdf = SimpleDateFormat(pattern, Locale.US)
    sdf.timeZone = fixedTimeZone(utcOffsetSeconds)
    return sdf.format(Date(epochSec * 1000L))
  }

  fun formatHourLabel(epochSec: Long, utcOffsetSeconds: Int, use24h: Boolean): String {
    val pattern = if (use24h) "HH:00" else "ha"
    val sdf = SimpleDateFormat(pattern, Locale.US)
    sdf.timeZone = fixedTimeZone(utcOffsetSeconds)
    return sdf.format(Date(epochSec * 1000L))
  }

  fun formatDayLabel(epochSec: Long, utcOffsetSeconds: Int, isToday: Boolean): String {
    if (isToday) return "Today"
    val sdf = SimpleDateFormat("EEE", Locale.US)
    sdf.timeZone = fixedTimeZone(utcOffsetSeconds)
    return sdf.format(Date(epochSec * 1000L))
  }

  fun formatDateShort(epochSec: Long, utcOffsetSeconds: Int): String {
    val sdf = SimpleDateFormat("EEE, MMM d", Locale.US)
    sdf.timeZone = fixedTimeZone(utcOffsetSeconds)
    return sdf.format(Date(epochSec * 1000L))
  }

  fun formatDurationCompact(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    return when {
      h > 0 && m > 0 -> "${h}h ${m}m"
      h > 0 -> "${h}h"
      else -> "${m}m"
    }
  }

  fun formatDurationDetailed(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
  }

  fun formatTemp(tempC: Double, unit: TemperatureUnit, includeSymbol: Boolean = true): String {
    val value = when (unit) {
      TemperatureUnit.CELSIUS -> tempC
      TemperatureUnit.FAHRENHEIT -> tempC * 9.0 / 5.0 + 32.0
    }.roundToInt()
    return if (includeSymbol) "$value°" else "$value"
  }

  fun formatWind(speedKmh: Double, unit: WindUnit): String = when (unit) {
    WindUnit.KMH -> "${speedKmh.roundToInt()} km/h"
    WindUnit.MPH -> "${(speedKmh * 0.621371).roundToInt()} mph"
    WindUnit.MS -> String.format(Locale.US, "%.1f m/s", speedKmh / 3.6)
  }

  fun formatPressure(hpa: Double, unit: PressureUnit): String = when (unit) {
    PressureUnit.HPA -> "${hpa.roundToInt()} hPa"
    PressureUnit.INHG -> String.format(Locale.US, "%.2f inHg", hpa * 0.02953)
  }

  fun compassDirection(degrees: Int): String {
    val dirs = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    val idx = (((degrees % 360) + 360) % 360) / 22.5
    return dirs[idx.roundToInt() % 16]
  }

  fun uvCategory(uv: Double): String = when {
    uv < 3.0 -> "Low"
    uv < 6.0 -> "Moderate"
    uv < 8.0 -> "High"
    uv < 11.0 -> "Very High"
    else -> "Extreme"
  }

  fun formatRelativeUpdate(updatedAtMs: Long, nowMs: Long): String {
    val diffSec = ((nowMs - updatedAtMs) / 1000L).coerceAtLeast(0L)
    return when {
      diffSec < 10 -> "Just now"
      diffSec < 60 -> "${diffSec}s ago"
      diffSec < 3600 -> "${diffSec / 60}m ago"
      else -> "${diffSec / 3600}h ago"
    }
  }
}
