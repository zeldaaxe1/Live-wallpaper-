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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
private data class PrecipSeed(val x: Float, val yOffset: Float, val speed: Float, val length: Float, val isNear: Boolean)
private data class CloudSeed(val baseX: Float, val y: Float, val scale: Float, val speed: Float, val puffs: Int)
private data class RippleSeed(val x: Float, val yFrac: Float, val phase: Float)

@Composable
fun LivingSkyBackground(
  phase: SolarPhase,
  weatherCategory: WeatherCategory,
  daylightProgress: Float,
  nighttimeProgress: Float,
  modifier: Modifier = Modifier,
) {
  val (targetTop, targetMid, targetBottom) = remember(phase, weatherCategory) {
    val stormy = weatherCategory == WeatherCategory.THUNDERSTORM
    val overcast = weatherCategory in setOf(
      WeatherCategory.CLOUDY,
      WeatherCategory.FOG,
      WeatherCategory.RAIN,
      WeatherCategory.FREEZING_RAIN,
      WeatherCategory.DRIZZLE,
      WeatherCategory.SHOWER,
      WeatherCategory.THUNDERSTORM,
    )
    if (stormy) {
      Triple(Color(0xFF0A101D), Color(0xFF1A2538), Color(0xFF2D3C52))
    } else if (overcast && phase.isDaylight) {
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
  val sunRayAngle by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(36_000, easing = LinearEasing), RepeatMode.Restart),
    label = "sun_ray_angle",
  )
  val drift by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
    label = "cloud_drift",
  )
  val precipTick by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1_200, easing = LinearEasing), RepeatMode.Restart),
    label = "precip_tick",
  )
  // 8-second cycle for shooting stars and irregular thunderstorm lightning flashes
  val eventClock by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 8f,
    animationSpec = infiniteRepeatable(tween(8_000, easing = LinearEasing), RepeatMode.Restart),
    label = "event_clock",
  )

  val stars = remember {
    val rng = Random(42)
    List(64) {
      StarSeed(
        x = rng.nextFloat(),
        y = rng.nextFloat() * 0.54f,
        radius = 1.0f + rng.nextFloat() * 2.2f,
        twinkleOffset = rng.nextFloat() * (2 * PI).toFloat(),
      )
    }
  }

  val drops = remember {
    val rng = Random(99)
    List(56) { i ->
      val near = i % 3 == 0
      PrecipSeed(
        x = rng.nextFloat(),
        yOffset = rng.nextFloat(),
        speed = if (near) 1.0f + rng.nextFloat() * 0.45f else 0.58f + rng.nextFloat() * 0.35f,
        length = if (near) 26f + rng.nextFloat() * 24f else 14f + rng.nextFloat() * 14f,
        isNear = near,
      )
    }
  }

  val clouds = remember {
    listOf(
      CloudSeed(baseX = 0.10f, y = 0.12f, scale = 1.05f, speed = 0.55f, puffs = 4),
      CloudSeed(baseX = 0.58f, y = 0.19f, scale = 0.85f, speed = 0.85f, puffs = 3),
      CloudSeed(baseX = 0.85f, y = 0.09f, scale = 1.2f, speed = 0.40f, puffs = 4),
      CloudSeed(baseX = 0.32f, y = 0.27f, scale = 0.95f, speed = 0.70f, puffs = 3),
    )
  }

  val ripples = remember {
    val rng = Random(77)
    List(10) {
      RippleSeed(x = 0.08f + rng.nextFloat() * 0.84f, yFrac = 0.86f + rng.nextFloat() * 0.09f, phase = rng.nextFloat())
    }
  }

  val isThunder = weatherCategory == WeatherCategory.THUNDERSTORM
  val isRain = weatherCategory in setOf(
    WeatherCategory.DRIZZLE,
    WeatherCategory.RAIN,
    WeatherCategory.FREEZING_RAIN,
    WeatherCategory.SHOWER,
    WeatherCategory.THUNDERSTORM,
  )
  val isSnow = weatherCategory == WeatherCategory.SNOW
  val isFog = weatherCategory == WeatherCategory.FOG
  val showClouds = weatherCategory != WeatherCategory.CLEAR

  Canvas(modifier = modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height

    // 1. Base atmospheric gradient
    drawRect(
      brush = Brush.verticalGradient(
        colorStops = arrayOf(
          0.0f to topColor,
          0.55f to midColor,
          1.0f to bottomColor,
        )
      )
    )

    // 2. Night & Twilight stars + shooting star
    val starAlphaBase = when (phase) {
      SolarPhase.NIGHT -> 0.88f
      SolarPhase.NAUTICAL_DAWN, SolarPhase.NAUTICAL_DUSK -> 0.55f
      SolarPhase.BLUE_HOUR_PM, SolarPhase.CIVIL_DAWN -> 0.25f
      else -> 0f
    } * if (weatherCategory == WeatherCategory.CLEAR || weatherCategory == WeatherCategory.PARTLY_CLOUDY) 1f else 0.22f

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

      // Gentle diagonal shooting star once per 8s cycle
      if (eventClock in 1.2f..2.1f && weatherCategory == WeatherCategory.CLEAR) {
        val t = (eventClock - 1.2f) / 0.9f
        val headX = w * (0.18f + t * 0.62f)
        val headY = h * (0.08f + t * 0.22f)
        val tailLen = w * 0.14f
        val a = sin(t * PI).toFloat() * 0.78f
        drawLine(
          brush = Brush.linearGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = a)),
            start = Offset(headX - tailLen, headY - tailLen * 0.35f),
            end = Offset(headX, headY),
          ),
          start = Offset(headX - tailLen, headY - tailLen * 0.35f),
          end = Offset(headX, headY),
          strokeWidth = 3f,
          cap = StrokeCap.Round,
        )
        drawCircle(color = Color.White.copy(alpha = a), radius = 3.2f, center = Offset(headX, headY))
      }
    }

    // 3. Celestial Body: Sun with rotating volumetric rays (clear/partly day) OR Moon
    if (phase.isDaylight) {
      val sunX = w * (0.14f + daylightProgress * 0.72f)
      val arcLift = sin(daylightProgress * PI).toFloat()
      val sunY = h * (0.34f - arcLift * 0.20f)
      val sunColor = when (phase) {
        SolarPhase.GOLDEN_HOUR_AM, SolarPhase.GOLDEN_HOUR_PM -> SolarAmber
        else -> SolarGold
      }
      val isBrightDay = weatherCategory == WeatherCategory.CLEAR || weatherCategory == WeatherCategory.PARTLY_CLOUDY

      // Rotating soft sunbeams on sunny / partly cloudy days
      if (isBrightDay) {
        val rayAlpha = if (weatherCategory == WeatherCategory.CLEAR) 0.14f else 0.08f
        val rayLength = w * 0.68f
        rotate(degrees = sunRayAngle, pivot = Offset(sunX, sunY)) {
          val rayCount = 10
          for (i in 0 until rayCount) {
            val angleRad = (i * (360f / rayCount)) * (PI / 180f)
            val spread = 0.14
            val p = Path().apply {
              moveTo(sunX, sunY)
              lineTo(
                sunX + (cos(angleRad - spread) * rayLength).toFloat(),
                sunY + (sin(angleRad - spread) * rayLength).toFloat(),
              )
              lineTo(
                sunX + (cos(angleRad + spread) * rayLength).toFloat(),
                sunY + (sin(angleRad + spread) * rayLength).toFloat(),
              )
              close()
            }
            drawPath(
              path = p,
              brush = Brush.radialGradient(
                colors = listOf(sunColor.copy(alpha = rayAlpha), Color.Transparent),
                center = Offset(sunX, sunY),
                radius = rayLength,
              ),
            )
          }
        }
      }

      val glowAlpha = if (!isBrightDay) 0.16f else 0.44f
      val pulse = 1f + 0.05f * sin(twinkle)
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            sunColor.copy(alpha = glowAlpha),
            sunColor.copy(alpha = glowAlpha * 0.28f),
            Color.Transparent,
          ),
          center = Offset(sunX, sunY),
          radius = w * 0.54f * pulse,
        ),
        radius = w * 0.54f * pulse,
        center = Offset(sunX, sunY),
      )
      if (isBrightDay) {
        drawCircle(
          color = Color(0xFFFFF5CE).copy(alpha = 0.42f),
          radius = w * 0.068f,
          center = Offset(sunX, sunY),
        )
      }
    } else if (!isThunder) {
      val moonX = w * (0.18f + nighttimeProgress * 0.64f)
      val arcLift = sin(nighttimeProgress * PI).toFloat()
      val moonY = h * (0.28f - arcLift * 0.14f)
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            LunarSilver.copy(alpha = 0.22f),
            Color(0xFF93C5FD).copy(alpha = 0.08f),
            Color.Transparent,
          ),
          center = Offset(moonX, moonY),
          radius = w * 0.42f,
        ),
        radius = w * 0.42f,
        center = Offset(moonX, moonY),
      )
    }

    // 4. Layered Drifting Volumetric Clouds
    if (showClouds) {
      val cloudBaseColor = when {
        isThunder -> Color(0xFF283548)
        !phase.isDaylight -> Color(0xFF334155)
        weatherCategory == WeatherCategory.PARTLY_CLOUDY -> Color(0xFFF8FAFC)
        else -> Color(0xFF94A3B8)
      }
      val cloudAlpha = when (weatherCategory) {
        WeatherCategory.PARTLY_CLOUDY -> 0.24f
        WeatherCategory.FOG -> 0.18f
        WeatherCategory.THUNDERSTORM -> 0.52f
        else -> 0.34f
      }
      clouds.forEach { c ->
        val cx = ((c.baseX + drift * c.speed) % 1.45f - 0.22f) * w
        val cy = c.y * h
        val baseR = w * 0.13f * c.scale
        for (p in 0 until c.puffs) {
          val ox = (p - (c.puffs - 1) / 2f) * baseR * 0.85f
          val oy = -sin((p.toFloat() / (c.puffs - 1).coerceAtLeast(1)) * PI).toFloat() * baseR * 0.38f
          val pr = baseR * (0.85f + (p % 2) * 0.22f)
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(
                cloudBaseColor.copy(alpha = cloudAlpha),
                cloudBaseColor.copy(alpha = cloudAlpha * 0.42f),
                Color.Transparent,
              ),
              center = Offset(cx + ox, cy + oy),
              radius = pr,
            ),
            radius = pr,
            center = Offset(cx + ox, cy + oy),
          )
        }
      }
    }

    // 5. Drifting Fog / Mist Bands
    if (isFog) {
      for (i in 0..3) {
        val bandY = h * (0.38f + i * 0.14f) + sin(twinkle + i * 1.4f) * 14f
        val bandX = ((drift * (0.5f + i * 0.15f) + i * 0.3f) % 1.4f - 0.2f) * w
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(Color(0xFFE2E8F0).copy(alpha = 0.20f), Color.Transparent),
            center = Offset(bandX, bandY),
            radius = w * 0.65f,
          ),
          radius = w * 0.65f,
          center = Offset(bandX, bandY),
        )
      }
    }

    // 6. Dual-depth Rain Streaks + Horizon Splash Ripples
    if (isRain) {
      val activeCount = when (weatherCategory) {
        WeatherCategory.DRIZZLE -> 24
        WeatherCategory.THUNDERSTORM -> drops.size
        else -> 42
      }
      val slant = if (isThunder) 34f else 18f
      for (i in 0 until activeCount) {
        val d = drops[i]
        val progress = (d.yOffset + precipTick * d.speed) % 1f
        val x = ((d.x * w - progress * slant * 2.2f) % w + w) % w
        val y = progress * h
        drawLine(
          color = Color(0xFFBAE6FD).copy(alpha = if (d.isNear) 0.42f else 0.22f),
          start = Offset(x, y),
          end = Offset(x - slant * 0.42f, y + d.length),
          strokeWidth = if (d.isNear) 3.0f else 1.6f,
          cap = StrokeCap.Round,
        )
      }

      // Subtle expanding splash ripples along the lower horizon
      ripples.forEach { rp ->
        val p = (precipTick + rp.phase) % 1f
        val rx = rp.x * w
        val ry = rp.yFrac * h
        drawCircle(
          color = Color(0xFFE0F2FE).copy(alpha = (1f - p) * 0.22f),
          radius = 6f + p * 22f,
          center = Offset(rx, ry),
          style = Stroke(width = 1.6f),
        )
      }
    }

    // 7. Two-depth Swaying Snowflakes
    if (isSnow) {
      drops.forEach { d ->
        val progress = (d.yOffset + precipTick * d.speed * 0.28f) % 1f
        val sway = sin(progress * 2 * PI + d.x * 14).toFloat() * (if (d.isNear) 22f else 11f)
        val r = if (d.isNear) 4.4f else 2.2f
        drawCircle(
          color = Color.White.copy(alpha = if (d.isNear) 0.62f else 0.34f),
          radius = r,
          center = Offset(d.x * w + sway, progress * h),
        )
      }
    }

    // 8. Realistic Thunderstorm Lightning Flash + Forked Bolt
    if (isThunder) {
      // Double-strike flash pattern inside the 8s event cycle
      val flashA = when {
        eventClock in 2.40f..2.52f -> 0.85f
        eventClock in 2.58f..2.67f -> 0.55f
        eventClock in 6.10f..6.20f -> 0.72f
        else -> 0f
      }
      if (flashA > 0f) {
        // Sky illumination bloom
        drawRect(color = Color(0xFFE0F2FE).copy(alpha = flashA * 0.24f))

        // Forked lightning bolt
        val boltSeed = if (eventClock < 4f) 0 else 1
        val startX = w * (if (boltSeed == 0) 0.64f else 0.28f)
        val boltPath = Path().apply {
          moveTo(startX, h * 0.08f)
          lineTo(startX - w * 0.06f, h * 0.19f)
          lineTo(startX + w * 0.03f, h * 0.24f)
          lineTo(startX - w * 0.08f, h * 0.38f)
          lineTo(startX - w * 0.02f, h * 0.45f)
          lineTo(startX - w * 0.09f, h * 0.56f)
        }
        val branchPath = Path().apply {
          moveTo(startX + w * 0.03f, h * 0.24f)
          lineTo(startX + w * 0.11f, h * 0.34f)
          lineTo(startX + w * 0.09f, h * 0.42f)
        }
        // Soft electric glow
        drawPath(boltPath, color = Color(0xFF93C5FD).copy(alpha = flashA * 0.55f), style = Stroke(width = 14f, cap = StrokeCap.Round))
        drawPath(branchPath, color = Color(0xFF93C5FD).copy(alpha = flashA * 0.4f), style = Stroke(width = 8f, cap = StrokeCap.Round))
        // Crisp white-hot core
        drawPath(boltPath, color = Color.White.copy(alpha = flashA), style = Stroke(width = 4.2f, cap = StrokeCap.Round))
        drawPath(branchPath, color = Color.White.copy(alpha = flashA * 0.85f), style = Stroke(width = 2.4f, cap = StrokeCap.Round))
      }
    }

    // 9. Horizon ridge silhouette for subtle grounding depth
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
