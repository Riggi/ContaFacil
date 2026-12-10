package com.upiicsa.contafacil.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.upiicsa.contafacil.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

sealed interface LocationCaptureResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val displayLabel: String
    ) : LocationCaptureResult

    data object PermissionMissing : LocationCaptureResult
    data object ProviderDisabled : LocationCaptureResult
    data class Error(val message: String) : LocationCaptureResult
}

interface LocationProvider {
    suspend fun captureCurrentLocation(): LocationCaptureResult
}

/**
 * Proveedor de geolocalización basado en [LocationManager] nativo de Android.
 * Opera con permisos verificados en tiempo de ejecución, soporta modo offline
 * (coordenadas directas cuando Geocoder no tiene red) y nunca bloquea el hilo principal.
 */
class AndroidLocationProvider(
    private val context: Context
) : LocationProvider {

    private val appContext = context.applicationContext

    override suspend fun captureCurrentLocation(): LocationCaptureResult {
        if (!hasLocationPermission()) {
            AppLog.w("GPS", "Permiso de ubicación no concedido -> PermissionMissing")
            return LocationCaptureResult.PermissionMissing
        }

        val locationManager = appContext.getSystemService(LocationManager::class.java)
            ?: return LocationCaptureResult.Error("Servicio de ubicación no disponible.")

        val enabledProviders = resolveEnabledProviders(locationManager)
        if (enabledProviders.isEmpty()) {
            AppLog.w("GPS", "Proveedores de ubicación desactivados en el dispositivo")
            return LocationCaptureResult.ProviderDisabled
        }

        val freshLocation = requestLocationWithFallback(locationManager, enabledProviders)
            ?: getBestLastKnownLocation(locationManager, enabledProviders)
            ?: return LocationCaptureResult.Error(
                "No se pudo obtener una señal GPS. Verifica la cobertura e intenta de nuevo."
            )

        val label = formatLocationLabel(
            latitude = freshLocation.latitude,
            longitude = freshLocation.longitude
        )
        AppLog.i("GPS", "Coordenadas capturadas (provider=${freshLocation.provider}): $label")

        return LocationCaptureResult.Success(
            latitude = freshLocation.latitude,
            longitude = freshLocation.longitude,
            displayLabel = label
        )
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun resolveEnabledProviders(locationManager: LocationManager): List<String> {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }

        return candidates.filter { provider ->
            runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false)
        }
    }

    private suspend fun requestLocationWithFallback(
        locationManager: LocationManager,
        providers: List<String>
    ): Location? {
        for (provider in providers) {
            val result = withTimeoutOrNull(PROVIDER_TIMEOUT_MILLIS) {
                requestSingleFix(locationManager, provider)
            }
            if (result != null) return result
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleFix(
        locationManager: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { continuation ->
        val cancellationSignal = CancellationSignal()
        continuation.invokeOnCancellation { cancellationSignal.cancel() }

        try {
            LocationManagerCompat.getCurrentLocation(
                locationManager,
                provider,
                cancellationSignal,
                ContextCompat.getMainExecutor(appContext)
            ) { location ->
                if (continuation.isActive) {
                    continuation.resume(location)
                }
            }
        } catch (_: SecurityException) {
            if (continuation.isActive) {
                continuation.resume(null)
            }
        } catch (_: Exception) {
            if (continuation.isActive) {
                continuation.resume(null)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(
        locationManager: LocationManager,
        providers: List<String>
    ): Location? {
        val allProviders = (providers + LocationManager.PASSIVE_PROVIDER).distinct()
        return allProviders
            .mapNotNull { provider ->
                runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
            }
            .maxByOrNull { it.time }
    }

    private suspend fun formatLocationLabel(
        latitude: Double,
        longitude: Double
    ): String {
        val coords = String.format(Locale.US, "%.4f, %.4f", latitude, longitude)
        val city = resolveCityOfflineSafe(latitude, longitude)
        return if (!city.isNullOrBlank()) {
            "$city ($coords)"
        } else {
            coords
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveCityOfflineSafe(
        latitude: Double,
        longitude: Double
    ): String? = withTimeoutOrNull(GEOCODER_TIMEOUT_MILLIS) {
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext null
            runCatching {
                val geocoder = Geocoder(appContext, Locale.forLanguageTag("es-MX"))
                val address = geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                listOfNotNull(
                    address?.locality?.takeIf { it.isNotBlank() },
                    address?.adminArea?.takeIf { it.isNotBlank() }
                ).distinct().joinToString(", ").takeIf { it.isNotBlank() }
            }.getOrNull()
        }
    }

    companion object {
        private const val PROVIDER_TIMEOUT_MILLIS = 3_000L
        private const val GEOCODER_TIMEOUT_MILLIS = 2_000L
    }
}
