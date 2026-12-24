package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DailyForecast
import com.example.domain.model.ForecastBundle
import com.example.domain.model.GpsFixState
import com.example.domain.model.GpsPermissionStatus
import com.example.domain.model.HourlyForecast
import com.example.domain.solar.SolarEngine
import com.example.ui.components.GlassCard
import com.example.ui.components.SolarArcCard
import com.example.ui.components.weatherIcon
import com.example.ui.components.weatherIconTint
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.GlassDarkBorder
import com.example.ui.theme.GlassElevatedFill
import com.example.ui.theme.HorizonCyan
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.PrecipBlue
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.TwilightViolet
import com.example.ui.viewmodel.SolisUiState
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastScreen(
  state: SolisUiState,
  onRefresh: () -> Unit,
  onRequestGpsPermission: () -> Unit,
  onOpenGpsSheet: () -> Unit,
  onOpenPlaces: () -> Unit,
  onOpenWallpaper: () -> Unit,
  onScrubToEpoch: (Long) -> Unit,
  onReturnToLive: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val forecast = state.activeForecast
  val solar = state.activeSolarStatus
  val prefs = state.preferences

  PullToRefreshBox(
    isRefreshing = state.isRefreshing,
    onRefresh = onRefresh,
    modifier = modifier.fillMaxSize(),
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 680.dp)
        .align(Alignment.TopCenter),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Top Location Header + GPS Accuracy Pill
      item {
        ForecastHeader(
          state = state,
          onOpenGpsSheet = onOpenGpsSheet,
          onOpenPlaces = onOpenPlaces,
          onOpenWallpaper = onOpenWallpaper,
          onRefresh = onRefresh,
        )
      }

      // Permission prompt banner (when GPS denied or disabled)
      if (state.permissionStatus == GpsPermissionStatus.DENIED || !state.isLocationEnabled) {
        item {
          GpsPromptBanner(
            isDenied = state.permissionStatus == GpsPermissionStatus.DENIED,
            onActionClick = onRequestGpsPermission,
            onOpenPlaces = onOpenPlaces,
          )
        }
      }

      // Active Severe Weather / Rain / UV Alerts
      if (state.activeAlerts.isNotEmpty()) {
        items(state.activeAlerts, key = { it.key }) { alert ->
          val accent = when (alert.severity) {
            com.example.data.alerts.AlertSeverity.SEVERE -> AlertCoral
            com.example.data.alerts.AlertSeverity.WARNING -> SolarAmber
            com.example.data.alerts.AlertSeverity.INFO -> SolarGold
          }
          GlassCard(
            fillColor = accent.copy(alpha = 0.16f),
            borderColor = accent.copy(alpha = 0.55f),
            contentPadding = 14.dp,
            modifier = Modifier.fillMaxWidth().testTag("weather_alert_banner"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = alert.title,
                tint = accent,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(alert.title, style = MaterialTheme.typography.titleSmall, color = accent)
                Text(alert.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
              }
            }
          }
        }
      }

      // Loading / Error state
      if (forecast == null || solar == null) {
        item {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 72.dp),
            contentAlignment = Alignment.Center,
          ) {
            if (state.forecastError != null) {
              GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Unable to load live forecast", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(state.forecastError, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                Button(
                  onClick = onRefresh,
                  colors = ButtonDefaults.buttonColors(containerColor = SolarGold, contentColor = Color(0xFF1A1405)),
                  modifier = Modifier.height(48.dp),
                ) {
                  Text("Retry")
                }
              }
            } else {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = SolarGold, strokeWidth = 3.dp)
                Spacer(Modifier.height(14.dp))
                Text(
                  text = if (state.gpsFixState == GpsFixState.LOCKING) "Locking accurate GPS…" else "Fetching live forecast…",
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                )
              }
            }
          }
        }
        return@LazyColumn
      }

      // Hero Temperature & Live Solar Condition
      item {
        val previewHour = state.effectiveHourly
        val tempC = previewHour?.temperatureC ?: forecast.current.temperatureC
        val apparentC = previewHour?.apparentTempC ?: forecast.current.apparentTempC
        val cond = previewHour?.condition ?: forecast.current.condition
        val todayDaily = forecast.daily.firstOrNull()

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          // Solar phase chip
          Surface(
            shape = RoundedCornerShape(50),
            color = if (state.isScrubbing) SolarGold.copy(alpha = 0.25f) else GlassElevatedFill,
            border = BorderStroke(1.dp, if (state.isScrubbing) SolarGold.copy(alpha = 0.6f) else GlassDarkBorder),
            modifier = Modifier.clickable(onClick = { if (state.isScrubbing) onReturnToLive() else onOpenGpsSheet() }),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(
                    if (state.isScrubbing) SolarGold
                    else if (solar.isDaylight) SolarAmber
                    else HorizonCyan
                  ),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = if (state.isScrubbing) {
                  "PREVIEW • ${SolarEngine.formatClockTime(state.effectiveEpochSec, forecast.utcOffsetSeconds, prefs.use24HourTime)}"
                } else {
                  "${solar.phase.label.uppercase(Locale.US)} • ${solar.countdownLabel.uppercase(Locale.US)}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (state.isScrubbing) SolarGold else TextPrimary,
              )
            }
          }

          Spacer(Modifier.height(10.dp))

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = weatherIcon(cond.category, solar.isDaylight),
              contentDescription = cond.label,
              tint = weatherIconTint(cond.category, solar.isDaylight),
              modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
              text = SolarEngine.formatTemp(tempC, prefs.temperatureUnit),
              style = MaterialTheme.typography.displayLarge,
              color = TextPrimary,
            )
          }

          Text(
            text = cond.label,
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
          )

          Spacer(Modifier.height(6.dp))

          val hiLo = if (todayDaily != null) {
            "H ${SolarEngine.formatTemp(todayDaily.tempMaxC, prefs.temperatureUnit)}   L ${SolarEngine.formatTemp(todayDaily.tempMinC, prefs.temperatureUnit)}   •   "
          } else ""
          Text(
            text = "${hiLo}Feels ${SolarEngine.formatTemp(apparentC, prefs.temperatureUnit)}",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
          )
        }
      }

      // Interactive 24-Hour Daylight & Nighttime Curve
      item {
        SolarArcCard(
          solarStatus = solar,
          utcOffsetSeconds = forecast.utcOffsetSeconds,
          effectiveEpochSec = state.effectiveEpochSec,
          use24HourTime = prefs.use24HourTime,
          isScrubbing = state.isScrubbing,
          onScrubToEpoch = onScrubToEpoch,
          onReturnToLive = onReturnToLive,
        )
      }

      // Hourly Forecast Strip
      item {
        HourlyForecastCard(
          forecast = forecast,
          nowEpochSec = state.nowEpochSec,
          effectiveEpochSec = state.effectiveEpochSec,
          isScrubbing = state.isScrubbing,
          use24HourTime = prefs.use24HourTime,
          tempUnit = prefs.temperatureUnit,
          onSelectHour = onScrubToEpoch,
        )
      }

      // 7-Day Forecast
      item {
        DailyForecastCard(
          daily = forecast.daily,
          utcOffsetSeconds = forecast.utcOffsetSeconds,
          tempUnit = prefs.temperatureUnit,
        )
      }

      // Atmospheric Metrics Grid (2-column bento)
      item {
        val preview = state.effectiveHourly
        MetricsBentoGrid(
          forecast = forecast,
          uvIndex = preview?.uvIndex ?: forecast.currentUvIndex,
          windSpeedKmh = preview?.windSpeedKmh ?: forecast.current.windSpeedKmh,
          windDirectionDeg = preview?.windDirectionDeg ?: forecast.current.windDirectionDeg,
          windGustsKmh = forecast.current.windGustsKmh,
          humidityPercent = preview?.humidityPercent ?: forecast.current.humidityPercent,
          dewPointC = forecast.current.dewPointC,
          pressureHpa = preview?.pressureHpa ?: forecast.current.surfacePressureHpa,
          visibilityMeters = preview?.visibilityMeters ?: forecast.currentVisibilityMeters,
          cloudCoverPercent = preview?.cloudCoverPercent ?: forecast.current.cloudCoverPercent,
          prefs = prefs,
        )
      }

      // Live GPS Precision Telemetry Card
      item {
        GpsSummaryCard(
          state = state,
          forecast = forecast,
          onClick = onOpenGpsSheet,
        )
      }

      // Active Weather Provider Badge
      item {
        val isOwm = forecast.providerName.equals("OpenWeatherMap", ignoreCase = true)
        val badgeColor = if (isOwm) SolarAmber else HorizonCyan
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(50),
            color = badgeColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
            modifier = Modifier.testTag("forecast_provider_badge"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(badgeColor),
              )
              Spacer(Modifier.width(7.dp))
              Text(
                text = "Forecast via ${forecast.providerName} • Search via Open-Meteo",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ForecastHeader(
  state: SolisUiState,
  onOpenGpsSheet: () -> Unit,
  onOpenPlaces: () -> Unit,
  onOpenWallpaper: () -> Unit,
  onRefresh: () -> Unit,
) {
  val forecast = state.activeForecast
  val placeName = state.activePlace?.name ?: forecast?.place?.name ?: "Locating…"
  val isGpsActive = state.activePlace?.isCurrentGps == true
  val liveClock = forecast?.let {
    SolarEngine.formatClockTime(state.nowEpochSec, it.utcOffsetSeconds, state.preferences.use24HourTime, includeSeconds = true)
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(
      modifier = Modifier
        .weight(1f)
        .clickable(onClick = onOpenPlaces),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (isGpsActive) {
          Icon(
            imageVector = Icons.Rounded.MyLocation,
            contentDescription = "GPS location",
            tint = LiveEmerald,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(5.dp))
        } else {
          Icon(
            imageVector = Icons.Rounded.LocationOn,
            contentDescription = "Saved place",
            tint = SolarGold,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(5.dp))
        }
        Text(
          text = placeName,
          style = MaterialTheme.typography.headlineSmall,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (liveClock != null) {
        Text(
          text = "$liveClock ${forecast.timezoneAbbreviation}",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
      }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      // Tappable GPS accuracy chip
      val gpsChipColor = when {
        state.gpsFixState == GpsFixState.LOCKED && state.gpsTelemetry?.isPrecise == true -> LiveEmerald
        state.gpsFixState == GpsFixState.LOCKING -> SolarGold
        state.gpsFixState == GpsFixState.LOCKED -> HorizonCyan
        else -> AlertCoral
      }
      val gpsLabel = when {
        state.gpsFixState == GpsFixState.LOCKED && state.gpsTelemetry?.accuracyMeters != null ->
          "±${state.gpsTelemetry.accuracyMeters.roundToInt()}m"
        state.gpsFixState == GpsFixState.LOCKING -> "GPS…"
        state.gpsFixState == GpsFixState.PERMISSION_NEEDED -> "No GPS"
        else -> "GPS"
      }

      Surface(
        onClick = onOpenGpsSheet,
        shape = RoundedCornerShape(50),
        color = gpsChipColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, gpsChipColor.copy(alpha = 0.45f)),
        modifier = Modifier
          .height(48.dp)
          .testTag("gps_status_chip"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.GpsFixed,
            contentDescription = "GPS telemetry",
            tint = gpsChipColor,
            modifier = Modifier.size(14.dp),
          )
          Spacer(Modifier.width(5.dp))
          Text(
            text = gpsLabel,
            style = MaterialTheme.typography.labelMedium,
            color = gpsChipColor,
          )
        }
      }

      IconButton(
        onClick = onOpenWallpaper,
        modifier = Modifier.testTag("open_wallpaper_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Wallpaper,
          contentDescription = "Live sky wallpaper",
          tint = if (state.isWallpaperActive) LiveEmerald else TextPrimary,
          modifier = Modifier.size(22.dp),
        )
      }

      IconButton(
        onClick = onRefresh,
        modifier = Modifier.testTag("refresh_forecast_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = "Refresh forecast and GPS",
          tint = TextPrimary,
          modifier = Modifier.size(22.dp),
        )
      }
    }
  }
}

@Composable
private fun GpsPromptBanner(
  isDenied: Boolean,
  onActionClick: () -> Unit,
  onOpenPlaces: () -> Unit,
) {
  GlassCard(
    fillColor = Color(0x421D2D4E),
    borderColor = SolarGold.copy(alpha = 0.4f),
    contentPadding = 14.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
        Text(
          text = if (isDenied) "Enable Accurate GPS" else "Turn On Location",
          style = MaterialTheme.typography.titleSmall,
          color = SolarGold,
        )
        Text(
          text = if (isDenied) {
            "Use precise GPS for local sky, sunrise, and forecast telemetry."
          } else {
            "System location services are off. Enable to auto-lock your coordinates."
          },
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }
      Button(
        onClick = onActionClick,
        colors = ButtonDefaults.buttonColors(containerColor = SolarGold, contentColor = Color(0xFF1A1405)),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = Modifier.height(48.dp).testTag("enable_gps_banner_button"),
      ) {
        Text(if (isDenied) "Allow" else "Enable")
      }
    }
  }
}

@Composable
private fun HourlyForecastCard(
  forecast: ForecastBundle,
  nowEpochSec: Long,
  effectiveEpochSec: Long,
  isScrubbing: Boolean,
  use24HourTime: Boolean,
  tempUnit: com.example.domain.model.TemperatureUnit,
  onSelectHour: (Long) -> Unit,
) {
  val upcoming = remember(forecast.hourly, nowEpochSec) {
    val startIdx = forecast.hourly.indexOfFirst { it.timeEpochSec >= nowEpochSec - 1800L }.coerceAtLeast(0)
    forecast.hourly.drop(startIdx).take(24)
  }
  val highlightedEpoch = remember(upcoming, effectiveEpochSec) {
    upcoming.minByOrNull { kotlin.math.abs(it.timeEpochSec - effectiveEpochSec) }?.timeEpochSec
  }

  GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
    Text(
      text = "HOURLY FORECAST",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      modifier = Modifier.padding(bottom = 12.dp),
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      items(upcoming, key = { it.timeEpochSec }) { hour ->
        val isHighlighted = hour.timeEpochSec == highlightedEpoch
        val isNow = kotlin.math.abs(hour.timeEpochSec - nowEpochSec) < 2000L && !isScrubbing
        Surface(
          onClick = { onSelectHour(hour.timeEpochSec) },
          shape = MaterialTheme.shapes.medium,
          color = when {
            isHighlighted -> SolarGold.copy(alpha = 0.22f)
            else -> Color(0x240A1426)
          },
          border = BorderStroke(
            1.dp,
            if (isHighlighted) SolarGold.copy(alpha = 0.7f) else GlassDarkBorder,
          ),
        ) {
          Column(
            modifier = Modifier
              .width(64.dp)
              .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = if (isNow) "Now" else SolarEngine.formatHourLabel(hour.timeEpochSec, forecast.utcOffsetSeconds, use24HourTime),
              style = MaterialTheme.typography.labelMedium,
              color = if (isHighlighted) SolarGold else TextSecondary,
            )
            Icon(
              imageVector = weatherIcon(hour.condition.category, hour.isDay),
              contentDescription = hour.condition.label,
              tint = weatherIconTint(hour.condition.category, hour.isDay),
              modifier = Modifier.size(22.dp),
            )
            Text(
              text = SolarEngine.formatTemp(hour.temperatureC, tempUnit),
              style = MaterialTheme.typography.titleSmall,
              color = TextPrimary,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = if (hour.precipProbability > 5) "${hour.precipProbability}%" else "—",
              style = MaterialTheme.typography.labelMedium,
              color = if (hour.precipProbability > 20) PrecipBlue else TextTertiary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DailyForecastCard(
  daily: List<DailyForecast>,
  utcOffsetSeconds: Int,
  tempUnit: com.example.domain.model.TemperatureUnit,
) {
  val weekMin = daily.minOfOrNull { it.tempMinC } ?: 0.0
  val weekMax = daily.maxOfOrNull { it.tempMaxC } ?: 20.0
  val span = (weekMax - weekMin).coerceAtLeast(1.0)

  GlassCard(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = "${daily.size}-DAY FORECAST",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      modifier = Modifier.padding(bottom = 10.dp),
    )

    daily.forEachIndexed { idx, day ->
      if (idx > 0) {
        HorizontalDivider(
          color = GlassDarkBorder.copy(alpha = 0.6f),
          modifier = Modifier.padding(vertical = 8.dp),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = SolarEngine.formatDayLabel(day.dateEpochSec, utcOffsetSeconds, isToday = idx == 0),
          style = MaterialTheme.typography.titleSmall,
          color = TextPrimary,
          modifier = Modifier.width(54.dp),
        )
        Icon(
          imageVector = weatherIcon(day.condition.category, true),
          contentDescription = day.condition.label,
          tint = weatherIconTint(day.condition.category, true),
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = if (day.precipProbabilityMax > 10) "${day.precipProbabilityMax}%" else "",
          style = MaterialTheme.typography.labelMedium,
          color = PrecipBlue,
          modifier = Modifier.width(38.dp).padding(start = 6.dp),
        )
        Text(
          text = SolarEngine.formatTemp(day.tempMinC, tempUnit),
          style = MaterialTheme.typography.labelLarge,
          color = TextSecondary,
          modifier = Modifier.width(36.dp),
        )
        // Temperature range bar
        val startFrac = ((day.tempMinC - weekMin) / span).toFloat().coerceIn(0f, 1f)
        val endFrac = ((day.tempMaxC - weekMin) / span).toFloat().coerceIn(startFrac + 0.04f, 1f)
        Canvas(
          modifier = Modifier
            .weight(1f)
            .height(8.dp)
            .padding(horizontal = 8.dp),
        ) {
          val cy = size.height / 2f
          drawLine(
            color = Color.White.copy(alpha = 0.14f),
            start = Offset(0f, cy),
            end = Offset(size.width, cy),
            strokeWidth = 10f,
            cap = StrokeCap.Round,
          )
          drawLine(
            brush = Brush.horizontalGradient(listOf(HorizonCyan, SolarGold, SolarAmber)),
            start = Offset(size.width * startFrac, cy),
            end = Offset(size.width * endFrac, cy),
            strokeWidth = 10f,
            cap = StrokeCap.Round,
          )
        }
        Text(
          text = SolarEngine.formatTemp(day.tempMaxC, tempUnit),
          style = MaterialTheme.typography.labelLarge,
          color = TextPrimary,
          modifier = Modifier.width(36.dp),
        )
      }
    }
  }
}

@Composable
private fun MetricsBentoGrid(
  forecast: ForecastBundle,
  uvIndex: Double,
  windSpeedKmh: Double,
  windDirectionDeg: Int,
  windGustsKmh: Double,
  humidityPercent: Int,
  dewPointC: Double,
  pressureHpa: Double,
  visibilityMeters: Double,
  cloudCoverPercent: Int,
  prefs: com.example.domain.model.UserPreferences,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
      MetricTile(
        icon = Icons.Rounded.WbSunny,
        iconTint = SolarGold,
        title = "UV INDEX",
        value = String.format(Locale.US, "%.1f", uvIndex),
        subtitle = SolarEngine.uvCategory(uvIndex),
        modifier = Modifier.weight(1f),
      ) {
        val frac = (uvIndex / 11.0).toFloat().coerceIn(0f, 1f)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(frac.coerceAtLeast(0.04f))
              .height(5.dp)
              .background(Brush.horizontalGradient(listOf(LiveEmerald, SolarGold, AlertCoral))),
          )
        }
      }

      MetricTile(
        icon = Icons.Rounded.Air,
        iconTint = HorizonCyan,
        title = "WIND",
        value = SolarEngine.formatWind(windSpeedKmh, prefs.windUnit),
        subtitle = "${SolarEngine.compassDirection(windDirectionDeg)} • Gusts ${SolarEngine.formatWind(windGustsKmh, prefs.windUnit)}",
        modifier = Modifier.weight(1f),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Navigation,
            contentDescription = "Wind direction",
            tint = HorizonCyan,
            modifier = Modifier.size(16.dp).rotate(windDirectionDeg.toFloat()),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = "${windDirectionDeg}° bearing",
            style = MaterialTheme.typography.labelMedium,
            color = TextTertiary,
          )
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
      MetricTile(
        icon = Icons.Rounded.WaterDrop,
        iconTint = PrecipBlue,
        title = "HUMIDITY",
        value = "$humidityPercent%",
        subtitle = "Dew point ${SolarEngine.formatTemp(dewPointC, prefs.temperatureUnit)}",
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        icon = Icons.Rounded.Compress,
        iconTint = TwilightViolet,
        title = "PRESSURE",
        value = SolarEngine.formatPressure(pressureHpa, prefs.pressureUnit),
        subtitle = if (pressureHpa >= 1016) "High • Steady" else if (pressureHpa <= 1005) "Low • Unsettled" else "Normal",
        modifier = Modifier.weight(1f),
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
      val visKm = visibilityMeters / 1000.0
      MetricTile(
        icon = Icons.Rounded.Visibility,
        iconTint = HorizonCyan,
        title = "VISIBILITY",
        value = String.format(Locale.US, "%.1f km", visKm),
        subtitle = if (visKm >= 10) "Crystal clear" else if (visKm >= 5) "Moderate haze" else "Low visibility",
        modifier = Modifier.weight(1f),
      )
      MetricTile(
        icon = Icons.Rounded.Cloud,
        iconTint = TextSecondary,
        title = "CLOUD COVER",
        value = "$cloudCoverPercent%",
        subtitle = "Elevation ${forecast.elevationMeters.roundToInt()} m",
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun MetricTile(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  value: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  footer: (@Composable () -> Unit)? = null,
) {
  GlassCard(modifier = modifier, contentPadding = 16.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text(title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
    Spacer(Modifier.height(10.dp))
    Text(value, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
    Spacer(Modifier.height(2.dp))
    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (footer != null) {
      Spacer(Modifier.height(8.dp))
      footer()
    }
  }
}

@Composable
private fun GpsSummaryCard(
  state: SolisUiState,
  forecast: ForecastBundle,
  onClick: () -> Unit,
) {
  val telemetry = state.gpsTelemetry
  val lat = if (state.activePlace?.isCurrentGps == true && telemetry != null) telemetry.latitude else forecast.latitude
  val lon = if (state.activePlace?.isCurrentGps == true && telemetry != null) telemetry.longitude else forecast.longitude

  GlassCard(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag("gps_summary_card"),
    contentPadding = 16.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.GpsFixed,
            contentDescription = null,
            tint = if (state.gpsFixState == GpsFixState.LOCKED) LiveEmerald else SolarGold,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (state.activePlace?.isCurrentGps == true) "ACTIVE GPS COORDINATES" else "LOCATION COORDINATES",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
        Spacer(Modifier.height(6.dp))
        Text(
          text = String.format(Locale.US, "%.5f°, %.5f°", lat, lon),
          style = MaterialTheme.typography.labelLarge,
          color = TextPrimary,
        )
        Text(
          text = if (telemetry != null && state.activePlace?.isCurrentGps == true) {
            "${telemetry.provider} • Accuracy ${telemetry.accuracyMeters?.let { "±${it.roundToInt()} m" } ?: "—"} • Tap for details"
          } else {
            "Elevation ${forecast.elevationMeters.roundToInt()} m • Tap for GPS telemetry"
          },
          style = MaterialTheme.typography.bodySmall,
          color = TextTertiary,
        )
      }
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(CircleShape)
          .background(if (state.gpsFixState == GpsFixState.LOCKED) LiveEmerald.copy(alpha = 0.16f) else SolarGold.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.MyLocation,
          contentDescription = "Open GPS telemetry",
          tint = if (state.gpsFixState == GpsFixState.LOCKED) LiveEmerald else SolarGold,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}
