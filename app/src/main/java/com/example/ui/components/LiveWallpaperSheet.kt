package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.ForecastBundle
import com.example.domain.model.UserPreferences
import com.example.domain.model.WallpaperSettings
import com.example.domain.model.WeatherCategory
import com.example.domain.solar.SolarEngine
import com.example.domain.solar.SolarPhase
import com.example.domain.solar.SolarStatus
import com.example.ui.theme.GlassDarkBorder
import com.example.ui.theme.HorizonCyan
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.SkyMidnightMid
import com.example.ui.theme.SolarGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.util.Locale

private data class PreviewPreset(
  val label: String,
  val phase: SolarPhase?,
  val dayProg: Float = 0.5f,
  val nightProg: Float = 0.5f,
)

private val WallpaperPresets = listOf(
  PreviewPreset("Live", null),
  PreviewPreset("Dawn", SolarPhase.GOLDEN_HOUR_AM, dayProg = 0.08f),
  PreviewPreset("Midday", SolarPhase.MIDDAY, dayProg = 0.5f),
  PreviewPreset("Golden", SolarPhase.GOLDEN_HOUR_PM, dayProg = 0.90f),
  PreviewPreset("Blue Hr", SolarPhase.BLUE_HOUR_PM, nightProg = 0.06f),
  PreviewPreset("Night", SolarPhase.NIGHT, nightProg = 0.45f),
)

private data class WeatherPreviewOption(val label: String, val category: WeatherCategory?)

private val WeatherPreviewOptions = listOf(
  WeatherPreviewOption("Live", null),
  WeatherPreviewOption("Sunny", WeatherCategory.CLEAR),
  WeatherPreviewOption("Cloudy", WeatherCategory.PARTLY_CLOUDY),
  WeatherPreviewOption("Rain", WeatherCategory.RAIN),
  WeatherPreviewOption("Storm", WeatherCategory.THUNDERSTORM),
  WeatherPreviewOption("Snow", WeatherCategory.SNOW),
  WeatherPreviewOption("Fog", WeatherCategory.FOG),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveWallpaperSheet(
  forecast: ForecastBundle?,
  solarStatus: SolarStatus?,
  preferences: UserPreferences,
  settings: WallpaperSettings,
  isWallpaperActive: Boolean,
  onSettingsChange: ((WallpaperSettings) -> WallpaperSettings) -> Unit,
  onApplyWallpaper: () -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedPreset by remember { mutableStateOf(WallpaperPresets.first()) }
  var selectedWeather by remember { mutableStateOf(WeatherPreviewOptions.first()) }

  val previewPhase = selectedPreset.phase ?: solarStatus?.phase ?: SolarPhase.GOLDEN_HOUR_PM
  val previewDayProg = if (selectedPreset.phase != null) selectedPreset.dayProg else (solarStatus?.daylightProgress ?: 0.5f)
  val previewNightProg = if (selectedPreset.phase != null) selectedPreset.nightProg else (solarStatus?.nighttimeProgress ?: 0.5f)
  val previewCategory = selectedWeather.category ?: if (settings.liveWeatherEffects) {
    forecast?.current?.condition?.category ?: WeatherCategory.CLEAR
  } else {
    WeatherCategory.CLEAR
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = SkyMidnightMid,
    contentColor = TextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Wallpaper,
            contentDescription = null,
            tint = SolarGold,
            modifier = Modifier.size(22.dp),
          )
          Spacer(Modifier.width(10.dp))
          Column {
            Text(
              text = "Live Sky Wallpaper",
              style = MaterialTheme.typography.headlineSmall,
              color = TextPrimary,
            )
            Text(
              text = "Home & lock screen • Syncs with active GPS & sky",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }

        if (isWallpaperActive) {
          Surface(
            shape = RoundedCornerShape(50),
            color = LiveEmerald.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, LiveEmerald.copy(alpha = 0.55f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = LiveEmerald, modifier = Modifier.size(13.dp))
              Spacer(Modifier.width(4.dp))
              Text("ACTIVE", style = MaterialTheme.typography.labelMedium, color = LiveEmerald)
            }
          }
        }
      }

      // Live Phone Wallpaper Preview Card
      Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, GlassDarkBorder),
        modifier = Modifier
          .fillMaxWidth()
          .height(210.dp)
          .clip(RoundedCornerShape(22.dp)),
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          LivingSkyBackground(
            phase = previewPhase,
            weatherCategory = previewCategory,
            daylightProgress = previewDayProg,
            nighttimeProgress = previewNightProg,
            modifier = Modifier.fillMaxSize(),
          )

          // Simulated subtle bottom horizon telemetry matching the WallpaperService
          if (settings.showWeatherOverlay || settings.showPhaseLocation) {
            Column(
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              if (settings.showWeatherOverlay && forecast != null) {
                Text(
                  text = "${SolarEngine.formatTemp(forecast.current.temperatureC, preferences.temperatureUnit)}  ${forecast.current.condition.shortLabel}",
                  style = MaterialTheme.typography.headlineSmall,
                  color = TextPrimary,
                  textAlign = TextAlign.Center,
                )
              }
              if (settings.showPhaseLocation) {
                val place = (forecast?.place?.name ?: "Solis").uppercase(Locale.US)
                Text(
                  text = "$place  •  ${previewPhase.label.uppercase(Locale.US)}",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextSecondary,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }

          // Subtle preview pill in top-right
          Surface(
            shape = RoundedCornerShape(50),
            color = Color(0x66060D1E),
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(10.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(if (selectedPreset.phase == null) LiveEmerald else SolarGold),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = if (selectedPreset.phase == null) "LIVE" else selectedPreset.label.uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
              )
            }
          }
        }
      }

      // Quick Phase Preview Chips
      Text("TIME OF DAY PREVIEW", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(WallpaperPresets) { preset ->
          val active = selectedPreset == preset
          Surface(
            onClick = { selectedPreset = preset },
            shape = RoundedCornerShape(50),
            color = if (active) SolarGold.copy(alpha = 0.24f) else Color(0x280A1426),
            border = BorderStroke(1.dp, if (active) SolarGold else GlassDarkBorder),
            modifier = Modifier.height(48.dp),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 14.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = preset.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) SolarGold else TextSecondary,
              )
            }
          }
        }
      }

      // Quick Weather Animation Preview Chips
      Text("WEATHER EFFECT PREVIEW", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(WeatherPreviewOptions) { option ->
          val active = selectedWeather == option
          Surface(
            onClick = { selectedWeather = option },
            shape = RoundedCornerShape(50),
            color = if (active) HorizonCyan.copy(alpha = 0.24f) else Color(0x280A1426),
            border = BorderStroke(1.dp, if (active) HorizonCyan else GlassDarkBorder),
            modifier = Modifier.height(48.dp),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 14.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = option.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) HorizonCyan else TextSecondary,
              )
            }
          }
        }
      }

      HorizontalDivider(color = GlassDarkBorder)

      // Toggles
      WallpaperToggleRow(
        title = "Weather & Temperature",
        subtitle = "Show subtle live temperature & condition near horizon",
        checked = settings.showWeatherOverlay,
        onCheckedChange = { checked -> onSettingsChange { it.copy(showWeatherOverlay = checked) } },
      )
      WallpaperToggleRow(
        title = "Location & Solar Phase",
        subtitle = "Display active GPS/city name and daylight phase",
        checked = settings.showPhaseLocation,
        onCheckedChange = { checked -> onSettingsChange { it.copy(showPhaseLocation = checked) } },
      )
      WallpaperToggleRow(
        title = "Live Weather Particles",
        subtitle = "Render drifting clouds, rain streaks, and snow",
        checked = settings.liveWeatherEffects,
        onCheckedChange = { checked -> onSettingsChange { it.copy(liveWeatherEffects = checked) } },
      )
      WallpaperToggleRow(
        title = "Horizon Mountain Ridges",
        subtitle = "Layered parallax silhouettes grounding the sky",
        checked = settings.showHorizonRidges,
        onCheckedChange = { checked -> onSettingsChange { it.copy(showHorizonRidges = checked) } },
      )
      WallpaperToggleRow(
        title = "Home Screen Parallax",
        subtitle = "Subtle depth drift when swiping between pages",
        checked = settings.subtleParallax,
        onCheckedChange = { checked -> onSettingsChange { it.copy(subtleParallax = checked) } },
      )

      Spacer(Modifier.height(4.dp))

      Button(
        onClick = {
          onApplyWallpaper()
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = SolarGold, contentColor = Color(0xFF1A1405)),
        contentPadding = PaddingValues(vertical = 14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("apply_live_wallpaper_button"),
      ) {
        Icon(Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
          text = if (isWallpaperActive) "Open Wallpaper Picker" else "Set as Live Wallpaper",
          style = MaterialTheme.typography.titleSmall,
        )
      }
    }
  }
}

@Composable
private fun WallpaperToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(
        checkedThumbColor = Color(0xFF1A1405),
        checkedTrackColor = SolarGold,
      ),
    )
  }
}
