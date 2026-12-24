package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import com.example.domain.model.WeatherCategory
import com.example.domain.solar.SolarPhase
import com.example.ui.theme.LunarSilver
import com.example.ui.theme.SkyAstroDawnBottom
import com.example.ui.theme.SkyAstroDawnMid
import com.example.ui.theme.SkyAstroDawnTop
import com.example.ui.theme.SkyBlueHourBottom
import com.example.ui.theme.SkyBlueHourMid
import com.example.ui.theme.SkyBlueHourTop
import com.example.ui.theme.SkyDayBottom
import com.example.ui.theme.SkyDayMid
import com.example.ui.theme.SkyDayTop
import com.example.ui.theme.SkyGoldenDawnBottom
import com.example.ui.theme.SkyGoldenDawnMid
import com.example.ui.theme.SkyGoldenDawnTop
import com.example.ui.theme.SkyGoldenDuskBottom
import com.example.ui.theme.SkyGoldenDuskMid
import com.example.ui.theme.SkyGoldenDuskTop
import com.example.ui.theme.SkyMidnightBottom
import com.example.ui.theme.SkyMidnightMid
import com.example.ui.theme.SkyMidnightTop
import com.example.ui.theme.SkyMorningBottom
import com.example.ui.theme.SkyMorningMid
import com.example.ui.theme.SkyMorningTop
import com.example.ui.theme.SkyOvercastDayBottom
import com.example.ui.theme.SkyOvercastDayMid
import com.example.ui.theme.SkyOvercastDayTop
import com.example.ui.theme.SkyStormNightBottom
import com.example.ui.theme.SkyStormNightMid
import com.example.ui.theme.SkyStormNightTop
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class StarSeed(val x: Float, val y: Float, val radius: Float, val twinkleOffset: Float)
private data class RainSeed(val x: Float, val yOffset: Float, val speed: Float, val length: Float)

@Composable
fun LivingSkyBackground(
  phase: SolarPhase,
  weatherCategory: WeatherCategory,
  daylightProgress: Float,
  nighttimeProgress: Float,
  modifier: Modifier = Modifier,
) {
  val (targetTop, targetMid, targetBottom) = remember(phase, weatherCategory) {
    val overcast = weatherCategory in setOf(
      WeatherCategory.CLOUDY,
      WeatherCategory.FOG,
      WeatherCategory.RAIN,
      WeatherCategory.FREEZING_RAIN,
      WeatherCategory.DRIZZLE,
      WeatherCategory.SHOWER,
      WeatherCategory.THUNDERSTORM,
    )
    if (overcast && phase.isDaylight) {
      Triple(SkyOvercastDayTop, SkyOvercastDayMid, SkyOvercastDayBottom)
    } else if (overcast && !phase.isDaylight) {
      Triple(SkyStormNightTop, SkyStormNightMid, SkyStormNightBottom)
    } else {
      when (phase) {
        SolarPhase.NIGHT -> Triple(SkyMidnightTop, SkyMidnightMid, SkyMidnightBottom)
        SolarPhase.NAUTICAL_DAWN -> Triple(SkyAstroDawnTop, SkyAstroDawnMid, SkyAstroDawnBottom)
        SolarPhase.CIVIL_DAWN, SolarPhase.GOLDEN_HOUR_AM -> Triple(SkyGoldenDawnTop, SkyGoldenDawnMid, SkyGoldenDawnBottom)
        SolarPhase.MORNING -> Triple(SkyMorningTop, SkyMorningMid, SkyMorningBottom)
        SolarPhase.MIDDAY, SolarPhase.AFTERNOON -> Triple(SkyDayTop, SkyDayMid, SkyDayBottom)
        SolarPhase.GOLDEN_HOUR_PM -> Triple(SkyGoldenDuskTop, SkyGoldenDuskMid, SkyGoldenDuskBottom)
        SolarPhase.BLUE_HOUR_PM, SolarPhase.NAUTICAL_DUSK -> Triple(SkyBlueHourTop, SkyBlueHourMid, SkyBlueHourBottom)
      }
    }
  }

  val animSpec = tween<Color>(durationMillis = 800)
  val topColor by animateColorAsState(targetTop, animSpec, label = "sky_top")
  val midColor by animateColorAsState(targetMid, animSpec, label = "sky_mid")
  val bottomColor by animateColorAsState(targetBottom, animSpec, label = "sky_bottom")

  val infinite = rememberInfiniteTransition(label = "sky_motion")
  val twinkle by infinite.animateFloat(
    initialValue = 0f,
    targetValue = (2 * PI).toFloat(),
    animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
    label = "star_twinkle",
  )
  val drift by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart),
    label = "cloud_drift",
  )
  val precipTick by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1_400, easing = LinearEasing), RepeatMode.Restart),
    label = "precip_tick",
  )

  val stars = remember {
    val rng = Random(42)
    List(56) {
      StarSeed(
        x = rng.nextFloat(),
        y = rng.nextFloat() * 0.52f,
        radius = 1.1f + rng.nextFloat() * 2.1f,
        twinkleOffset = rng.nextFloat() * (2 * PI).toFloat(),
      )
    }
  }

  val drops = remember {
    val rng = Random(99)
    List(38) {
      RainSeed(
        x = rng.nextFloat(),
        yOffset = rng.nextFloat(),
        speed = 0.7f + rng.nextFloat() * 0.6f,
        length = 18f + rng.nextFloat() * 26f,
      )
    }
  }

  val isRain = weatherCategory in setOf(
    WeatherCategory.DRIZZLE,
    WeatherCategory.RAIN,
    WeatherCategory.FREEZING_RAIN,
    WeatherCategory.SHOWER,
    WeatherCategory.THUNDERSTORM,
  )
  val isSnow = weatherCategory == WeatherCategory.SNOW
  val showCloudVeil = weatherCategory != WeatherCategory.CLEAR

  Canvas(modifier = modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height

    // Base atmospheric gradient
    drawRect(
      brush = Brush.verticalGradient(
        colorStops = arrayOf(
          0.0f to topColor,
          0.55f to midColor,
          1.0f to bottomColor,
        )
      )
    )

    // Night & Twilight stars
    val starAlphaBase = when (phase) {
      SolarPhase.NIGHT -> 0.85f
      SolarPhase.NAUTICAL_DAWN, SolarPhase.NAUTICAL_DUSK -> 0.55f
      SolarPhase.BLUE_HOUR_PM, SolarPhase.CIVIL_DAWN -> 0.25f
      else -> 0f
    } * if (weatherCategory == WeatherCategory.CLEAR || weatherCategory == WeatherCategory.PARTLY_CLOUDY) 1f else 0.25f

    if (starAlphaBase > 0.02f) {
      stars.forEach { star ->
        val alpha = (starAlphaBase * (0.45f + 0.55f * (0.5f + 0.5f * sin(twinkle + star.twinkleOffset))))
          .coerceIn(0f, 1f)
        drawCircle(
          color = Color.White.copy(alpha = alpha),
          radius = star.radius,
          center = Offset(star.x * w, star.y * h),
        )
      }
    }

    // Subtle Celestial Body Glow (Sun during day/golden hour, Moon during night)
    if (phase.isDaylight) {
      val sunX = w * (0.14f + daylightProgress * 0.72f)
      val arcLift = sin(daylightProgress * PI).toFloat()
      val sunY = h * (0.34f - arcLift * 0.20f)
      val sunColor = when (phase) {
        SolarPhase.GOLDEN_HOUR_AM, SolarPhase.GOLDEN_HOUR_PM -> SolarAmber
        else -> SolarGold
      }
      val glowAlpha = if (showCloudVeil && weatherCategory != WeatherCategory.PARTLY_CLOUDY) 0.16f else 0.42f
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            sunColor.copy(alpha = glowAlpha),
            sunColor.copy(alpha = glowAlpha * 0.28f),
            Color.Transparent,
          ),
          center = Offset(sunX, sunY),
          radius = w * 0.52f,
        ),
        radius = w * 0.52f,
        center = Offset(sunX, sunY),
      )
      if (weatherCategory == WeatherCategory.CLEAR || weatherCategory == WeatherCategory.PARTLY_CLOUDY) {
        drawCircle(
          color = Color(0xFFFFF3C4).copy(alpha = 0.30f),
          radius = w * 0.065f,
          center = Offset(sunX, sunY),
        )
      }
    } else {
      val moonX = w * (0.18f + nighttimeProgress * 0.64f)
      val arcLift = sin(nighttimeProgress * PI).toFloat()
      val moonY = h * (0.28f - arcLift * 0.14f)
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            LunarSilver.copy(alpha = 0.18f),
            Color(0xFF93C5FD).copy(alpha = 0.07f),
            Color.Transparent,
          ),
          center = Offset(moonX, moonY),
          radius = w * 0.42f,
        ),
        radius = w * 0.42f,
        center = Offset(moonX, moonY),
      )
    }

    // Soft atmospheric cloud wisps
    if (showCloudVeil) {
      val veilAlpha = if (weatherCategory == WeatherCategory.PARTLY_CLOUDY) 0.10f else 0.18f
      for (i in 0..2) {
        val cx = ((drift * 1.4f + i * 0.38f) % 1.4f - 0.2f) * w
        val cy = h * (0.14f + i * 0.11f)
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = veilAlpha), Color.Transparent),
            center = Offset(cx, cy),
            radius = w * 0.48f,
          ),
          radius = w * 0.48f,
          center = Offset(cx, cy),
        )
      }
    }

    // Subtle rain streaks
    if (isRain) {
      drops.forEach { d ->
        val progress = (d.yOffset + precipTick * d.speed) % 1f
        val x = d.x * w - progress * 24f
        val y = progress * h
        drawLine(
          color = Color(0xFFBAE6FD).copy(alpha = 0.26f),
          start = Offset(x, y),
          end = Offset(x - 6f, y + d.length),
          strokeWidth = 2f,
          cap = StrokeCap.Round,
        )
      }
    }

    // Subtle snow flakes
    if (isSnow) {
      drops.forEach { d ->
        val progress = (d.yOffset + precipTick * d.speed * 0.35f) % 1f
        val sway = sin(progress * 2 * PI + d.x * 12).toFloat() * 14f
        drawCircle(
          color = Color.White.copy(alpha = 0.42f),
          radius = 2.5f + (d.length % 3f),
          center = Offset(d.x * w + sway, progress * h),
        )
      }
    }

    // Horizon ridge silhouette for subtle grounding depth
    val horizonPath = Path().apply {
      moveTo(0f, h * 0.86f)
      cubicTo(w * 0.25f, h * 0.80f, w * 0.52f, h * 0.87f, w * 0.78f, h * 0.81f)
      cubicTo(w * 0.90f, h * 0.79f, w * 0.96f, h * 0.82f, w, h * 0.84f)
      lineTo(w, h)
      lineTo(0f, h)
      close()
    }
    drawPath(
      path = horizonPath,
      brush = Brush.verticalGradient(
        colors = listOf(Color(0x18050B18), Color(0x55050B18)),
        startY = h * 0.78f,
        endY = h,
      ),
    )

    // Bottom scrim for high contrast card legibility
    drawRect(
      brush = Brush.verticalGradient(
        colorStops = arrayOf(
          0.0f to Color.Transparent,
          0.45f to Color(0x1A060D1E),
          1.0f to Color(0x72050B18),
        )
      )
    )
  }
}
