package com.example.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.domain.model.GpsPermissionStatus
import com.example.domain.model.GpsTelemetry
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

class GpsLocationTracker(private val context: Context) {

  private val fusedClient: FusedLocationProviderClient =
    LocationServices.getFusedLocationProviderClient(context)

  fun checkPermissionStatus(): GpsPermissionStatus {
    val fine = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return when {
      fine -> GpsPermissionStatus.GRANTED_PRECISE
      coarse -> GpsPermissionStatus.GRANTED_APPROXIMATE
      else -> GpsPermissionStatus.DENIED
    }
  }

  fun isLocationEnabled(): Boolean {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        manager.isLocationEnabled
      } else {
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
          manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
      }
    } catch (_: Exception) {
      false
    }
  }

  @SuppressLint("MissingPermission")
  suspend fun getAccurateLocation(highAccuracy: Boolean = true): GpsTelemetry? {
    val permission = checkPermissionStatus()
    if (permission == GpsPermissionStatus.DENIED) return null
    if (!isLocationEnabled()) return null

    val isPrecise = permission == GpsPermissionStatus.GRANTED_PRECISE
    val priority = if (highAccuracy && isPrecise) {
      Priority.PRIORITY_HIGH_ACCURACY
    } else {
      Priority.PRIORITY_BALANCED_POWER_ACCURACY
    }

    val request = CurrentLocationRequest.Builder()
      .setPriority(priority)
      .setGranularity(
        if (isPrecise) Granularity.GRANULARITY_FINE else Granularity.GRANULARITY_COARSE
      )
      .setDurationMillis(8_000L)
      .setMaxUpdateAgeMillis(60_000L)
      .build()

    val freshLocation: Location? = withTimeoutOrNull(9_000L) {
      suspendCancellableCoroutine { cont ->
        val cts = CancellationTokenSource()
        cont.invokeOnCancellation { cts.cancel() }
        fusedClient.getCurrentLocation(request, cts.token)
          .addOnSuccessListener { loc ->
            if (cont.isActive) cont.resume(loc)
          }
          .addOnFailureListener {
            if (cont.isActive) cont.resume(null)
          }
      }
    }

    val resolvedLocation = freshLocation ?: suspendCancellableCoroutine<Location?> { cont ->
      fusedClient.lastLocation
        .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
    } ?: return null

    return buildTelemetry(resolvedLocation, isPrecise)
  }

  @SuppressLint("MissingPermission")
  fun observeLocationUpdates(highAccuracy: Boolean = true): Flow<GpsTelemetry> = callbackFlow {
    val permission = checkPermissionStatus()
    if (permission == GpsPermissionStatus.DENIED || !isLocationEnabled()) {
      close()
      return@callbackFlow
    }
    val isPrecise = permission == GpsPermissionStatus.GRANTED_PRECISE
    val request = LocationRequest.Builder(
      if (highAccuracy && isPrecise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY,
      60_000L,
    )
      .setMinUpdateIntervalMillis(20_000L)
      .setMinUpdateDistanceMeters(150f)
      .build()

    val callback = object : LocationCallback() {
      override fun onLocationResult(result: LocationResult) {
        val loc = result.lastLocation ?: return
        trySend(
          GpsTelemetry(
            latitude = loc.latitude,
            longitude = loc.longitude,
            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
            altitudeMeters = if (loc.hasAltitude()) loc.altitude else null,
            provider = (loc.provider ?: "fused").replaceFirstChar { it.uppercase() },
            fixTimeMillis = if (loc.time > 0L) loc.time else System.currentTimeMillis(),
            placeName = formatCoordsShort(loc.latitude, loc.longitude),
            isPrecise = isPrecise,
          )
        )
      }
    }

    try {
      fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
    } catch (_: SecurityException) {
      close()
      return@callbackFlow
    }

    awaitClose {
      fusedClient.removeLocationUpdates(callback)
    }
  }

  suspend fun buildTelemetry(location: Location, isPrecise: Boolean): GpsTelemetry {
    val geo = reverseGeocode(location.latitude, location.longitude)
    val providerLabel = when (location.provider?.lowercase(Locale.US)) {
      "gps" -> "GPS Satellite"
      "fused" -> if (isPrecise) "Fused GPS" else "Fused Network"
      "network" -> "Network"
      else -> (location.provider ?: "Fused").replaceFirstChar { it.uppercase() }
    }
    return GpsTelemetry(
      latitude = location.latitude,
      longitude = location.longitude,
      accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
      altitudeMeters = if (location.hasAltitude()) location.altitude else null,
      provider = providerLabel,
      fixTimeMillis = if (location.time > 0L) location.time else System.currentTimeMillis(),
      placeName = geo.first,
      regionName = geo.second,
      countryName = geo.third,
      isPrecise = isPrecise,
    )
  }

  suspend fun reverseGeocode(latitude: Double, longitude: Double): Triple<String, String, String> =
    withContext(Dispatchers.IO) {
      if (!Geocoder.isPresent()) {
        return@withContext Triple(formatCoordsShort(latitude, longitude), "", "")
      }
      try {
        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses: List<Address>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          withTimeoutOrNull(3_500L) {
            suspendCancellableCoroutine { cont ->
              geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                  if (cont.isActive) cont.resume(addresses)
                }

                override fun onError(errorMessage: String?) {
                  if (cont.isActive) cont.resume(null)
                }
              })
            }
          }
        } else {
          @Suppress("DEPRECATION")
          geocoder.getFromLocation(latitude, longitude, 1)
        }
        val first = addresses?.firstOrNull()
        val city = first?.locality
          ?: first?.subAdminArea
          ?: first?.subLocality
          ?: first?.featureName?.takeIf { !it.matches(Regex("^\\d+$")) }
          ?: formatCoordsShort(latitude, longitude)
        val region = first?.adminArea.orEmpty()
        val country = first?.countryName.orEmpty()
        Triple(city, region, country)
      } catch (_: Exception) {
        Triple(formatCoordsShort(latitude, longitude), "", "")
      }
    }

  companion object {
    fun formatCoordsShort(lat: Double, lon: Double): String {
      val latDir = if (lat >= 0) "N" else "S"
      val lonDir = if (lon >= 0) "E" else "W"
      return String.format(Locale.US, "%.2f°%s, %.2f°%s", kotlin.math.abs(lat), latDir, kotlin.math.abs(lon), lonDir)
    }

    fun formatDms(coord: Double, isLat: Boolean): String {
      val dir = if (isLat) {
        if (coord >= 0) "N" else "S"
      } else {
        if (coord >= 0) "E" else "W"
      }
      val abs = kotlin.math.abs(coord)
      val deg = abs.toInt()
      val minFull = (abs - deg) * 60.0
      val min = minFull.toInt()
      val sec = (minFull - min) * 60.0
      return String.format(Locale.US, "%d° %02d' %04.1f\" %s", deg, min, sec, dir)
    }
  }
}
