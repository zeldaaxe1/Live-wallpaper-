package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness3
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.solar.SolarEngine
import com.example.ui.components.CelestialDial
import com.example.ui.components.GlassCard
import com.example.ui.components.MoonPhaseCanvas
import com.example.ui.theme.GlassDarkBorder
import com.example.ui.theme.HorizonCyan
import com.example.ui.theme.LunarSilver
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.TwilightViolet
import com.example.ui.viewmodel.SolisUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DaylightScreen(
  state: SolisUiState,
  modifier: Modifier = Modifier,
) {
  val forecast = state.activeForecast
  val solar = state.activeSolarStatus
  val prefs = state.preferences

  if (forecast == null || solar == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = SolarGold)
    }
    return
  }

  val timeline = solar.timeline

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .widthIn(max = 680.dp),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Column {
        Text(
          text = "Daylight & Night",
          style = MaterialTheme.typography.headlineLarge,
          color = TextPrimary,
        )
        Text(
          text = "${forecast.place.name} • ${SolarEngine.formatDateShort(state.nowEpochSec, forecast.utcOffsetSeconds)} • ${forecast.timezoneAbbreviation}",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
      }
    }

    // Main 24-Hour Celestial Dial
    item {
      GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
        CelestialDial(
          solarStatus = solar,
          utcOffsetSeconds = forecast.utcOffsetSeconds,
          nowEpochSec = state.nowEpochSec,
          use24HourTime = prefs.use24HourTime,
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 320.dp)
            .align(Alignment.CenterHorizontally),
        )

        Spacer(Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          DurationStat(
            label = "DAYLIGHT",
            value = SolarEngine.formatDurationCompact(timeline.daylightDurationSec),
            color = SolarGold,
          )
          DurationStat(
            label = "NIGHTTIME",
            value = SolarEngine.formatDurationCompact(timeline.nighttimeDurationSec),
            color = TwilightViolet,
          )
          DurationStat(
            label = "SOLAR PROGRESS",
            value = if (solar.isDaylight) "${(solar.daylightProgress * 100).roundToInt()}%" else "${(solar.nighttimeProgress * 100).roundToInt()}%",
            color = if (solar.isDaylight) SolarAmber else HorizonCyan,
          )
        }
      }
    }

    // Twilight & Golden Hour Timeline
    item {
      GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.WbTwilight, contentDescription = null, tint = SolarAmber, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("SOLAR PHASES TODAY", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Spacer(Modifier.height(12.dp))

        val events = listOf(
          Triple("Nautical Dawn", timeline.nauticalDawnEpochSec, TwilightViolet),
          Triple("Civil Dawn", timeline.civilDawnEpochSec, Color(0xFF93C5FD)),
          Triple("Sunrise", timeline.sunriseEpochSec, SolarAmber),
          Triple("Morning Golden Ends", timeline.goldenHourAmEndEpochSec, SolarGold),
          Triple("Solar Noon", timeline.solarNoonEpochSec, Color(0xFFFFF3C4)),
          Triple("Evening Golden Starts", timeline.goldenHourPmStartEpochSec, SolarGold),
          Triple("Sunset", timeline.sunsetEpochSec, SolarAmber),
          Triple("Civil Dusk (Blue Hour)", timeline.civilDuskEpochSec, Color(0xFF60A5FA)),
          Triple("Nautical Dusk", timeline.nauticalDuskEpochSec, TwilightViolet),
        )

        events.forEachIndexed { idx, (label, epoch, color) ->
          val isPast = state.nowEpochSec > epoch
          if (idx > 0) {
            HorizontalDivider(
              color = GlassDarkBorder.copy(alpha = 0.5f),
              modifier = Modifier.padding(vertical = 8.dp),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(if (isPast) color.copy(alpha = 0.45f) else color),
              )
              Spacer(Modifier.width(12.dp))
              Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isPast) TextTertiary else TextPrimary,
              )
            }
            Text(
              text = SolarEngine.formatClockTime(epoch, forecast.utcOffsetSeconds, prefs.use24HourTime),
              style = MaterialTheme.typography.labelLarge,
              color = if (isPast) TextTertiary else color,
            )
          }
        }
      }
    }

    // Live Moon Phase Observatory Card
    item {
      val moon = solar.moonPhase
      GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.NightsStay, contentDescription = null, tint = LunarSilver, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("LUNAR ILLUMINATION", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Spacer(Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MoonPhaseCanvas(
            illuminationFraction = moon.illuminationFraction,
            isWaxing = moon.isWaxing,
            modifier = Modifier.size(86.dp),
          )
          Spacer(Modifier.width(18.dp))
          Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
              text = moon.name,
              style = MaterialTheme.typography.headlineSmall,
              color = TextPrimary,
            )
            Text(
              text = "${(moon.illuminationFraction * 100).roundToInt()}% illuminated • Age ${String.format(Locale.US, "%.1f", moon.ageDays)}d",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
            Text(
              text = "Full moon in ${moon.daysToFullMoon}d • New moon in ${moon.daysToNewMoon}d",
              style = MaterialTheme.typography.labelMedium,
              color = HorizonCyan,
            )
          }
        }
      }
    }

    // 7-Day Daylight vs Nighttime Ratio Trend
    item {
      GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = SolarGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("${forecast.daily.size}-DAY DAYLIGHT TREND", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
          }
          if (forecast.daily.size >= 2) {
            val deltaMin = ((forecast.daily.last().daylightDurationSec - forecast.daily.first().daylightDurationSec) / 60.0).roundToInt()
            val sign = if (deltaMin >= 0) "+" else ""
            Text(
              text = "${sign}${deltaMin}m / 7d",
              style = MaterialTheme.typography.labelMedium,
              color = if (deltaMin >= 0) SolarGold else HorizonCyan,
            )
          }
        }
        Spacer(Modifier.height(14.dp))

        forecast.daily.forEachIndexed { idx, day ->
          val dayFrac = (day.daylightDurationSec / 86_400.0).toFloat().coerceIn(0.05f, 0.95f)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = SolarEngine.formatDayLabel(day.dateEpochSec, forecast.utcOffsetSeconds, idx == 0),
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
              modifier = Modifier.width(50.dp),
            )
            Canvas(
              modifier = Modifier
                .weight(1f)
                .height(12.dp)
                .padding(horizontal = 8.dp),
            ) {
              val w = size.width
              val h = size.height
              drawRoundRect(
                color = Color(0xFF1E3A8A).copy(alpha = 0.6f),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
              )
              drawRoundRect(
                brush = Brush.horizontalGradient(listOf(SolarAmber, SolarGold)),
                size = Size(w * dayFrac, h),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
              )
            }
            Text(
              text = SolarEngine.formatDurationCompact(day.daylightDurationSec.toLong()),
              style = MaterialTheme.typography.labelMedium,
              color = SolarGold,
              modifier = Modifier.width(54.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DurationStat(label: String, value: String, color: Color) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
    Spacer(Modifier.height(2.dp))
    Text(text = value, style = MaterialTheme.typography.titleMedium, color = color)
  }
}
