package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.solar.SolarEngine
import com.example.domain.solar.SolarStatus
import com.example.ui.theme.HorizonCyan
import com.example.ui.theme.LunarSilver
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.TwilightViolet
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 24-hour circular Celestial Dial showing Night, Twilight, Golden Hour, and Daylight arcs,
 * with live ticking sun/moon indicator and central countdown.
 */
@Composable
fun CelestialDial(
  solarStatus: SolarStatus,
  utcOffsetSeconds: Int,
  nowEpochSec: Long,
  use24HourTime: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeline = solarStatus.timeline
  val dayStart = timeline.solarMidnightEpochSec

  // Convert an epoch timestamp to angle degrees (00:00 at bottom = 90°, 12:00 at top = 270°, clockwise)
  fun epochToAngleDeg(epoch: Long): Float {
    val frac = ((epoch - dayStart).toFloat() / 86_400f).coerceIn(0f, 1f)
    return 90f + frac * 360f
  }

  val sunriseAngle = epochToAngleDeg(timeline.sunriseEpochSec)
  val sunsetAngle = epochToAngleDeg(timeline.sunsetEpochSec)
  val goldenAmEndAngle = epochToAngleDeg(timeline.goldenHourAmEndEpochSec)
  val goldenPmStartAngle = epochToAngleDeg(timeline.goldenHourPmStartEpochSec)
  val civilDawnAngle = epochToAngleDeg(timeline.civilDawnEpochSec)
  val civilDuskAngle = epochToAngleDeg(timeline.civilDuskEpochSec)
  val nowAngle = epochToAngleDeg(nowEpochSec)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .aspectRatio(1f)
      .padding(8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val minDim = size.minDimension
      val center = Offset(size.width / 2f, size.height / 2f)
      val strokeW = minDim * 0.068f
      val radius = (minDim - strokeW * 1.8f) / 2f
      val arcRectTopLeft = Offset(center.x - radius, center.y - radius)
      val arcSize = Size(radius * 2f, radius * 2f)

      // Outer subtle tick ring (24 hours)
      val tickOuter = radius + strokeW * 0.72f
      val tickInner = radius + strokeW * 0.56f
      for (h in 0 until 24) {
        val a = Math.toRadians((90.0 + h * 15.0))
        val isMajor = h % 6 == 0
        drawLine(
          color = Color.White.copy(alpha = if (isMajor) 0.55f else 0.18f),
          start = Offset(center.x + (cos(a) * tickInner).toFloat(), center.y + (sin(a) * tickInner).toFloat()),
          end = Offset(center.x + (cos(a) * tickOuter).toFloat(), center.y + (sin(a) * tickOuter).toFloat()),
          strokeWidth = if (isMajor) 4f else 2f,
          cap = StrokeCap.Round,
        )
      }

      // Base full night track
      drawArc(
        color = Color(0xFF1E2B4D).copy(alpha = 0.85f),
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = arcRectTopLeft,
        size = arcSize,
        style = Stroke(width = strokeW, cap = StrokeCap.Butt),
      )

      // Civil Dawn arc
      val dawnSweep = (sunriseAngle - civilDawnAngle).coerceAtLeast(1f)
      drawArc(
        color = TwilightViolet.copy(alpha = 0.75f),
        startAngle = civilDawnAngle,
        sweepAngle = dawnSweep,
        useCenter = false,
        topLeft = arcRectTopLeft,
        size = arcSize,
        style = Stroke(width = strokeW),
      )

      // Blue Hour / Civil Dusk arc
      val duskSweep = (civilDuskAngle - sunsetAngle).coerceAtLeast(1f)
      drawArc(
        color = Color(0xFF60A5FA).copy(alpha = 0.72f),
        startAngle = sunsetAngle,
        sweepAngle = duskSweep,
        useCenter = false,
        topLeft = arcRectTopLeft,
        size = arcSize,
        style = Stroke(width = strokeW),
      )

      // Golden Hour AM arc
      drawArc(
        color = SolarAmber,
        startAngle = sunriseAngle,
        sweepAngle = (goldenAmEndAngle - sunriseAngle).coerceAtLeast(2f),
        useCenter = false,
        topLeft = arcRectTopLeft,
        size = arcSize,
        style = Stroke(width = strokeW),
      )

      // Main Daylight arc
      val daylightSweep = (goldenPmStartAngle - goldenAmEndAngle).coerceAtLeast(4f)
      drawArc(
        brush = Brush.sweepGradient(
          colors = listOf(SolarGold, Color(0xFFFFE082), SolarGold, SolarAmber),
          center = center,
        ),
        startAngle = goldenAmEndAngle,
        sweepAngle = daylightSweep,
        useCenter = false,
        topLeft = arcRectTopLeft,
        size = arcSize,
        style = Stroke(width = strokeW),
      )

      // Golden Hour PM arc
      drawArc(
        color = SolarAmber,
        startAngle = goldenPmStartAngle,
        sweepAngle = (sunsetAngle - goldenPmStartAngle).coerceAtLeast(2f),
        useCenter = false,
        topLeft = arcRectTopLeft,
        size = arcSize,
        style = Stroke(width = strokeW),
      )

      // Inner horizon glass circle
      drawCircle(
        color = Color(0xFF0A1426).copy(alpha = 0.45f),
        radius = radius - strokeW * 0.65f,
        center = center,
      )

      // Faint inner dashed horizon line aligning sunrise/sunset
      val srRad = Math.toRadians(sunriseAngle.toDouble())
      val ssRad = Math.toRadians(sunsetAngle.toDouble())
      val innerR = radius - strokeW * 0.55f
      drawLine(
        color = Color.White.copy(alpha = 0.16f),
        start = Offset(center.x + (cos(srRad) * innerR).toFloat(), center.y + (sin(srRad) * innerR).toFloat()),
        end = Offset(center.x + (cos(ssRad) * innerR).toFloat(), center.y + (sin(ssRad) * innerR).toFloat()),
        strokeWidth = 2f,
      )

      // Current time celestial pointer
      val nowRad = Math.toRadians(nowAngle.toDouble())
      val px = center.x + (cos(nowRad) * radius).toFloat()
      val py = center.y + (sin(nowRad) * radius).toFloat()
      val bodyColor = if (solarStatus.isDaylight) SolarGold else LunarSilver

      // Halo glow
      drawCircle(
        color = bodyColor.copy(alpha = 0.35f),
        radius = strokeW * 0.92f,
        center = Offset(px, py),
      )
      drawCircle(
        color = bodyColor,
        radius = strokeW * 0.46f,
        center = Offset(px, py),
      )
      drawCircle(
        color = Color.White,
        radius = strokeW * 0.22f,
        center = Offset(px, py),
      )
    }

    // Center live solar telemetry
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 36.dp),
    ) {
      Text(
        text = solarStatus.phase.label.uppercase(Locale.US),
        style = MaterialTheme.typography.labelSmall,
        color = if (solarStatus.isDaylight) SolarGold else HorizonCyan,
        textAlign = TextAlign.Center,
      )
      Text(
        text = SolarEngine.formatClockTime(nowEpochSec, utcOffsetSeconds, use24HourTime, includeSeconds = true),
        style = MaterialTheme.typography.headlineLarge,
        color = TextPrimary,
        textAlign = TextAlign.Center,
      )
      Text(
        text = SolarEngine.formatDurationDetailed(solarStatus.phaseRemainingSec),
        style = MaterialTheme.typography.labelLarge,
        color = TextSecondary,
      )
      Text(
        text = if (solarStatus.isDaylight) "until sunset" else "until sunrise",
        style = MaterialTheme.typography.bodySmall,
        color = TextTertiary,
      )
      Text(
        text = "Solar alt ${String.format(Locale.US, "%+.1f°", solarStatus.solarElevationDeg)}",
        style = MaterialTheme.typography.labelMedium,
        color = if (solarStatus.isDaylight) SolarAmber else TwilightViolet,
        modifier = Modifier.padding(top = 6.dp),
      )
    }
  }
}

@Composable
fun MoonPhaseCanvas(
  illuminationFraction: Float,
  isWaxing: Boolean,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val r = size.minDimension / 2f
    val c = Offset(size.width / 2f, size.height / 2f)

    // Shadowed lunar sphere
    drawCircle(color = Color(0xFF1E293B), radius = r, center = c)

    // Soft glow
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(LunarSilver.copy(alpha = 0.25f), Color.Transparent),
        center = c,
        radius = r * 1.35f,
      ),
      radius = r * 1.35f,
      center = c,
    )

    // Illuminated portion drawn cleanly via horizontal scan slices for crisp crescent/gibbous terminator
    val slices = 36
    val step = (r * 2f) / slices
    for (i in 0 until slices) {
      val yLocal = -r + (i + 0.5f) * step
      val ratio = (yLocal / r).coerceIn(-1f, 1f)
      val halfW = kotlin.math.sqrt((1f - ratio * ratio).coerceAtLeast(0f)) * r
      val terminatorX = halfW * (1f - 2f * illuminationFraction)
      val xStart: Float
      val xEnd: Float
      if (isWaxing) {
        xStart = c.x + terminatorX
        xEnd = c.x + halfW
      } else {
        xStart = c.x - halfW
        xEnd = c.x - terminatorX
      }
      if (xEnd > xStart) {
        drawLine(
          color = LunarSilver,
          start = Offset(xStart, c.y + yLocal),
          end = Offset(xEnd, c.y + yLocal),
          strokeWidth = step + 1.2f,
        )
      }
    }

    // Subtle rim outline
    drawCircle(
      color = Color.White.copy(alpha = 0.2f),
      radius = r,
      center = c,
      style = Stroke(width = 1.5f),
    )
  }
}
