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
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.SurfaceHolder
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.alerts.WeatherAlertHelper
import com.example.data.location.GpsLocationTracker
import com.example.data.preferences.SolisPreferencesStore
import com.example.data.repository.WeatherRepository
import com.example.domain.model.GpsPermissionStatus
import com.example.domain.model.SavedPlace
import com.example.domain.model.UserPreferences
import com.example.domain.model.WallpaperHourlyItem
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private data class WallpaperStar(val x: Float, val y: Float, val r: Float, val phase: Float)
private data class WallpaperDrop(val x: Float, val yOff: Float, val speed: Float, val len: Float, val isNear: Boolean)
private data class WallpaperCloud(val baseX: Float, val y: Float, val scale: Float, val speed: Float, val puffs: Int)

class SolisLiveWallpaperService : WallpaperService() {

  override fun onCreateEngine(): Engine = SolisEngine()

  private inner class SolisEngine : Engine() {

    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefsStore by lazy { SolisPreferencesStore(applicationContext) }
    private val weatherRepo by lazy { WeatherRepository(applicationContext) }
    private val gpsTracker by lazy { GpsLocationTracker(applicationContext) }

    private var visible = false
    private var xOffset = 0.5f

    @Volatile
    private var snapshot: WallpaperSnapshot? = null

    @Volatile
    private var wallpaperSettings: WallpaperSettings = WallpaperSettings()

    @Volatile
    private var userPrefs: UserPreferences = UserPreferences()

    private var lastBgFetchMs = 0L
    private var lastInteractionMs = System.currentTimeMillis()
    private var lastDoubleTapMs = 0L

    @Volatile
    private var isFetchingNow = false

    @Volatile
    private var updatedBadgeUntilMs = 0L

    @Volatile
    private var lastRenderedIsNight = false

    private val gestureDetector by lazy {
      GestureDetector(
        applicationContext,
        object : GestureDetector.SimpleOnGestureListener() {
          override fun onDoubleTap(e: MotionEvent): Boolean {
            if (wallpaperSettings.doubleTapToRefresh) {
              val now = System.currentTimeMillis()
              if (now - lastDoubleTapMs > 4_000L) {
                lastDoubleTapMs = now
                lastInteractionMs = now
                maybeRefreshWeatherInBackground(force = true)
                return true
              }
            }
            return false
          }
        },
      )
    }

    private fun currentFrameIntervalMs(): Long {
      if (!wallpaperSettings.batterySaverNightMode) return 33L
      val idle = System.currentTimeMillis() - lastInteractionMs > 12_000L
      return when {
        lastRenderedIsNight && idle -> 140L // ~7fps ultra-low power night idle
        lastRenderedIsNight || idle -> 90L  // ~11fps eco mode
        else -> 33L                         // ~30fps active daylight
      }
    }

    private val displayTypeface: Typeface by lazy {
      ResourcesCompat.getFont(applicationContext, R.font.outfit) ?: Typeface.DEFAULT
    }
    private val monoTypeface: Typeface by lazy {
      ResourcesCompat.getFont(applicationContext, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val precipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 2f
    }
    private val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 2f
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.5f }
    private val miniIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bodyTypeface: Typeface by lazy {
      ResourcesCompat.getFont(applicationContext, R.font.inter) ?: Typeface.DEFAULT
    }
    private val ridgeFarPath = Path()
    private val ridgeMidPath = Path()
    private val ridgeNearPath = Path()
    private val rayPath = Path()
    private val boltPath = Path()
    private val branchPath = Path()
    private val iconBoltPath = Path()

    private val stars = Random(42).let { rng ->
      List(84) {
        WallpaperStar(
          x = rng.nextFloat(),
          y = rng.nextFloat() * 0.62f,
          r = 1.2f + rng.nextFloat() * 2.4f,
          phase = rng.nextFloat() * (2 * PI).toFloat(),
        )
      }
    }

    private val drops = Random(99).let { rng ->
      List(64) { i ->
        val near = i % 3 == 0
        WallpaperDrop(
          x = rng.nextFloat(),
          yOff = rng.nextFloat(),
          speed = if (near) 1.0f + rng.nextFloat() * 0.45f else 0.58f + rng.nextFloat() * 0.35f,
          len = if (near) 32f + rng.nextFloat() * 28f else 18f + rng.nextFloat() * 18f,
          isNear = near,
        )
      }
    }

    private val clouds = listOf(
      WallpaperCloud(baseX = 0.08f, y = 0.14f, scale = 1.1f, speed = 0.012f, puffs = 4),
      WallpaperCloud(baseX = 0.55f, y = 0.22f, scale = 0.88f, speed = 0.018f, puffs = 3),
      WallpaperCloud(baseX = 0.82f, y = 0.11f, scale = 1.25f, speed = 0.009f, puffs = 4),
      WallpaperCloud(baseX = 0.30f, y = 0.30f, scale = 0.96f, speed = 0.015f, puffs = 3),
    )

    private val ripples = Random(77).let { rng ->
      List(10) { Triple(0.08f + rng.nextFloat() * 0.84f, 0.84f + rng.nextFloat() * 0.10f, rng.nextFloat()) }
    }

    private val startTimeMs = System.currentTimeMillis()

    private val drawRunnable = object : Runnable {
      override fun run() {
        drawFrame()
        if (visible) {
          maybeRefreshWeatherInBackground(force = false)
          handler.postDelayed(this, currentFrameIntervalMs())
        }
      }
    }

    override fun onCreate(surfaceHolder: SurfaceHolder?) {
      super.onCreate(surfaceHolder)
      setOffsetNotificationsEnabled(true)
      setTouchEventsEnabled(true)

      serviceScope.launch {
        prefsStore.wallpaperSnapshotFlow.collectLatest { snap -> snapshot = snap }
      }
      serviceScope.launch {
        prefsStore.wallpaperSettingsFlow.collectLatest { settings -> wallpaperSettings = settings }
      }
      serviceScope.launch {
        prefsStore.preferencesFlow.collectLatest { prefs -> userPrefs = prefs }
      }
    }

    override fun onTouchEvent(event: MotionEvent?) {
      if (event != null) {
        if (event.action == MotionEvent.ACTION_DOWN) {
          lastInteractionMs = System.currentTimeMillis()
        }
        gestureDetector.onTouchEvent(event)
      }
      super.onTouchEvent(event)
    }

    override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
      super.onSurfaceChanged(holder, format, width, height)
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
        lastInteractionMs = System.currentTimeMillis()
        handler.post(drawRunnable)
        maybeRefreshWeatherInBackground(force = false)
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

    private fun maybeRefreshWeatherInBackground(force: Boolean) {
      if (isFetchingNow) return
      val now = System.currentTimeMillis()
      val currentSnap = snapshot
      val refreshIntervalMs = wallpaperSettings.refreshIntervalMinutes.coerceIn(5, 60) * 60L * 1000L
      val snapAge = currentSnap?.let { now - it.updatedAtEpochMs } ?: Long.MAX_VALUE
      val missingForecast = currentSnap == null || currentSnap.hourlyPreview.isEmpty()
      if (!force && !missingForecast && snapAge < refreshIntervalMs) return
      if (!force && now - lastBgFetchMs < 60_000L && !missingForecast) return
      if (!force && now - lastBgFetchMs < 20_000L && missingForecast) return

      lastBgFetchMs = now
      isFetchingNow = true
      serviceScope.launch {
        try {
          val targetPlace: SavedPlace? = when {
          (currentSnap == null || currentSnap.isCurrentGps) &&
            gpsTracker.checkPermissionStatus() != GpsPermissionStatus.DENIED &&
            gpsTracker.isLocationEnabled() -> {
            val tel = gpsTracker.getAccurateLocation(highAccuracy = false)
            if (tel != null) {
              SavedPlace("wallpaper_gps", tel.placeName, tel.regionName, tel.countryName, tel.latitude, tel.longitude, isCurrentGps = true)
            } else if (currentSnap != null) {
              SavedPlace("wallpaper_saved", currentSnap.placeName, latitude = currentSnap.latitude, longitude = currentSnap.longitude, isCurrentGps = currentSnap.isCurrentGps)
            } else {
              prefsStore.savedPlacesFlow.first().firstOrNull()
            }
          }
          currentSnap != null -> {
            SavedPlace("wallpaper_saved", currentSnap.placeName, latitude = currentSnap.latitude, longitude = currentSnap.longitude)
          }
          else -> {
            prefsStore.savedPlacesFlow.first().firstOrNull()
          }
        }

        val place = targetPlace ?: return@launch
        weatherRepo.fetchForecast(place).onSuccess { bundle ->
          val today = bundle.daily.firstOrNull()
          val nowSec = System.currentTimeMillis() / 1000L
          val startIdx = bundle.hourly.indexOfFirst { it.timeEpochSec >= nowSec - 1800L }.coerceAtLeast(0)
          val upcoming = bundle.hourly.drop(startIdx).take(5).map { h ->
            WallpaperHourlyItem(
              timeEpochSec = h.timeEpochSec,
              temperatureC = h.temperatureC,
              weatherCode = h.condition.code,
              precipProbability = h.precipProbability,
              isDay = h.isDay,
            )
          }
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
            apparentTempC = bundle.current.apparentTempC,
            tempMaxC = today?.tempMaxC,
            tempMinC = today?.tempMinC,
            humidityPercent = bundle.current.humidityPercent,
            windSpeedKmh = bundle.current.windSpeedKmh,
            precipProbability = upcoming.firstOrNull()?.precipProbability ?: today?.precipProbabilityMax,
            hourlyPreview = upcoming,
          )
          snapshot = updated
          prefsStore.saveWallpaperSnapshot(updated)
          updatedBadgeUntilMs = System.currentTimeMillis() + 2_200L
          if (userPrefs.weatherAlertsEnabled) {
            WeatherAlertHelper.notifyIfNeeded(applicationContext, bundle)
          }
        }
        } finally {
          isFetchingNow = false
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
      val eventClock = elapsedSec % 8f
      val nowEpochSec = System.currentTimeMillis() / 1000L
      val snap = snapshot
      val settings = wallpaperSettings
      val prefs = userPrefs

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
      lastRenderedIsNight = !isDaylight
      val daylightProgress = if (daylightDur > 0L) ((nowEpochSec - sunrise).toFloat() / daylightDur).coerceIn(0f, 1f) else 0.5f
      val nightDur = (86_400L - daylightDur).coerceAtLeast(3600L)
      val nightProgress = when {
        isDaylight -> 0f
        nowEpochSec >= sunset -> ((nowEpochSec - sunset).toFloat() / nightDur).coerceIn(0f, 1f)
        else -> ((nowEpochSec - (sunset - 86_400L)).toFloat() / nightDur).coerceIn(0f, 1f)
      }

      val condition = snap?.let { WmoCondition.fromCode(it.weatherCode) }
      val category = if (settings.liveWeatherEffects) condition?.category ?: WeatherCategory.CLEAR else WeatherCategory.CLEAR
      val isThunder = category == WeatherCategory.THUNDERSTORM
      val isOvercast = category in setOf(
        WeatherCategory.CLOUDY, WeatherCategory.FOG, WeatherCategory.DRIZZLE,
        WeatherCategory.RAIN, WeatherCategory.FREEZING_RAIN, WeatherCategory.SHOWER, WeatherCategory.THUNDERSTORM,
      )
      val isBrightDay = category == WeatherCategory.CLEAR || category == WeatherCategory.PARTLY_CLOUDY

      val parallaxShift = if (settings.subtleParallax) (xOffset - 0.5f) * w * 0.14f else 0f

      // 1. Living Atmospheric Gradient Sky
      val (topC, midC, botC) = paletteFor(phase, isOvercast, isThunder)
      bgPaint.shader = LinearGradient(
        0f, 0f, 0f, h,
        intArrayOf(topC, midC, botC),
        floatArrayOf(0f, 0.56f, 1f),
        Shader.TileMode.CLAMP,
      )
      canvas.drawRect(0f, 0f, w, h, bgPaint)

      // 2. Twinkling Starfield + Shooting Star
      val starBase = when (phase) {
        SolarPhase.NIGHT -> 0.88f
        SolarPhase.NAUTICAL_DAWN, SolarPhase.NAUTICAL_DUSK -> 0.58f
        SolarPhase.BLUE_HOUR_PM, SolarPhase.CIVIL_DAWN -> 0.28f
        else -> 0f
      } * if (isBrightDay) 1f else 0.22f

      if (starBase > 0.02f) {
        val starParallax = parallaxShift * 0.28f
        stars.forEach { s ->
          val tw = 0.45f + 0.55f * (0.5f + 0.5f * sin(elapsedSec * 1.4f + s.phase))
          val a = (starBase * tw * 255f).toInt().coerceIn(0, 255)
          starPaint.color = Color.argb(a, 245, 248, 255)
          val sx = wrapX(s.x * w - starParallax, w)
          canvas.drawCircle(sx, s.y * h, s.r, starPaint)
        }

        if (eventClock in 1.2f..2.1f && category == WeatherCategory.CLEAR) {
          val t = (eventClock - 1.2f) / 0.9f
          val hx = w * (0.16f + t * 0.65f)
          val hy = h * (0.10f + t * 0.24f)
          val tl = w * 0.16f
          val a = (sin(t * PI).toFloat() * 200f).toInt().coerceIn(0, 255)
          precipPaint.strokeWidth = 3.2f
          precipPaint.color = Color.argb(a, 255, 255, 255)
          canvas.drawLine(hx - tl, hy - tl * 0.36f, hx, hy, precipPaint)
          starPaint.color = Color.argb(a, 255, 255, 255)
          canvas.drawCircle(hx, hy, 4f, starPaint)
        }
      }

      // 3. Celestial Body: Rotating Sunbeams + Sun OR Moon with real phase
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

        if (isBrightDay) {
          val rayAlpha = if (category == WeatherCategory.CLEAR) 38 else 22
          val rayLen = w * 0.72f
          val rotDeg = (elapsedSec * 9f) % 360f
          canvas.save()
          canvas.rotate(rotDeg, sx, sy)
          glowPaint.shader = RadialGradient(
            sx, sy, rayLen,
            intArrayOf(Color.argb(rayAlpha, Color.red(sunColor), Color.green(sunColor), Color.blue(sunColor)), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
          )
          for (i in 0 until 10) {
            val a = (i * 36.0) * PI / 180.0
            val sp = 0.14
            rayPath.reset()
            rayPath.moveTo(sx, sy)
            rayPath.lineTo(sx + (cos(a - sp) * rayLen).toFloat(), sy + (sin(a - sp) * rayLen).toFloat())
            rayPath.lineTo(sx + (cos(a + sp) * rayLen).toFloat(), sy + (sin(a + sp) * rayLen).toFloat())
            rayPath.close()
            canvas.drawPath(rayPath, glowPaint)
          }
          canvas.restore()
        }

        val glowAlpha = if (isOvercast) 44 else 118
        val glowR = w * 0.56f * (1f + 0.04f * sin(elapsedSec * 1.1f))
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
          canvas.drawCircle(sx, sy, w * 0.056f, bodyPaint)
        }
      } else if (!isThunder) {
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

      // 4. Layered Volumetric Drifting Clouds
      if (category != WeatherCategory.CLEAR) {
        val cloudColor = when {
          isThunder -> Color.rgb(40, 53, 72)
          !isDaylight -> Color.rgb(51, 65, 85)
          category == WeatherCategory.PARTLY_CLOUDY -> Color.rgb(248, 250, 252)
          else -> Color.rgb(148, 163, 184)
        }
        val cAlpha = when (category) {
          WeatherCategory.PARTLY_CLOUDY -> 60
          WeatherCategory.THUNDERSTORM -> 132
          else -> 88
        }
        clouds.forEach { c ->
          val cx = (((c.baseX + elapsedSec * c.speed) % 1.45f) - 0.22f) * w - parallaxShift * 0.45f
          val cy = c.y * h
          val baseR = w * 0.14f * c.scale
          for (p in 0 until c.puffs) {
            val ox = (p - (c.puffs - 1) / 2f) * baseR * 0.85f
            val oy = -sin((p.toFloat() / (c.puffs - 1).coerceAtLeast(1)) * PI).toFloat() * baseR * 0.36f
            val pr = baseR * (0.85f + (p % 2) * 0.22f)
            glowPaint.shader = RadialGradient(
              cx + ox, cy + oy, pr,
              intArrayOf(
                Color.argb(cAlpha, Color.red(cloudColor), Color.green(cloudColor), Color.blue(cloudColor)),
                Color.TRANSPARENT,
              ),
              null,
              Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx + ox, cy + oy, pr, glowPaint)
          }
        }
      }

      // 5. Drifting Fog Bands
      if (category == WeatherCategory.FOG) {
        for (i in 0..3) {
          val bandY = h * (0.42f + i * 0.12f) + sin(elapsedSec * 0.5f + i * 1.4f) * 18f
          val bandX = (((elapsedSec * (0.015f + i * 0.005f) + i * 0.3f) % 1.4f) - 0.2f) * w
          val r = w * 0.65f
          glowPaint.shader = RadialGradient(
            bandX, bandY, r,
            intArrayOf(Color.argb(52, 226, 232, 240), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
          )
          canvas.drawCircle(bandX, bandY, r, glowPaint)
        }
      }

      // 6. Dual-depth Rain + Ripples OR Swaying Snow
      val isRain = category in setOf(
        WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.FREEZING_RAIN,
        WeatherCategory.SHOWER, WeatherCategory.THUNDERSTORM,
      )
      if (isRain) {
        val activeCount = when (category) {
          WeatherCategory.DRIZZLE -> 26
          WeatherCategory.THUNDERSTORM -> drops.size
          else -> 48
        }
        val slant = if (isThunder) 38f else 20f
        for (i in 0 until activeCount) {
          val d = drops[i]
          val prog = (d.yOff + elapsedSec * d.speed * 0.72f) % 1f
          val x = wrapX(d.x * w - prog * slant * 2.2f, w)
          val y = prog * h
          precipPaint.strokeWidth = if (d.isNear) 3.4f else 1.8f
          precipPaint.color = Color.argb(if (d.isNear) 112 else 58, 186, 230, 253)
          canvas.drawLine(x, y, x - slant * 0.42f, y + d.len, precipPaint)
        }

        ripples.forEach { (rxFrac, ryFrac, phaseOff) ->
          val p = (elapsedSec * 0.85f + phaseOff) % 1f
          ripplePaint.color = Color.argb(((1f - p) * 60f).toInt(), 224, 242, 254)
          canvas.drawCircle(rxFrac * w, ryFrac * h, 8f + p * 26f, ripplePaint)
        }
      } else if (category == WeatherCategory.SNOW) {
        drops.forEach { d ->
          val prog = (d.yOff + elapsedSec * d.speed * 0.16f) % 1f
          val sway = sin(prog * 2 * PI + d.x * 12).toFloat() * (if (d.isNear) 24f else 12f)
          bodyPaint.color = Color.argb(if (d.isNear) 165 else 92, 255, 255, 255)
          canvas.drawCircle(d.x * w + sway, prog * h, if (d.isNear) 5.5f else 2.8f, bodyPaint)
        }
      }

      // 7. Thunderstorm Lightning Flash & Forked Bolt
      if (isThunder) {
        val flashA = when {
          eventClock in 2.40f..2.52f -> 0.85f
          eventClock in 2.58f..2.67f -> 0.55f
          eventClock in 6.10f..6.20f -> 0.72f
          else -> 0f
        }
        if (flashA > 0f) {
          canvas.drawColor(Color.argb((flashA * 60f).toInt(), 224, 242, 254))
          val startX = w * (if (eventClock < 4f) 0.64f else 0.28f)
          boltPath.reset()
          boltPath.moveTo(startX, h * 0.08f)
          boltPath.lineTo(startX - w * 0.06f, h * 0.19f)
          boltPath.lineTo(startX + w * 0.03f, h * 0.24f)
          boltPath.lineTo(startX - w * 0.08f, h * 0.38f)
          boltPath.lineTo(startX - w * 0.02f, h * 0.45f)
          boltPath.lineTo(startX - w * 0.09f, h * 0.56f)

          branchPath.reset()
          branchPath.moveTo(startX + w * 0.03f, h * 0.24f)
          branchPath.lineTo(startX + w * 0.11f, h * 0.34f)
          branchPath.lineTo(startX + w * 0.09f, h * 0.42f)

          boltPaint.strokeWidth = 14f
          boltPaint.color = Color.argb((flashA * 140f).toInt(), 147, 197, 253)
          canvas.drawPath(boltPath, boltPaint)
          boltPaint.strokeWidth = 8f
          canvas.drawPath(branchPath, boltPaint)

          boltPaint.strokeWidth = 4.2f
          boltPaint.color = Color.argb((flashA * 255f).toInt(), 255, 255, 255)
          canvas.drawPath(boltPath, boltPaint)
          boltPaint.strokeWidth = 2.4f
          canvas.drawPath(branchPath, boltPaint)
        }
      }

      // 8. Layered Horizon Mountain Ridges
      if (settings.showHorizonRidges) {
        drawRidge(canvas, ridgeFarPath, w, h, baseY = 0.74f, amp = 0.055f, shift = parallaxShift * 0.25f, seed = 0.2f, color = Color.argb(70, 9, 18, 38))
        drawRidge(canvas, ridgeMidPath, w, h, baseY = 0.80f, amp = 0.048f, shift = parallaxShift * 0.55f, seed = 1.9f, color = Color.argb(120, 7, 14, 30))
        drawRidge(canvas, ridgeNearPath, w, h, baseY = 0.865f, amp = 0.038f, shift = parallaxShift * 0.9f, seed = 3.7f, color = Color.argb(185, 5, 10, 22))
      }

      // 9. Rich Frosted-Glass Live Forecast Card
      if (settings.showWeatherOverlay || settings.showPhaseLocation) {
        drawForecastCard(
          canvas = canvas,
          w = w,
          h = h,
          snap = snap,
          phase = phase,
          isDaylight = isDaylight,
          daylightProgress = daylightProgress,
          nightProgress = nightProgress,
          sunrise = sunrise,
          sunset = sunset,
          utcOffset = utcOffset,
          nowEpochSec = nowEpochSec,
          condition = condition,
          settings = settings,
          prefs = prefs,
        )
      }
    }

    private fun drawForecastCard(
      canvas: Canvas,
      w: Float,
      h: Float,
      snap: WallpaperSnapshot?,
      phase: SolarPhase,
      isDaylight: Boolean,
      daylightProgress: Float,
      nightProgress: Float,
      sunrise: Long,
      sunset: Long,
      utcOffset: Int,
      nowEpochSec: Long,
      condition: WmoCondition?,
      settings: WallpaperSettings,
      prefs: UserPreferences,
    ) {
      val padX = w * 0.055f
      val cardLeft = padX
      val cardRight = w - padX
      val cardW = cardRight - cardLeft
      val innerPad = w * 0.048f

      val showHourly = settings.showHourlyStrip && snap != null && snap.hourlyPreview.isNotEmpty()
      val showSolar = settings.showSolarBar
      val showFull = settings.showWeatherOverlay && snap != null

      // Compute card height dynamically so spacing is always balanced
      val cardH = when {
        showFull && showHourly && showSolar -> w * 0.62f
        showFull && (showHourly || showSolar) -> w * 0.44f
        showFull -> w * 0.28f
        else -> w * 0.16f
      }
      val cardTop = (h - cardH) / 2f
      val cardBottom = cardTop + cardH
      val corner = w * 0.056f

      // Translucent frosted glass background & hairline border
      cardFillPaint.color = Color.argb(122, 8, 17, 36)
      canvas.drawRoundRect(cardLeft, cardTop, cardRight, cardBottom, corner, corner, cardFillPaint)
      val showRefreshPulse = isFetchingNow || System.currentTimeMillis() < updatedBadgeUntilMs
      cardBorderPaint.color = when {
        isFetchingNow -> Color.argb(160, 255, 200, 87)
        System.currentTimeMillis() < updatedBadgeUntilMs -> Color.argb(145, 52, 211, 153)
        else -> Color.argb(54, 255, 255, 255)
      }
      canvas.drawRoundRect(cardLeft, cardTop, cardRight, cardBottom, corner, corner, cardBorderPaint)

      // Brief status pill above the card during double-tap refresh
      if (showRefreshPulse) {
        val statusText = if (isFetchingNow) "REFRESHING…" else "UPDATED"
        val statusColor = if (isFetchingNow) Color.rgb(255, 200, 87) else Color.rgb(52, 211, 153)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = monoTypeface
        textPaint.textSize = w * 0.023f
        textPaint.color = statusColor
        canvas.drawText(statusText, w / 2f, cardTop - w * 0.026f, textPaint)
      }

      if (snap == null) {
        // Live fallback before first weather fetch completes
        val cy = (cardTop + cardBottom) / 2f
        val clockStr = SolarEngine.formatClockTime(nowEpochSec, utcOffset, prefs.use24HourTime)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = displayTypeface
        textPaint.textSize = w * 0.058f
        textPaint.color = Color.argb(235, 248, 250, 252)
        canvas.drawText("$clockStr  •  ${phase.label}", w / 2f, cy - w * 0.008f, textPaint)
        textPaint.typeface = monoTypeface
        textPaint.textSize = w * 0.025f
        textPaint.color = Color.argb(170, 203, 213, 225)
        canvas.drawText("SYNCING LIVE FORECAST…", w / 2f, cy + w * 0.036f, textPaint)
        return
      }

      // Compact place/phase-only mode
      if (!showFull) {
        val cy = (cardTop + cardBottom) / 2f
        val clockStr = SolarEngine.formatClockTime(nowEpochSec, utcOffset, prefs.use24HourTime)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = monoTypeface
        textPaint.textSize = w * 0.030f
        textPaint.color = Color.argb(235, 248, 250, 252)
        canvas.drawText(
          "${snap.placeName.uppercase(Locale.US)}  •  ${phase.label.uppercase(Locale.US)}  •  $clockStr",
          w / 2f,
          cy + w * 0.011f,
          textPaint,
        )
        return
      }

      var cursorY = cardTop + innerPad

      // Row 1: Big temperature & condition (left) + Location, Phase & live clock (right)
      val tempStr = SolarEngine.formatTemp(snap.temperatureC, prefs.temperatureUnit)
      val condLabel = condition?.label ?: "Clear"

      textPaint.textAlign = Paint.Align.LEFT
      textPaint.typeface = displayTypeface
      textPaint.textSize = w * 0.118f
      textPaint.color = Color.argb(248, 248, 250, 252)
      canvas.drawText(tempStr, cardLeft + innerPad, cursorY + w * 0.095f, textPaint)
      val tempTextW = textPaint.measureText(tempStr)

      // Condition + H/L beside temperature
      val metaX = cardLeft + innerPad + tempTextW + w * 0.028f
      textPaint.typeface = bodyTypeface
      textPaint.textSize = w * 0.036f
      textPaint.color = Color.argb(240, 248, 250, 252)
      canvas.drawText(condLabel, metaX, cursorY + w * 0.044f, textPaint)

      val hiLoParts = buildList {
        if (snap.tempMaxC != null && snap.tempMinC != null) {
          add("H ${SolarEngine.formatTemp(snap.tempMaxC, prefs.temperatureUnit)}  L ${SolarEngine.formatTemp(snap.tempMinC, prefs.temperatureUnit)}")
        }
        snap.apparentTempC?.let {
          add("Feels ${SolarEngine.formatTemp(it, prefs.temperatureUnit)}")
        }
      }.joinToString("  •  ")
      if (hiLoParts.isNotEmpty()) {
        textPaint.typeface = monoTypeface
        textPaint.textSize = w * 0.023f
        textPaint.color = Color.argb(185, 203, 213, 225)
        canvas.drawText(hiLoParts, metaX, cursorY + w * 0.082f, textPaint)
      }

      // Right-aligned live place + phase + clock
      if (settings.showPhaseLocation) {
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.typeface = bodyTypeface
        textPaint.textSize = w * 0.033f
        textPaint.color = Color.argb(242, 248, 250, 252)
        val displayName = if (snap.placeName.length > 14) snap.placeName.take(13) + "…" else snap.placeName
        canvas.drawText(displayName, cardRight - innerPad, cursorY + w * 0.042f, textPaint)

        textPaint.typeface = monoTypeface
        textPaint.textSize = w * 0.022f
        textPaint.color = if (isDaylight) Color.rgb(255, 200, 87) else Color.rgb(125, 211, 252)
        canvas.drawText(phase.label.uppercase(Locale.US), cardRight - innerPad, cursorY + w * 0.078f, textPaint)
      }

      cursorY += w * 0.128f

      // Subtle atmospheric metrics row (Humidity, Wind, Rain)
      val metricLine = buildList {
        snap.humidityPercent?.let { add("HUM $it%") }
        snap.windSpeedKmh?.let { add("WIND ${SolarEngine.formatWind(it, prefs.windUnit)}") }
        snap.precipProbability?.let { add("RAIN $it%") }
      }.joinToString("   •   ")
      if (metricLine.isNotEmpty()) {
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.typeface = monoTypeface
        textPaint.textSize = w * 0.024f
        textPaint.color = Color.argb(190, 226, 232, 240)
        canvas.drawText(metricLine, cardLeft + innerPad, cursorY + w * 0.016f, textPaint)
        cursorY += w * 0.046f
      }

      // Daylight / Nighttime progress bar
      if (showSolar) {
        dividerPaint.color = Color.argb(38, 255, 255, 255)
        canvas.drawLine(cardLeft + innerPad, cursorY, cardRight - innerPad, cursorY, dividerPaint)
        cursorY += w * 0.032f

        val srText = "↑ ${SolarEngine.formatClockTime(sunrise, utcOffset, prefs.use24HourTime)}"
        val ssText = "↓ ${SolarEngine.formatClockTime(sunset, utcOffset, prefs.use24HourTime)}"
        textPaint.typeface = monoTypeface
        textPaint.textSize = w * 0.024f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.rgb(255, 190, 92)
        canvas.drawText(srText, cardLeft + innerPad, cursorY + w * 0.014f, textPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.rgb(167, 139, 250)
        canvas.drawText(ssText, cardRight - innerPad, cursorY + w * 0.014f, textPaint)

        val barLeft = cardLeft + innerPad + w * 0.165f
        val barRight = cardRight - innerPad - w * 0.165f
        val barY = cursorY + w * 0.006f
        val barH = w * 0.012f
        val prog = (if (isDaylight) daylightProgress else nightProgress).coerceIn(0f, 1f)

        // Track
        bodyPaint.color = Color.argb(65, 255, 255, 255)
        canvas.drawRoundRect(barLeft, barY - barH / 2f, barRight, barY + barH / 2f, barH / 2f, barH / 2f, bodyPaint)
        // Filled progress
        val fillRight = barLeft + (barRight - barLeft) * prog
        bgPaint.shader = LinearGradient(
          barLeft, barY, barRight, barY,
          if (isDaylight) intArrayOf(Color.rgb(255, 155, 66), Color.rgb(255, 200, 87))
          else intArrayOf(Color.rgb(167, 139, 250), Color.rgb(125, 211, 252)),
          null,
          Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(barLeft, barY - barH / 2f, fillRight.coerceAtLeast(barLeft + barH), barY + barH / 2f, barH / 2f, barH / 2f, bgPaint)
        // Glowing indicator dot
        bodyPaint.color = if (isDaylight) Color.rgb(255, 224, 130) else Color.rgb(226, 232, 240)
        canvas.drawCircle(fillRight, barY, w * 0.013f, bodyPaint)

        cursorY += w * 0.056f
      }

      // 5-Hour Mini Forecast Strip
      if (showHourly) {
        dividerPaint.color = Color.argb(38, 255, 255, 255)
        canvas.drawLine(cardLeft + innerPad, cursorY, cardRight - innerPad, cursorY, dividerPaint)
        cursorY += w * 0.036f

        val items = snap.hourlyPreview.take(5)
        val slotW = (cardW - innerPad * 2f) / items.size.coerceAtLeast(1)
        items.forEachIndexed { idx, item ->
          val cx = cardLeft + innerPad + slotW * (idx + 0.5f)
          val itemCond = WmoCondition.fromCode(item.weatherCode)

          // Hour label
          textPaint.textAlign = Paint.Align.CENTER
          textPaint.typeface = monoTypeface
          textPaint.textSize = w * 0.023f
          textPaint.color = if (idx == 0) Color.rgb(255, 200, 87) else Color.argb(180, 203, 213, 225)
          val hrLabel = if (idx == 0) "NOW" else SolarEngine.formatHourLabel(item.timeEpochSec, utcOffset, prefs.use24HourTime)
          canvas.drawText(hrLabel, cx, cursorY + w * 0.010f, textPaint)

          // Vector mini weather icon
          drawMiniWeatherIcon(canvas, itemCond.category, item.isDay, cx, cursorY + w * 0.068f, w * 0.024f)

          // Hour temperature
          textPaint.typeface = bodyTypeface
          textPaint.textSize = w * 0.032f
          textPaint.color = Color.argb(242, 248, 250, 252)
          canvas.drawText(SolarEngine.formatTemp(item.temperatureC, prefs.temperatureUnit), cx, cursorY + w * 0.130f, textPaint)

          // Rain % dot
          textPaint.typeface = monoTypeface
          textPaint.textSize = w * 0.020f
          textPaint.color = if (item.precipProbability > 15) Color.rgb(96, 165, 250) else Color.argb(120, 148, 163, 184)
          canvas.drawText(if (item.precipProbability > 5) "${item.precipProbability}%" else "—", cx, cursorY + w * 0.164f, textPaint)
        }
      }
    }

    private fun drawMiniWeatherIcon(
      canvas: Canvas,
      category: WeatherCategory,
      isDay: Boolean,
      cx: Float,
      cy: Float,
      r: Float,
    ) {
      when (category) {
        WeatherCategory.CLEAR -> {
          if (isDay) {
            miniIconPaint.style = Paint.Style.FILL
            miniIconPaint.color = Color.rgb(255, 200, 87)
            canvas.drawCircle(cx, cy, r * 0.72f, miniIconPaint)
            miniIconPaint.style = Paint.Style.STROKE
            miniIconPaint.strokeWidth = 2.4f
            for (i in 0 until 8) {
              val a = i * (PI / 4.0)
              canvas.drawLine(
                cx + (cos(a) * r * 1.02f).toFloat(),
                cy + (sin(a) * r * 1.02f).toFloat(),
                cx + (cos(a) * r * 1.32f).toFloat(),
                cy + (sin(a) * r * 1.32f).toFloat(),
                miniIconPaint,
              )
            }
          } else {
            miniIconPaint.style = Paint.Style.FILL
            miniIconPaint.color = Color.rgb(226, 232, 240)
            canvas.drawCircle(cx, cy, r * 0.85f, miniIconPaint)
            miniIconPaint.color = Color.rgb(12, 22, 42)
            canvas.drawCircle(cx + r * 0.36f, cy - r * 0.24f, r * 0.70f, miniIconPaint)
          }
        }
        WeatherCategory.PARTLY_CLOUDY -> {
          if (isDay) {
            miniIconPaint.style = Paint.Style.FILL
            miniIconPaint.color = Color.rgb(255, 200, 87)
            canvas.drawCircle(cx - r * 0.38f, cy - r * 0.30f, r * 0.56f, miniIconPaint)
          }
          drawCloudGlyph(canvas, cx + r * 0.1f, cy + r * 0.2f, r * 0.9f, Color.rgb(241, 245, 249))
        }
        WeatherCategory.CLOUDY, WeatherCategory.FOG -> {
          drawCloudGlyph(canvas, cx, cy + r * 0.08f, r, Color.rgb(203, 213, 225))
        }
        WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.SHOWER -> {
          drawCloudGlyph(canvas, cx, cy - r * 0.22f, r * 0.9f, Color.rgb(203, 213, 225))
          miniIconPaint.style = Paint.Style.STROKE
          miniIconPaint.strokeWidth = 2.6f
          miniIconPaint.color = Color.rgb(96, 165, 250)
          canvas.drawLine(cx - r * 0.4f, cy + r * 0.52f, cx - r * 0.58f, cy + r * 0.96f, miniIconPaint)
          canvas.drawLine(cx + r * 0.08f, cy + r * 0.52f, cx - r * 0.10f, cy + r * 0.96f, miniIconPaint)
          canvas.drawLine(cx + r * 0.52f, cy + r * 0.52f, cx + r * 0.34f, cy + r * 0.96f, miniIconPaint)
        }
        WeatherCategory.SNOW, WeatherCategory.FREEZING_RAIN -> {
          drawCloudGlyph(canvas, cx, cy - r * 0.22f, r * 0.9f, Color.rgb(226, 232, 240))
          miniIconPaint.style = Paint.Style.FILL
          miniIconPaint.color = Color.rgb(125, 211, 252)
          canvas.drawCircle(cx - r * 0.42f, cy + r * 0.72f, r * 0.16f, miniIconPaint)
          canvas.drawCircle(cx, cy + r * 0.92f, r * 0.16f, miniIconPaint)
          canvas.drawCircle(cx + r * 0.42f, cy + r * 0.72f, r * 0.16f, miniIconPaint)
        }
        WeatherCategory.THUNDERSTORM -> {
          drawCloudGlyph(canvas, cx, cy - r * 0.26f, r * 0.92f, Color.rgb(148, 163, 184))
          iconBoltPath.reset()
          iconBoltPath.moveTo(cx + r * 0.1f, cy + r * 0.22f)
          iconBoltPath.lineTo(cx - r * 0.28f, cy + r * 0.68f)
          iconBoltPath.lineTo(cx + r * 0.04f, cy + r * 0.68f)
          iconBoltPath.lineTo(cx - r * 0.16f, cy + r * 1.15f)
          miniIconPaint.style = Paint.Style.STROKE
          miniIconPaint.strokeWidth = 3.0f
          miniIconPaint.color = Color.rgb(255, 200, 87)
          canvas.drawPath(iconBoltPath, miniIconPaint)
        }
      }
    }

    private fun drawCloudGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
      miniIconPaint.style = Paint.Style.FILL
      miniIconPaint.color = color
      canvas.drawCircle(cx - r * 0.42f, cy + r * 0.16f, r * 0.42f, miniIconPaint)
      canvas.drawCircle(cx, cy - r * 0.10f, r * 0.52f, miniIconPaint)
      canvas.drawCircle(cx + r * 0.44f, cy + r * 0.18f, r * 0.38f, miniIconPaint)
      canvas.drawRoundRect(cx - r * 0.80f, cy + r * 0.12f, cx + r * 0.78f, cy + r * 0.56f, r * 0.22f, r * 0.22f, miniIconPaint)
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

    private fun paletteFor(phase: SolarPhase, overcast: Boolean, stormy: Boolean): Triple<Int, Int, Int> {
      if (stormy) {
        return Triple(Color.rgb(10, 16, 29), Color.rgb(26, 37, 56), Color.rgb(45, 60, 82))
      }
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
