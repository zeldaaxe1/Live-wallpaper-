package com.example.wallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.location.GpsLocationTracker
import com.example.data.preferences.SolisPreferencesStore
import com.example.data.repository.WeatherRepository
import com.example.domain.model.GpsPermissionStatus
import com.example.domain.model.SavedPlace
import com.example.domain.model.UserPreferences
import com.example.domain.model.WallpaperSettings
import com.example.domain.model.WallpaperSnapshot
import com.example.domain.model.WeatherCategory
import com.example.domain.model.WmoCondition
import com.example.domain.solar.SolarEngine
import com.example.domain.solar.SolarPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private data class WallpaperStar(val x: Float, val y: Float, val r: Float, val phase: Float)
private data class WallpaperDrop(val x: Float, val yOff: Float, val speed: Float, val len: Float)

class SolisLiveWallpaperService : WallpaperService() {

  override fun onCreateEngine(): Engine = SolisEngine()

  private inner class SolisEngine : Engine() {

    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefsStore by lazy { SolisPreferencesStore(applicationContext) }
    private val weatherRepo by lazy { WeatherRepository() }
    private val gpsTracker by lazy { GpsLocationTracker(applicationContext) }

    private var visible = false
    private var xOffset = 0.5f
    private var surfaceWidth = 0
    private var surfaceHeight = 0

    @Volatile
    private var snapshot: WallpaperSnapshot? = null

    @Volatile
    private var wallpaperSettings: WallpaperSettings = WallpaperSettings()

    @Volatile
    private var userPrefs: UserPreferences = UserPreferences()

    private var lastBgFetchMs = 0L

    private val frameIntervalMs = 33L // ~30fps for smooth motion + low battery draw
    private val refreshIntervalMs = 30L * 60L * 1000L

    // Fonts
    private val displayTypeface: Typeface by lazy {
      ResourcesCompat.getFont(applicationContext, R.font.outfit) ?: Typeface.DEFAULT
    }
    private val monoTypeface: Typeface by lazy {
      ResourcesCompat.getFont(applicationContext, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    }

    // Reusable Paints
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val precipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val ridgeFarPath = Path()
    private val ridgeMidPath = Path()
    private val ridgeNearPath = Path()

    // Deterministic star, cloud, and precipitation seeds
    private val stars = Random(42).let { rng ->
      List(78) {
        WallpaperStar(
          x = rng.nextFloat(),
          y = rng.nextFloat() * 0.62f,
          r = 1.2f + rng.nextFloat() * 2.4f,
          phase = rng.nextFloat() * (2 * PI).toFloat(),
        )
      }
    }

    private val drops = Random(99).let { rng ->
      List(46) {
        WallpaperDrop(
          x = rng.nextFloat(),
          yOff = rng.nextFloat(),
          speed = 0.65f + rng.nextFloat() * 0.65f,
          len = 22f + rng.nextFloat() * 34f,
        )
      }
    }

    private val startTimeMs = System.currentTimeMillis()

    private val drawRunnable = object : Runnable {
      override fun run() {
        drawFrame()
        if (visible) {
          handler.postDelayed(this, frameIntervalMs)
        }
      }
    }

    override fun onCreate(surfaceHolder: SurfaceHolder?) {
      super.onCreate(surfaceHolder)
      setOffsetNotificationsEnabled(true)

      serviceScope.launch {
        prefsStore.wallpaperSnapshotFlow.collectLatest { snap ->
          snapshot = snap
        }
      }
      serviceScope.launch {
        prefsStore.wallpaperSettingsFlow.collectLatest { settings ->
          wallpaperSettings = settings
        }
      }
      serviceScope.launch {
        prefsStore.preferencesFlow.collectLatest { prefs ->
          userPrefs = prefs
        }
      }
    }

    override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
      super.onSurfaceChanged(holder, format, width, height)
      surfaceWidth = width
      surfaceHeight = height
      if (visible) {
        handler.removeCallbacks(drawRunnable)
        handler.post(drawRunnable)
      }
    }

    override fun onOffsetsChanged(
      xOffset: Float,
      yOffset: Float,
      xOffsetStep: Float,
      yOffsetStep: Float,
      xPixelOffset: Int,
      yPixelOffset: Int,
    ) {
      this.xOffset = xOffset.coerceIn(0f, 1f)
    }

    override fun onVisibilityChanged(visible: Boolean) {
      this.visible = visible
      handler.removeCallbacks(drawRunnable)
      if (visible) {
        handler.post(drawRunnable)
        maybeRefreshWeatherInBackground()
      }
    }

    override fun onSurfaceDestroyed(holder: SurfaceHolder?) {
      visible = false
      handler.removeCallbacks(drawRunnable)
      super.onSurfaceDestroyed(holder)
    }

    override fun onDestroy() {
      visible = false
      handler.removeCallbacks(drawRunnable)
      serviceScope.cancel()
      super.onDestroy()
    }

    private fun maybeRefreshWeatherInBackground() {
      val now = System.currentTimeMillis()
      val snapAge = snapshot?.let { now - it.updatedAtEpochMs } ?: Long.MAX_VALUE
      if (now - lastBgFetchMs < 5 * 60_000L && snapAge < refreshIntervalMs) return
      if (snapAge < refreshIntervalMs) return

      lastBgFetchMs = now
      serviceScope.launch {
        val currentSnap = snapshot
        val targetPlace: SavedPlace? = if (currentSnap?.isCurrentGps == true &&
          gpsTracker.checkPermissionStatus() != GpsPermissionStatus.DENIED &&
          gpsTracker.isLocationEnabled()
        ) {
          val tel = gpsTracker.getAccurateLocation(highAccuracy = false)
          if (tel != null) {
            SavedPlace(
              id = "wallpaper_gps",
              name = tel.placeName,
              region = tel.regionName,
              country = tel.countryName,
              latitude = tel.latitude,
              longitude = tel.longitude,
              isCurrentGps = true,
            )
          } else {
            SavedPlace("wallpaper_saved", currentSnap.placeName, latitude = currentSnap.latitude, longitude = currentSnap.longitude, isCurrentGps = true)
          }
        } else if (currentSnap != null) {
          SavedPlace("wallpaper_saved", currentSnap.placeName, latitude = currentSnap.latitude, longitude = currentSnap.longitude)
        } else {
          null
        }

        val place = targetPlace ?: return@launch
        weatherRepo.fetchForecast(place).onSuccess { bundle ->
          val today = bundle.daily.firstOrNull()
          val updated = WallpaperSnapshot(
            placeName = place.name,
            latitude = bundle.latitude,
            longitude = bundle.longitude,
            utcOffsetSeconds = bundle.utcOffsetSeconds,
            timezoneAbbreviation = bundle.timezoneAbbreviation,
            temperatureC = bundle.current.temperatureC,
            weatherCode = bundle.current.condition.code,
            sunriseEpochSec = today?.sunriseEpochSec ?: (bundle.current.timeEpochSec - 18_000L),
            sunsetEpochSec = today?.sunsetEpochSec ?: (bundle.current.timeEpochSec + 18_000L),
            updatedAtEpochMs = System.currentTimeMillis(),
            isCurrentGps = place.isCurrentGps,
          )
          snapshot = updated
          prefsStore.saveWallpaperSnapshot(updated)
        }
      }
    }

    private fun drawFrame() {
      val holder = surfaceHolder ?: return
      if (!holder.surface.isValid) return
      var canvas: Canvas? = null
      try {
        canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          holder.lockHardwareCanvas()
        } else {
          holder.lockCanvas()
        }
        if (canvas != null) {
          renderScene(canvas)
        }
      } catch (_: Exception) {
        // Ignore transient surface state errors
      } finally {
        if (canvas != null) {
          try {
            holder.unlockCanvasAndPost(canvas)
          } catch (_: Exception) {
          }
        }
      }
    }

    private fun renderScene(canvas: Canvas) {
      val w = canvas.width.toFloat()
      val h = canvas.height.toFloat()
      if (w <= 0f || h <= 0f) return

      val elapsedSec = (System.currentTimeMillis() - startTimeMs) / 1000f
      val nowEpochSec = System.currentTimeMillis() / 1000L
      val snap = snapshot
      val settings = wallpaperSettings
      val prefs = userPrefs

      // Resolve solar state from snapshot or local clock fallback
      val utcOffset = snap?.utcOffsetSeconds ?: (TimeZone.getDefault().getOffset(nowEpochSec * 1000L) / 1000)
      val midnight = SolarEngine.localMidnightEpochSec(nowEpochSec, utcOffset)
      val sunrise = snap?.sunriseEpochSec?.let { alignToDay(it, midnight, utcOffset) } ?: (midnight + 6 * 3600L)
      val sunset = snap?.sunsetEpochSec?.let { alignToDay(it, midnight, utcOffset) } ?: (midnight + 18 * 3600L)
      val daylightDur = (sunset - sunrise).coerceAtLeast(3600L)
      val solarNoon = sunrise + daylightDur / 2L
      val goldenWindow = (daylightDur / 8L).coerceIn(1800L, 3600L)

      val phase = when {
        nowEpochSec < sunrise - 3600L -> SolarPhase.NIGHT
        nowEpochSec < sunrise - 1800L -> SolarPhase.NAUTICAL_DAWN
        nowEpochSec < sunrise -> SolarPhase.CIVIL_DAWN
        nowEpochSec < sunrise + goldenWindow -> SolarPhase.GOLDEN_HOUR_AM
        nowEpochSec < solarNoon - 3600L -> SolarPhase.MORNING
        nowEpochSec < solarNoon + 3600L -> SolarPhase.MIDDAY
        nowEpochSec < sunset - goldenWindow -> SolarPhase.AFTERNOON
        nowEpochSec < sunset -> SolarPhase.GOLDEN_HOUR_PM
        nowEpochSec < sunset + 1800L -> SolarPhase.BLUE_HOUR_PM
        nowEpochSec < sunset + 3600L -> SolarPhase.NAUTICAL_DUSK
        else -> SolarPhase.NIGHT
      }

      val isDaylight = nowEpochSec in sunrise until sunset
      val daylightProgress = if (daylightDur > 0L) ((nowEpochSec - sunrise).toFloat() / daylightDur).coerceIn(0f, 1f) else 0.5f
      val nightDur = (86_400L - daylightDur).coerceAtLeast(3600L)
      val nightProgress = when {
        isDaylight -> 0f
        nowEpochSec >= sunset -> ((nowEpochSec - sunset).toFloat() / nightDur).coerceIn(0f, 1f)
        else -> ((nowEpochSec - (sunset - 86_400L)).toFloat() / nightDur).coerceIn(0f, 1f)
      }

      val condition = snap?.let { WmoCondition.fromCode(it.weatherCode) }
      val category = if (settings.liveWeatherEffects) condition?.category ?: WeatherCategory.CLEAR else WeatherCategory.CLEAR
      val isOvercast = category in setOf(
        WeatherCategory.CLOUDY, WeatherCategory.FOG, WeatherCategory.DRIZZLE,
        WeatherCategory.RAIN, WeatherCategory.FREEZING_RAIN, WeatherCategory.SHOWER, WeatherCategory.THUNDERSTORM,
      )

      val parallaxShift = if (settings.subtleParallax) (xOffset - 0.5f) * w * 0.14f else 0f

      // 1. Living Atmospheric Gradient Sky
      val (topC, midC, botC) = paletteFor(phase, isOvercast)
      bgPaint.shader = LinearGradient(
        0f, 0f, 0f, h,
        intArrayOf(topC, midC, botC),
        floatArrayOf(0f, 0.56f, 1f),
        Shader.TileMode.CLAMP,
      )
      canvas.drawRect(0f, 0f, w, h, bgPaint)

      // 2. Twinkling Starfield (Night & Twilight)
      val starBase = when (phase) {
        SolarPhase.NIGHT -> 0.88f
        SolarPhase.NAUTICAL_DAWN, SolarPhase.NAUTICAL_DUSK -> 0.58f
        SolarPhase.BLUE_HOUR_PM, SolarPhase.CIVIL_DAWN -> 0.28f
        else -> 0f
      } * if (category == WeatherCategory.CLEAR || category == WeatherCategory.PARTLY_CLOUDY) 1f else 0.24f

      if (starBase > 0.02f) {
        val starParallax = parallaxShift * 0.28f
        stars.forEach { s ->
          val tw = 0.45f + 0.55f * (0.5f + 0.5f * sin(elapsedSec * 1.4f + s.phase))
          val a = (starBase * tw * 255f).toInt().coerceIn(0, 255)
          starPaint.color = Color.argb(a, 245, 248, 255)
          val sx = wrapX(s.x * w - starParallax, w)
          canvas.drawCircle(sx, s.y * h, s.r, starPaint)
        }
      }

      // 3. Celestial Body: Sun (day) or astronomically shaded Moon (night)
      val bodyParallax = parallaxShift * 0.5f
      if (isDaylight) {
        val sx = w * (0.14f + daylightProgress * 0.72f) - bodyParallax
        val arc = sin(daylightProgress * PI).toFloat()
        val sy = h * (0.50f - arc * 0.28f)
        val sunColor = if (phase == SolarPhase.GOLDEN_HOUR_AM || phase == SolarPhase.GOLDEN_HOUR_PM) {
          Color.rgb(255, 168, 76)
        } else {
          Color.rgb(255, 214, 102)
        }
        val glowAlpha = if (isOvercast) 46 else 115
        val glowR = w * 0.56f
        glowPaint.shader = RadialGradient(
          sx, sy, glowR,
          intArrayOf(
            Color.argb(glowAlpha, Color.red(sunColor), Color.green(sunColor), Color.blue(sunColor)),
            Color.argb(glowAlpha / 4, Color.red(sunColor), Color.green(sunColor), Color.blue(sunColor)),
            Color.TRANSPARENT,
          ),
          floatArrayOf(0f, 0.45f, 1f),
          Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(sx, sy, glowR, glowPaint)
        if (!isOvercast) {
          bodyPaint.color = Color.argb(235, 255, 246, 206)
          canvas.drawCircle(sx, sy, w * 0.055f, bodyPaint)
        }
      } else {
        val mx = w * (0.18f + nightProgress * 0.64f) - bodyParallax
        val arc = sin(nightProgress * PI).toFloat()
        val my = h * (0.38f - arc * 0.16f)
        val glowR = w * 0.36f
        glowPaint.shader = RadialGradient(
          mx, my, glowR,
          intArrayOf(Color.argb(60, 220, 232, 255), Color.argb(18, 147, 197, 253), Color.TRANSPARENT),
          floatArrayOf(0f, 0.45f, 1f),
          Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(mx, my, glowR, glowPaint)

        // Accurate real-time moon phase disc
        val moonInfo = SolarEngine.computeMoonPhase(nowEpochSec)
        val moonR = w * 0.048f
        bodyPaint.color = Color.rgb(26, 36, 58)
        canvas.drawCircle(mx, my, moonR, bodyPaint)
        val slices = 30
        val step = (moonR * 2f) / slices
        bodyPaint.color = Color.rgb(236, 242, 250)
        bodyPaint.strokeWidth = step + 1.4f
        for (i in 0 until slices) {
          val yl = -moonR + (i + 0.5f) * step
          val ratio = (yl / moonR).coerceIn(-1f, 1f)
          val hw = sqrt((1f - ratio * ratio).coerceAtLeast(0f)) * moonR
          val termX = hw * (1f - 2f * moonInfo.illuminationFraction)
          val x1 = if (moonInfo.isWaxing) mx + termX else mx - hw
          val x2 = if (moonInfo.isWaxing) mx + hw else mx - termX
          if (x2 > x1) {
            canvas.drawLine(x1, my + yl, x2, my + yl, bodyPaint)
          }
        }
      }

      // 4. Drifting Soft Atmospheric Clouds
      if (category != WeatherCategory.CLEAR) {
        val veilAlpha = if (category == WeatherCategory.PARTLY_CLOUDY) 28 else 46
        val drift = (elapsedSec * 0.018f) % 1.4f
        for (i in 0..3) {
          val cx = (((drift + i * 0.36f) % 1.4f) - 0.2f) * w - parallaxShift * (0.4f + i * 0.1f)
          val cy = h * (0.18f + (i % 3) * 0.11f)
          val cr = w * (0.38f + (i % 2) * 0.14f)
          glowPaint.shader = RadialGradient(
            cx, cy, cr,
            intArrayOf(Color.argb(veilAlpha, 241, 245, 249), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
          )
          canvas.drawCircle(cx, cy, cr, glowPaint)
        }
      }

      // 5. Precipitation (Live Rain / Snow)
      val isRain = category in setOf(
        WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.FREEZING_RAIN,
        WeatherCategory.SHOWER, WeatherCategory.THUNDERSTORM,
      )
      if (isRain) {
        precipPaint.strokeWidth = 2.6f
        precipPaint.color = Color.argb(72, 186, 230, 253)
        drops.forEach { d ->
          val prog = (d.yOff + elapsedSec * d.speed * 0.78f) % 1f
          val x = d.x * w - prog * 36f
          val y = prog * h
          canvas.drawLine(x, y, x - 9f, y + d.len, precipPaint)
        }
      } else if (category == WeatherCategory.SNOW) {
        bodyPaint.color = Color.argb(120, 255, 255, 255)
        drops.forEach { d ->
          val prog = (d.yOff + elapsedSec * d.speed * 0.18f) % 1f
          val sway = sin(prog * 2 * PI + d.x * 12).toFloat() * 18f
          canvas.drawCircle(d.x * w + sway, prog * h, 3f + (d.len % 4f), bodyPaint)
        }
      }

      // 6. Layered Horizon Mountain Ridges
      if (settings.showHorizonRidges) {
        drawRidge(canvas, ridgeFarPath, w, h, baseY = 0.74f, amp = 0.055f, shift = parallaxShift * 0.25f, seed = 0.2f, color = Color.argb(70, 9, 18, 38))
        drawRidge(canvas, ridgeMidPath, w, h, baseY = 0.80f, amp = 0.048f, shift = parallaxShift * 0.55f, seed = 1.9f, color = Color.argb(120, 7, 14, 30))
        drawRidge(canvas, ridgeNearPath, w, h, baseY = 0.865f, amp = 0.038f, shift = parallaxShift * 0.9f, seed = 3.7f, color = Color.argb(185, 5, 10, 22))
      }

      // 7. Subtle Minimalist Telemetry Overlay (bottom horizon band, clear of launcher icons/clock)
      if (snap != null && (settings.showWeatherOverlay || settings.showPhaseLocation)) {
        val baseY = h * 0.915f
        if (settings.showWeatherOverlay) {
          val tempStr = SolarEngine.formatTemp(snap.temperatureC, prefs.temperatureUnit)
          val condStr = condition?.shortLabel ?: "Clear"
          textPaint.typeface = displayTypeface
          textPaint.textSize = w * 0.068f
          textPaint.color = Color.argb(228, 248, 250, 252)
          canvas.drawText("$tempStr  $condStr", w / 2f, baseY - w * 0.052f, textPaint)
        }
        if (settings.showPhaseLocation) {
          val subtitle = "${snap.placeName.uppercase(Locale.US)}  •  ${phase.label.uppercase(Locale.US)}"
          textPaint.typeface = monoTypeface
          textPaint.textSize = w * 0.027f
          textPaint.color = Color.argb(176, 203, 213, 225)
          canvas.drawText(subtitle, w / 2f, baseY, textPaint)
        }
      }
    }

    private fun drawRidge(
      canvas: Canvas,
      path: Path,
      w: Float,
      h: Float,
      baseY: Float,
      amp: Float,
      shift: Float,
      seed: Float,
      color: Int,
    ) {
      path.reset()
      val steps = 28
      path.moveTo(0f, h)
      for (i in 0..steps) {
        val t = i.toFloat() / steps
        val x = t * w
        val sample = (x + shift) / w * 4.2f + seed
        val yOff = sin(sample * PI).toFloat() * 0.6f + cos(sample * 2.1 * PI).toFloat() * 0.4f
        path.lineTo(x, h * (baseY - yOff * amp))
      }
      path.lineTo(w, h)
      path.close()
      ridgePaint.color = color
      canvas.drawPath(path, ridgePaint)
    }

    private fun wrapX(x: Float, w: Float): Float {
      var res = x % w
      if (res < 0f) res += w
      return res
    }

    private fun alignToDay(epochSec: Long, targetMidnight: Long, utcOffsetSec: Int): Long {
      val origMidnight = SolarEngine.localMidnightEpochSec(epochSec, utcOffsetSec)
      val offsetInDay = (epochSec - origMidnight).coerceIn(0L, 86_399L)
      return targetMidnight + offsetInDay
    }

    private fun paletteFor(phase: SolarPhase, overcast: Boolean): Triple<Int, Int, Int> {
      if (overcast && phase.isDaylight) {
        return Triple(Color.rgb(46, 61, 79), Color.rgb(77, 96, 115), Color.rgb(121, 140, 158))
      }
      if (overcast && !phase.isDaylight) {
        return Triple(Color.rgb(10, 15, 26), Color.rgb(22, 31, 48), Color.rgb(37, 50, 71))
      }
      return when (phase) {
        SolarPhase.NIGHT -> Triple(Color.rgb(6, 13, 30), Color.rgb(14, 29, 59), Color.rgb(26, 45, 84))
        SolarPhase.NAUTICAL_DAWN -> Triple(Color.rgb(14, 26, 54), Color.rgb(40, 52, 94), Color.rgb(93, 70, 110))
        SolarPhase.CIVIL_DAWN, SolarPhase.GOLDEN_HOUR_AM -> Triple(Color.rgb(33, 60, 107), Color.rgb(123, 96, 126), Color.rgb(233, 154, 110))
        SolarPhase.MORNING -> Triple(Color.rgb(31, 102, 168), Color.rgb(79, 154, 210), Color.rgb(154, 207, 239))
        SolarPhase.MIDDAY, SolarPhase.AFTERNOON -> Triple(Color.rgb(19, 88, 166), Color.rgb(51, 131, 200), Color.rgb(126, 192, 238))
        SolarPhase.GOLDEN_HOUR_PM -> Triple(Color.rgb(30, 55, 104), Color.rgb(140, 83, 104), Color.rgb(240, 150, 92))
        SolarPhase.BLUE_HOUR_PM, SolarPhase.NAUTICAL_DUSK -> Triple(Color.rgb(13, 31, 69), Color.rgb(31, 62, 115), Color.rgb(78, 107, 156))
      }
    }
  }
}
