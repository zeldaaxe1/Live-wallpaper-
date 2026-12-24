package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.domain.model.WeatherCategory
import com.example.ui.theme.HorizonCyan
import com.example.ui.theme.LunarSilver
import com.example.ui.theme.PrecipBlue
import com.example.ui.theme.SolarGold

fun weatherIcon(category: WeatherCategory, isDay: Boolean): ImageVector = when (category) {
  WeatherCategory.CLEAR -> if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
  WeatherCategory.PARTLY_CLOUDY -> if (isDay) Icons.Rounded.WbCloudy else Icons.Rounded.NightsStay
  WeatherCategory.CLOUDY -> Icons.Rounded.Cloud
  WeatherCategory.FOG -> Icons.Rounded.Cloud
  WeatherCategory.DRIZZLE -> Icons.Rounded.Grain
  WeatherCategory.RAIN, WeatherCategory.SHOWER -> Icons.Rounded.WaterDrop
  WeatherCategory.FREEZING_RAIN -> Icons.Rounded.AcUnit
  WeatherCategory.SNOW -> Icons.Rounded.AcUnit
  WeatherCategory.THUNDERSTORM -> Icons.Rounded.Thunderstorm
}

fun weatherIconTint(category: WeatherCategory, isDay: Boolean): Color = when (category) {
  WeatherCategory.CLEAR -> if (isDay) SolarGold else LunarSilver
  WeatherCategory.PARTLY_CLOUDY -> if (isDay) SolarGold.copy(alpha = 0.9f) else LunarSilver
  WeatherCategory.CLOUDY, WeatherCategory.FOG -> Color(0xFFCBD5E1)
  WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.SHOWER -> PrecipBlue
  WeatherCategory.FREEZING_RAIN, WeatherCategory.SNOW -> HorizonCyan
  WeatherCategory.THUNDERSTORM -> SolarGold
}
