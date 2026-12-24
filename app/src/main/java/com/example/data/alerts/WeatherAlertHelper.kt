package com.example.data.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.ForecastBundle
import com.example.domain.model.WeatherCategory
import com.example.domain.solar.SolarEngine
import kotlin.math.roundToInt

enum class AlertSeverity { INFO, WARNING, SEVERE }

data class WeatherAlert(
  val key: String,
  val title: String,
  val message: String,
  val severity: AlertSeverity,
)

object WeatherAlertHelper {
  private const val CHANNEL_ID = "solis_weather_alerts"
  private const val PREFS_NAME = "solis_alert_cooldowns"
  private const val COOLDOWN_MS = 2L * 60L * 60L * 1000L // 2 hours per alert type

  fun evaluateAlerts(bundle: ForecastBundle, nowEpochSec: Long = System.currentTimeMillis() / 1000L): List<WeatherAlert> {
    val alerts = mutableListOf<WeatherAlert>()
    val cur = bundle.current
    val place = bundle.place.name

    // 1. Severe Thunderstorm / Violent Showers
    if (cur.condition.category == WeatherCategory.THUNDERSTORM || cur.condition.code == 82) {
      alerts.add(
        WeatherAlert(
          key = "severe_${place}_${cur.condition.code}",
          title = "Severe Weather Alert • $place",
          message = "${cur.condition.label} detected now. Expect heavy rain and strong gusts.",
          severity = AlertSeverity.SEVERE,
        )
      )
    }

    // 2. Rain Starting Soon (next 2 hours)
    val soonHours = bundle.hourly
      .filter { it.timeEpochSec in (nowEpochSec - 600L)..(nowEpochSec + 7200L) }
      .take(2)
    val wetSoon = soonHours.firstOrNull { it.precipProbability >= 60 || it.precipitationMm >= 0.5 }
    if (!cur.condition.isWet && wetSoon != null) {
      val minsAway = (((wetSoon.timeEpochSec - nowEpochSec) / 60L).coerceAtLeast(0L))
      val timing = if (minsAway <= 15L) "shortly" else "in ~${minsAway}m"
      alerts.add(
        WeatherAlert(
          key = "rain_soon_$place",
          title = "Rain Starting $timing • $place",
          message = "${wetSoon.condition.label} likely (${wetSoon.precipProbability}% chance). Grab an umbrella.",
          severity = AlertSeverity.WARNING,
        )
      )
    }

    // 3. Strong Wind Gusts
    if (cur.windGustsKmh >= 50.0) {
      alerts.add(
        WeatherAlert(
          key = "wind_$place",
          title = "Strong Wind Alert • $place",
          message = "Gusts reaching ${cur.windGustsKmh.roundToInt()} km/h (${SolarEngine.compassDirection(cur.windDirectionDeg)}).",
          severity = AlertSeverity.WARNING,
        )
      )
    }

    // 4. Very High / Extreme UV during daylight
    val uv = bundle.currentUvIndex
    if (cur.isDay && uv >= 8.0) {
      alerts.add(
        WeatherAlert(
          key = "uv_$place",
          title = "High UV Warning • $place",
          message = "UV index is ${String.format(java.util.Locale.US, "%.1f", uv)} (${SolarEngine.uvCategory(uv)}). Wear sun protection.",
          severity = AlertSeverity.INFO,
        )
      )
    }

    return alerts
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Weather & Rain Alerts",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Alerts for severe storms, incoming rain, strong winds, and high UV."
      }
      manager.createNotificationChannel(channel)
    }
  }

  fun notifyIfNeeded(context: Context, bundle: ForecastBundle) {
    if (!hasNotificationPermission(context)) return
    val alerts = evaluateAlerts(bundle)
    if (alerts.isEmpty()) return

    ensureChannel(context)
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    val launchIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      0,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    alerts.take(2).forEachIndexed { idx, alert ->
      val lastSent = prefs.getLong(alert.key, 0L)
      if (now - lastSent < COOLDOWN_MS) return@forEachIndexed
      prefs.edit().putLong(alert.key, now).apply()

      val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(alert.title)
        .setContentText(alert.message)
        .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
        .setPriority(
          if (alert.severity == AlertSeverity.SEVERE) NotificationCompat.PRIORITY_HIGH
          else NotificationCompat.PRIORITY_DEFAULT
        )
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .build()

      try {
        NotificationManagerCompat.from(context).notify(1001 + idx + alert.key.hashCode().and(0xFF), notification)
      } catch (_: SecurityException) {
      }
    }
  }
}
