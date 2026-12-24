package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.GpsFixState
import com.example.domain.model.GpsPermissionStatus
import com.example.domain.model.PlaceWeatherSummary
import com.example.domain.model.SavedPlace
import com.example.domain.solar.SolarEngine
import com.example.ui.components.GlassCard
import com.example.ui.components.weatherIcon
import com.example.ui.components.weatherIconTint
import com.example.ui.theme.GlassDarkBorder
import com.example.ui.theme.GlassDarkFill
import com.example.ui.theme.HorizonCyan
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.TwilightViolet
import com.example.ui.viewmodel.SolisUiState
import kotlin.math.roundToInt

@Composable
fun PlacesScreen(
  state: SolisUiState,
  onSearchQueryChanged: (String) -> Unit,
  onAddAndSelectPlace: (SavedPlace) -> Unit,
  onSelectPlace: (SavedPlace) -> Unit,
  onRemovePlace: (String) -> Unit,
  onUseGpsClick: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenWallpaper: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .widthIn(max = 680.dp),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Header
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = "Places",
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary,
          )
          Text(
            text = "Live daylight & night across time zones",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
        IconButton(
          onClick = onOpenSettings,
          modifier = Modifier.testTag("open_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "Units and GPS settings",
            tint = TextPrimary,
            modifier = Modifier.size(24.dp),
          )
        }
      }
    }

    // Live Open-Meteo Geocoding Search
    item {
      OutlinedTextField(
        value = state.searchQuery,
        onValueChange = onSearchQueryChanged,
        placeholder = { Text("Search city or region…", color = TextTertiary) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
        trailingIcon = {
          if (state.isSearching) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SolarGold, strokeWidth = 2.dp)
          } else if (state.searchQuery.isNotEmpty()) {
            IconButton(onClick = { onSearchQueryChanged("") }) {
              Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextSecondary)
            }
          }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        colors = OutlinedTextFieldDefaults.colors(
          focusedTextColor = TextPrimary,
          unfocusedTextColor = TextPrimary,
          focusedContainerColor = GlassDarkFill,
          unfocusedContainerColor = GlassDarkFill,
          focusedBorderColor = SolarGold,
          unfocusedBorderColor = GlassDarkBorder,
          cursorColor = SolarGold,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("city_search_input"),
      )
    }

    // Search Results
    if (state.searchQuery.trim().length >= 2) {
      if (state.searchError != null) {
        item {
          Text(
            text = state.searchError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      } else if (!state.isSearching && state.searchResults.isEmpty()) {
        item {
          GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Text(
              text = "No cities found for \"${state.searchQuery}\".",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
        }
      } else {
        items(state.searchResults, key = { it.id }) { result ->
          Surface(
            onClick = { onAddAndSelectPlace(result) },
            shape = MaterialTheme.shapes.medium,
            color = GlassDarkFill,
            border = BorderStroke(1.dp, GlassDarkBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(result.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                  text = result.subtitle.ifBlank {
                    String.format(java.util.Locale.US, "%.2f°, %.2f°", result.latitude, result.longitude)
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add ${result.name}",
                tint = SolarGold,
              )
            }
          }
        }
      }
    }

    // Current GPS Card
    item {
      val gpsSummary = state.gpsSummary
      val gpsActive = state.activePlace?.isCurrentGps == true
      GpsLocationRowCard(
        state = state,
        summary = gpsSummary,
        isSelected = gpsActive,
        onClick = onUseGpsClick,
      )
    }

    // Live Sky Wallpaper Shortcut Card
    item {
      Surface(
        onClick = onOpenWallpaper,
        shape = MaterialTheme.shapes.large,
        color = Color(0x3D1E2E52),
        border = BorderStroke(
          width = 1.dp,
          color = if (state.isWallpaperActive) LiveEmerald.copy(alpha = 0.6f) else SolarGold.copy(alpha = 0.45f),
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("places_wallpaper_card"),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (state.isWallpaperActive) LiveEmerald.copy(alpha = 0.18f) else SolarGold.copy(alpha = 0.18f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Wallpaper,
                contentDescription = null,
                tint = if (state.isWallpaperActive) LiveEmerald else SolarGold,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(Modifier.width(12.dp))
            Column {
              Text(
                text = "Live Sky Wallpaper",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
              )
              Text(
                text = if (state.isWallpaperActive) {
                  "Active on home screen • Tap to customize"
                } else {
                  "Mirror live daylight, moon & weather on home screen"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
          }
          Text(
            text = if (state.isWallpaperActive) "ACTIVE" else "SET",
            style = MaterialTheme.typography.labelMedium,
            color = if (state.isWallpaperActive) LiveEmerald else SolarGold,
            modifier = Modifier.padding(start = 8.dp),
          )
        }
      }
    }

    item {
      Text(
        text = "WORLD PLACES",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
      )
    }

    // Saved World Cities with Live Daylight/Nighttime Indicators
    items(state.savedPlaces, key = { it.id }) { place ->
      val summary = state.placeSummaries[place.id]
      val isSelected = state.activePlace?.id == place.id
      WorldPlaceCard(
        place = place,
        summary = summary,
        nowEpochSec = state.nowEpochSec,
        isSelected = isSelected,
        prefs = state.preferences,
        onClick = { onSelectPlace(place) },
        onDelete = { onRemovePlace(place.id) },
      )
    }
  }
}

@Composable
private fun GpsLocationRowCard(
  state: SolisUiState,
  summary: PlaceWeatherSummary?,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val forecast = summary?.forecast
  val solar = forecast?.let { SolarEngine.computeSolarStatus(it, state.nowEpochSec) }
  val isLocked = state.gpsFixState == GpsFixState.LOCKED && state.gpsTelemetry != null

  Surface(
    onClick = onClick,
    shape = MaterialTheme.shapes.large,
    color = if (isSelected) Color(0x4D10324D) else GlassDarkFill,
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) LiveEmerald else GlassDarkBorder,
    ),
    modifier = Modifier.fillMaxWidth().testTag("current_gps_place_card"),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.MyLocation,
            contentDescription = null,
            tint = if (isLocked) LiveEmerald else SolarGold,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = "CURRENT GPS",
            style = MaterialTheme.typography.labelSmall,
            color = if (isLocked) LiveEmerald else SolarGold,
          )
        }
        Spacer(Modifier.height(4.dp))
        Text(
          text = state.gpsTelemetry?.placeName ?: when {
            state.permissionStatus == GpsPermissionStatus.DENIED -> "Tap to grant GPS access"
            !state.isLocationEnabled -> "Turn on location services"
            state.gpsFixState == GpsFixState.LOCKING -> "Acquiring satellite fix…"
            else -> "Tap to lock GPS"
          },
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (state.gpsTelemetry != null) {
            val acc = state.gpsTelemetry.accuracyMeters?.let { "±${it.roundToInt()}m" } ?: ""
            val phase = solar?.phase?.label ?: ""
            listOf(acc, phase).filter { it.isNotBlank() }.joinToString(" • ")
          } else {
            "High-accuracy live sky & forecast"
          },
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }

      if (forecast != null) {
        Text(
          text = SolarEngine.formatTemp(forecast.current.temperatureC, state.preferences.temperatureUnit),
          style = MaterialTheme.typography.displayMedium,
          color = TextPrimary,
        )
      } else if (state.gpsFixState == GpsFixState.LOCKING) {
        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = LiveEmerald, strokeWidth = 2.dp)
      }
    }
  }
}

@Composable
private fun WorldPlaceCard(
  place: SavedPlace,
  summary: PlaceWeatherSummary?,
  nowEpochSec: Long,
  isSelected: Boolean,
  prefs: com.example.domain.model.UserPreferences,
  onClick: () -> Unit,
  onDelete: () -> Unit,
) {
  val forecast = summary?.forecast
  val solar = forecast?.let { SolarEngine.computeSolarStatus(it, nowEpochSec) }
  val isDay = solar?.isDaylight ?: true

  val cardBg = if (forecast != null) {
    if (isDay) {
      Brush.horizontalGradient(listOf(Color(0x521F5E9C), Color(0x45123B66)))
    } else {
      Brush.horizontalGradient(listOf(Color(0x5C0E1B36), Color(0x521D2445)))
    }
  } else {
    Brush.horizontalGradient(listOf(GlassDarkFill, GlassDarkFill))
  }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = Color.Transparent,
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) SolarGold else GlassDarkBorder,
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.large)
      .background(cardBg)
      .clickable(onClick = onClick),
  ) {
    Column(modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
              contentDescription = if (isDay) "Daylight" else "Nighttime",
              tint = if (isDay) SolarGold else HorizonCyan,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (forecast != null) {
                "${SolarEngine.formatClockTime(nowEpochSec, forecast.utcOffsetSeconds, prefs.use24HourTime)} • ${solar?.phase?.label ?: ""}"
              } else {
                "Loading local time…"
              },
              style = MaterialTheme.typography.labelMedium,
              color = if (isDay) SolarGold else HorizonCyan,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = place.name,
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = place.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (forecast != null) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = weatherIcon(forecast.current.condition.category, isDay),
              contentDescription = forecast.current.condition.label,
              tint = weatherIconTint(forecast.current.condition.category, isDay),
              modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = SolarEngine.formatTemp(forecast.current.temperatureC, prefs.temperatureUnit),
              style = MaterialTheme.typography.displayMedium,
              color = TextPrimary,
            )
          }
        }

        IconButton(onClick = onDelete) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "Remove ${place.name}",
            tint = TextTertiary,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      // Live mini daylight/nighttime progress bar
      if (solar != null) {
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth().padding(end = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .weight(1f)
              .height(4.dp)
              .clip(RoundedCornerShape(50))
              .background(Color.White.copy(alpha = 0.16f)),
          ) {
            val prog = if (isDay) solar.daylightProgress else solar.nighttimeProgress
            Box(
              modifier = Modifier
                .fillMaxWidth(prog.coerceIn(0.03f, 1f))
                .height(4.dp)
                .background(
                  if (isDay) Brush.horizontalGradient(listOf(SolarAmber, SolarGold))
                  else Brush.horizontalGradient(listOf(TwilightViolet, HorizonCyan))
                ),
            )
          }
          Text(
            text = solar.countdownLabel,
            style = MaterialTheme.typography.labelMedium,
            color = TextTertiary,
          )
        }
      }
    }
  }
}
