package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SolarArcCard(
  solarStatus: SolarStatus,
  utcOffsetSeconds: Int,
  effectiveEpochSec: Long,
  use24HourTime: Boolean,
  isScrubbing: Boolean,
  onScrubToEpoch: (Long) -> Unit,
  onReturnToLive: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val timeline = solarStatus.timeline
  val dayStart = timeline.solarMidnightEpochSec
  val dayEnd = dayStart + 86_400L

  val latestDayStart = rememberUpdatedState(dayStart)
  val latestOnScrub = rememberUpdatedState(onScrubToEpoch)

  val sunriseFraction = ((timeline.sunriseEpochSec - dayStart) / 86_400f).coerceIn(0.05f, 0.48f)
  val sunsetFraction = ((timeline.sunsetEpochSec - dayStart) / 86_400f).coerceIn(0.52f, 0.95f)
  val currentFraction = ((effectiveEpochSec - dayStart) / 86_400f).coerceIn(0f, 1f)

  GlassCard(modifier = modifier.fillMaxWidth()) {
    // Header
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = if (solarStatus.isDaylight) Icons.Rounded.WbTwilight else Icons.Rounded.NightsStay,
          contentDescription = null,
          tint = if (solarStatus.isDaylight) SolarGold else HorizonCyan,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = "DAYLIGHT & NIGHTTIME",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }

      if (isScrubbing) {
        Surface(
          onClick = onReturnToLive,
          shape = RoundedCornerShape(50),
          color = SolarGold.copy(alpha = 0.22f),
          modifier = Modifier
            .height(48.dp)
            .testTag("return_to_live_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Replay,
              contentDescription = "Return to live time",
              tint = SolarGold,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = "LIVE",
              style = MaterialTheme.typography.labelMedium,
              color = SolarGold,
            )
          }
        }
      } else {
        Text(
          text = "${String.format(java.util.Locale.US, "%+.1f", solarStatus.solarElevationDeg)}° alt",
          style = MaterialTheme.typography.labelMedium,
          color = if (solarStatus.isDaylight) SolarGold else HorizonCyan,
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    // Live Phase Summary Row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      Column {
        Text(
          text = solarStatus.phase.label,
          style = MaterialTheme.typography.headlineSmall,
          color = TextPrimary,
        )
        Text(
          text = if (isScrubbing) {
            "Previewing ${SolarEngine.formatClockTime(effectiveEpochSec, utcOffsetSeconds, use24HourTime)}"
          } else {
            solarStatus.countdownLabel
          },
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
      }
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = SolarEngine.formatDurationCompact(timeline.daylightDurationSec),
          style = MaterialTheme.typography.titleMedium,
          color = SolarGold,
        )
        Text(
          text = "daylight",
          style = MaterialTheme.typography.bodySmall,
          color = TextTertiary,
        )
      }
    }

    Spacer(Modifier.height(14.dp))

    // Interactive 24-hour Solar Horizon Curve
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(126.dp)
        .testTag("solar_arc_scrubber")
        .semantics { contentDescription = "Interactive 24-hour daylight and nighttime solar curve. Drag to preview times." }
        .pointerInput(Unit) {
          detectTapGestures { offset ->
            val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
            val epoch = latestDayStart.value + (fraction * 86_400f).toLong()
            latestOnScrub.value(epoch)
          }
        }
        .pointerInput(Unit) {
          detectHorizontalDragGestures { change, _ ->
            change.consume()
            val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
            val epoch = latestDayStart.value + (fraction * 86_400f).toLong()
            latestOnScrub.value(epoch)
          }
        },
    ) {
      Canvas(modifier = Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        val horizonY = h * 0.56f
        val amplitude = h * 0.39f

        // Evaluate smooth periodic sine wave aligned exactly with sunrise/sunset crossings
        fun curveY(frac: Float): Float {
          val daySpan = (sunsetFraction - sunriseFraction).coerceAtLeast(0.05f)
          val elevNorm = if (frac in sunriseFraction..sunsetFraction) {
            val t = (frac - sunriseFraction) / daySpan
            sin(t * PI).toFloat()
          } else {
            val nightSpan = 1f - daySpan
            val t = if (frac > sunsetFraction) {
              (frac - sunsetFraction) / nightSpan
            } else {
              (frac + (1f - sunsetFraction)) / nightSpan
            }
            -sin(t * PI).toFloat()
          }
          return horizonY - elevNorm * amplitude
        }

        // Build full 24h path + separate daylight fill above horizon + night fill below horizon
        val steps = 120
        val dayFill = Path()
        val nightFillLeft = Path()
        val nightFillRight = Path()
        val fullCurve = Path()

        for (i in 0..steps) {
          val f = i.toFloat() / steps
          val x = f * w
          val y = curveY(f)
          if (i == 0) fullCurve.moveTo(x, y) else fullCurve.lineTo(x, y)
        }

        // Daylight area fill
        dayFill.moveTo(sunriseFraction * w, horizonY)
        for (i in 0..60) {
          val f = sunriseFraction + (sunsetFraction - sunriseFraction) * (i / 60f)
          dayFill.lineTo(f * w, curveY(f))
        }
        dayFill.lineTo(sunsetFraction * w, horizonY)
        dayFill.close()

        drawPath(
          path = dayFill,
          brush = Brush.verticalGradient(
            colors = listOf(SolarGold.copy(alpha = 0.36f), SolarAmber.copy(alpha = 0.06f)),
            startY = horizonY - amplitude,
            endY = horizonY,
          ),
        )

        // Nighttime left area fill
        nightFillLeft.moveTo(0f, horizonY)
        for (i in 0..30) {
          val f = sunriseFraction * (i / 30f)
          nightFillLeft.lineTo(f * w, curveY(f))
        }
        nightFillLeft.lineTo(sunriseFraction * w, horizonY)
        nightFillLeft.close()
        drawPath(
          path = nightFillLeft,
          color = Color(0xFF1E3A8A).copy(alpha = 0.28f),
        )

        // Nighttime right area fill
        nightFillRight.moveTo(sunsetFraction * w, horizonY)
        for (i in 0..30) {
          val f = sunsetFraction + (1f - sunsetFraction) * (i / 30f)
          nightFillRight.lineTo(f * w, curveY(f))
        }
        nightFillRight.lineTo(w, horizonY)
        nightFillRight.close()
        drawPath(
          path = nightFillRight,
          color = Color(0xFF1E3A8A).copy(alpha = 0.28f),
        )

        // Horizon dashed line
        drawLine(
          color = Color.White.copy(alpha = 0.35f),
          start = Offset(0f, horizonY),
          end = Offset(w, horizonY),
          strokeWidth = 2f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
        )

        // Smooth solar path line
        drawPath(
          path = fullCurve,
          brush = Brush.horizontalGradient(
            colorStops = arrayOf(
              0.0f to TwilightViolet.copy(alpha = 0.65f),
              sunriseFraction to SolarAmber,
              (sunriseFraction + sunsetFraction) / 2f to SolarGold,
              sunsetFraction to SolarAmber,
              1.0f to TwilightViolet.copy(alpha = 0.65f),
            )
          ),
          style = Stroke(width = 4.5f, cap = StrokeCap.Round),
        )

        // Sunrise & sunset horizon anchor dots
        drawCircle(color = SolarAmber, radius = 6.5f, center = Offset(sunriseFraction * w, horizonY))
        drawCircle(color = SolarAmber, radius = 6.5f, center = Offset(sunsetFraction * w, horizonY))

        // Vertical time marker line
        val markerX = currentFraction * w
        val markerY = curveY(currentFraction)
        drawLine(
          color = Color.White.copy(alpha = 0.25f),
          start = Offset(markerX, 6f),
          end = Offset(markerX, h - 6f),
          strokeWidth = 2f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
        )

        // Glowing sun/moon body on the curve
        val bodyColor = if (currentFraction in sunriseFraction..sunsetFraction) SolarGold else LunarSilver
        drawCircle(
          color = bodyColor.copy(alpha = 0.32f),
          radius = 22f,
          center = Offset(markerX, markerY),
        )
        drawCircle(
          color = bodyColor,
          radius = 9.5f,
          center = Offset(markerX, markerY),
        )
        drawCircle(
          color = Color.White,
          radius = 4.2f,
          center = Offset(markerX, markerY),
        )
      }
    }

    // Sunrise / Noon / Sunset / Night Footer Readouts
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      TimeAnchor(
        label = "SUNRISE",
        time = SolarEngine.formatClockTime(timeline.sunriseEpochSec, utcOffsetSeconds, use24HourTime),
        accent = SolarAmber,
        alignment = Alignment.Start,
      )
      TimeAnchor(
        label = "SOLAR NOON",
        time = SolarEngine.formatClockTime(timeline.solarNoonEpochSec, utcOffsetSeconds, use24HourTime),
        accent = SolarGold,
        alignment = Alignment.CenterHorizontally,
      )
      TimeAnchor(
        label = "SUNSET",
        time = SolarEngine.formatClockTime(timeline.sunsetEpochSec, utcOffsetSeconds, use24HourTime),
        accent = SolarAmber,
        alignment = Alignment.End,
      )
    }

    Spacer(Modifier.height(10.dp))

    // Day vs Night Proportion Bar
    val dayRatio = (timeline.daylightDurationSec / 86_400f).coerceIn(0.05f, 0.95f)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(RoundedCornerShape(50))
        .background(Color(0xFF1E3A8A).copy(alpha = 0.55f)),
    ) {
      Box(
        modifier = Modifier
          .weight(dayRatio)
          .height(6.dp)
          .background(Brush.horizontalGradient(listOf(SolarAmber, SolarGold))),
      )
      Box(
        modifier = Modifier
          .weight(1f - dayRatio)
          .height(6.dp)
          .background(Color(0xFF334155).copy(alpha = 0.65f)),
      )
    }
    Spacer(Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(SolarGold))
        Spacer(Modifier.width(5.dp))
        Text(
          text = "Day ${SolarEngine.formatDurationCompact(timeline.daylightDurationSec)}",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
      }
      Text(
        text = "Drag curve to preview 24h",
        style = MaterialTheme.typography.bodySmall,
        color = TextTertiary,
      )
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = "Night ${SolarEngine.formatDurationCompact(timeline.nighttimeDurationSec)}",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
        Spacer(Modifier.width(5.dp))
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(TwilightViolet))
      }
    }
  }
}

@Composable
private fun TimeAnchor(
  label: String,
  time: String,
  accent: Color,
  alignment: Alignment.Horizontal,
) {
  Column(horizontalAlignment = alignment) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = TextTertiary,
    )
    Text(
      text = time,
      style = MaterialTheme.typography.labelLarge,
      color = accent,
    )
  }
}
