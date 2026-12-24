package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.location.GpsLocationTracker
import com.example.domain.model.GpsFixState
import com.example.domain.model.GpsPermissionStatus
import com.example.domain.model.GpsTelemetry
import com.example.domain.model.PressureUnit
import com.example.domain.model.TemperatureUnit
import com.example.domain.model.UserPreferences
import com.example.domain.model.WindUnit
import com.example.domain.solar.SolarEngine
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.GlassDarkBorder
import com.example.ui.theme.HorizonCyan
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.SkyMidnightMid
import com.example.ui.theme.SolarGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GpsTelemetrySheet(
  permissionStatus: GpsPermissionStatus,
  isLocationEnabled: Boolean,
  gpsFixState: GpsFixState,
  telemetry: GpsTelemetry?,
  elevationMeters: Double?,
  nowMillis: Long,
  onDismiss: () -> Unit,
  onRefreshGps: () -> Unit,
  onRequestPermission: () -> Unit,
  onOpenLocationSettings: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = SkyMidnightMid,
    contentColor = TextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
        .padding(bottom = 24.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.GpsFixed,
            contentDescription = null,
            tint = when (gpsFixState) {
              GpsFixState.LOCKED -> LiveEmerald
              GpsFixState.LOCKING -> SolarGold
              else -> AlertCoral
            },
            modifier = Modifier.size(22.dp),
          )
          Spacer(Modifier.width(10.dp))
          Column {
            Text(
              text = "GPS Telemetry",
              style = MaterialTheme.typography.headlineSmall,
              color = TextPrimary,
            )
            Text(
              text = when {
                permissionStatus == GpsPermissionStatus.DENIED -> "Location permission required"
                !isLocationEnabled -> "System location services turned off"
                gpsFixState == GpsFixState.LOCKING -> "Acquiring satellite & fused fix…"
                gpsFixState == GpsFixState.LOCKED && telemetry?.isPrecise == true -> "Precise GPS fix active"
                gpsFixState == GpsFixState.LOCKED -> "Approximate location active"
                else -> "Waiting for location fix"
              },
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }

        if (telemetry != null) {
          // Mini precision radar graphic
          Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(44.dp)) {
              val c = Offset(size.width / 2f, size.height / 2f)
              val r = size.minDimension / 2f
              drawCircle(color = LiveEmerald.copy(alpha = 0.16f), radius = r, center = c)
              drawCircle(color = LiveEmerald.copy(alpha = 0.4f), radius = r, center = c, style = Stroke(2f))
              drawCircle(color = LiveEmerald.copy(alpha = 0.6f), radius = r * 0.55f, center = c, style = Stroke(1.5f))
              drawCircle(color = LiveEmerald, radius = 5.5f, center = c)
            }
          }
        }
      }

      Spacer(Modifier.height(18.dp))

      if (telemetry != null) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = Color(0x380A1426),
          border = BorderStroke(1.dp, GlassDarkBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TelemetryRow("Place", listOf(telemetry.placeName, telemetry.regionName, telemetry.countryName).filter { it.isNotBlank() }.joinToString(", "))
            HorizontalDivider(color = GlassDarkBorder)
            TelemetryRow("Latitude", "${String.format(Locale.US, "%.6f°", telemetry.latitude)}  (${GpsLocationTracker.formatDms(telemetry.latitude, true)})")
            TelemetryRow("Longitude", "${String.format(Locale.US, "%.6f°", telemetry.longitude)}  (${GpsLocationTracker.formatDms(telemetry.longitude, false)})")
            HorizontalDivider(color = GlassDarkBorder)
            TelemetryRow(
              "Accuracy",
              telemetry.accuracyMeters?.let { "±${String.format(Locale.US, "%.1f m", it)}" } ?: "Unknown",
              valueColor = if ((telemetry.accuracyMeters ?: 999f) <= 25f) LiveEmerald else SolarGold,
            )
            TelemetryRow(
              "Altitude",
              (telemetry.altitudeMeters ?: elevationMeters)?.let { "${String.format(Locale.US, "%.0f m", it)}" } ?: "—",
            )
            TelemetryRow("Source", telemetry.provider)
            TelemetryRow("Last Fix", SolarEngine.formatRelativeUpdate(telemetry.fixTimeMillis, nowMillis))
          }
        }
      } else {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = Color(0x380A1426),
          border = BorderStroke(1.dp, GlassDarkBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.LocationOff,
              contentDescription = null,
              tint = AlertCoral,
              modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
              text = if (permissionStatus == GpsPermissionStatus.DENIED) {
                "Allow precise location access to lock onto your exact GPS coordinates, elevation, and local solar horizon."
              } else {
                "Turn on location services or retry to acquire an accurate GPS fix."
              },
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
        }
      }

      Spacer(Modifier.height(18.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        when {
          permissionStatus == GpsPermissionStatus.DENIED -> {
            Button(
              onClick = {
                onDismiss()
                onRequestPermission()
              },
              colors = ButtonDefaults.buttonColors(containerColor = SolarGold, contentColor = Color(0xFF1A1405)),
              modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_grant_gps_button"),
            ) {
              Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Grant GPS")
            }
          }
          !isLocationEnabled -> {
            Button(
              onClick = {
                onDismiss()
                onOpenLocationSettings()
              },
              colors = ButtonDefaults.buttonColors(containerColor = SolarGold, contentColor = Color(0xFF1A1405)),
              modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_open_settings_button"),
            ) {
              Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Open Settings")
            }
          }
          else -> {
            Button(
              onClick = {
                onRefreshGps()
                onDismiss()
              },
              colors = ButtonDefaults.buttonColors(containerColor = SolarGold, contentColor = Color(0xFF1A1405)),
              modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_refresh_gps_button"),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Re-lock GPS")
            }
            if (permissionStatus == GpsPermissionStatus.GRANTED_APPROXIMATE) {
              OutlinedButton(
                onClick = {
                  onDismiss()
                  onRequestPermission()
                },
                border = BorderStroke(1.dp, HorizonCyan),
                modifier = Modifier.weight(1f).height(48.dp),
              ) {
                Text("Use Precise", color = HorizonCyan)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TelemetryRow(
  label: String,
  value: String,
  valueColor: Color = TextPrimary,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label.uppercase(Locale.US),
      style = MaterialTheme.typography.labelSmall,
      color = TextTertiary,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelLarge,
      color = valueColor,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
  preferences: UserPreferences,
  activeProviderName: String? = null,
  onTemperatureUnitChange: (TemperatureUnit) -> Unit,
  onWindUnitChange: (WindUnit) -> Unit,
  onPressureUnitChange: (PressureUnit) -> Unit,
  onUse24HourChange: (Boolean) -> Unit,
  onHighAccuracyGpsChange: (Boolean) -> Unit,
  onWeatherAlertsChange: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = SkyMidnightMid,
    contentColor = TextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = "Units & GPS Settings",
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary,
      )

      // Temperature
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("TEMPERATURE", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          TemperatureUnit.entries.forEachIndexed { idx, unit ->
            SegmentedButton(
              selected = preferences.temperatureUnit == unit,
              onClick = { onTemperatureUnitChange(unit) },
              shape = SegmentedButtonDefaults.itemShape(idx, TemperatureUnit.entries.size),
              colors = SegmentedButtonDefaults.colors(
                activeContainerColor = SolarGold.copy(alpha = 0.24f),
                activeContentColor = SolarGold,
                inactiveContainerColor = Color.Transparent,
                inactiveContentColor = TextSecondary,
              ),
              modifier = Modifier.height(48.dp),
            ) {
              Text(if (unit == TemperatureUnit.CELSIUS) "Celsius (°C)" else "Fahrenheit (°F)")
            }
          }
        }
      }

      // Wind
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("WIND SPEED", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          WindUnit.entries.forEachIndexed { idx, unit ->
            SegmentedButton(
              selected = preferences.windUnit == unit,
              onClick = { onWindUnitChange(unit) },
              shape = SegmentedButtonDefaults.itemShape(idx, WindUnit.entries.size),
              colors = SegmentedButtonDefaults.colors(
                activeContainerColor = SolarGold.copy(alpha = 0.24f),
                activeContentColor = SolarGold,
                inactiveContainerColor = Color.Transparent,
                inactiveContentColor = TextSecondary,
              ),
              modifier = Modifier.height(48.dp),
            ) {
              Text(unit.label)
            }
          }
        }
      }

      // Pressure
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("BAROMETRIC PRESSURE", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          PressureUnit.entries.forEachIndexed { idx, unit ->
            SegmentedButton(
              selected = preferences.pressureUnit == unit,
              onClick = { onPressureUnitChange(unit) },
              shape = SegmentedButtonDefaults.itemShape(idx, PressureUnit.entries.size),
              colors = SegmentedButtonDefaults.colors(
                activeContainerColor = SolarGold.copy(alpha = 0.24f),
                activeContentColor = SolarGold,
                inactiveContainerColor = Color.Transparent,
                inactiveContentColor = TextSecondary,
              ),
              modifier = Modifier.height(48.dp),
            ) {
              Text(unit.label)
            }
          }
        }
      }

      HorizontalDivider(color = GlassDarkBorder)

      // 24-hour clock
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("24-Hour Time", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
          Text("Show solar and live clocks in 24h format", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
        }
        Switch(
          checked = preferences.use24HourTime,
          onCheckedChange = onUse24HourChange,
          colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF1A1405), checkedTrackColor = SolarGold),
        )
      }

      // High-accuracy GPS
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("High-Accuracy GPS", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
          Text("Prioritize satellite precision over battery savings", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
        }
        Switch(
          checked = preferences.highAccuracyGps,
          onCheckedChange = onHighAccuracyGpsChange,
          colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF1A1405), checkedTrackColor = LiveEmerald),
        )
      }

      // Severe Weather & Rain Alerts
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Severe Weather & Rain Alerts", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
          Text("Notify on storms, incoming rain, high gusts & UV", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
        }
        Switch(
          checked = preferences.weatherAlertsEnabled,
          onCheckedChange = onWeatherAlertsChange,
          colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF1A1405), checkedTrackColor = SolarGold),
        )
      }

      HorizontalDivider(color = GlassDarkBorder)

      // Read-only Forecast Source status
      val configured = com.example.data.repository.WeatherRepository.isOpenWeatherConfigured()
      val statusLabel = when {
        activeProviderName == com.example.data.repository.WeatherRepository.PROVIDER_OPENWEATHER ->
          "OpenWeatherMap active"
        activeProviderName == com.example.data.repository.WeatherRepository.PROVIDER_OPEN_METEO_FALLBACK ->
          "Open-Meteo fallback (OpenWeatherMap limit or error)"
        configured ->
          "OpenWeatherMap configured (Open-Meteo standby)"
        else ->
          "Open-Meteo active (OPENWEATHER_API_KEY not set)"
      }
      val statusDetail = if (configured) {
        "Active location and wallpaper use OpenWeatherMap; saved cities stay on Open-Meteo."
      } else {
        "Add OPENWEATHER_API_KEY in AI Studio Secrets or GitHub Secrets to enable OpenWeatherMap."
      }
      val dotColor = when {
        activeProviderName == com.example.data.repository.WeatherRepository.PROVIDER_OPENWEATHER -> LiveEmerald
        configured -> SolarGold
        else -> HorizonCyan
      }

      Surface(
        shape = MaterialTheme.shapes.medium,
        color = Color(0x380A1426),
        border = BorderStroke(1.dp, GlassDarkBorder),
        modifier = Modifier.fillMaxWidth().testTag("weather_source_status_card"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(dotColor),
          )
          Spacer(Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("FORECAST SOURCE", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
            Text(statusLabel, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(statusDetail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
          }
        }
      }
    }
  }
}
