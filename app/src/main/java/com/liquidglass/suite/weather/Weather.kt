package com.liquidglass.suite.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** What the sky looks like, from the WMO weather code. */
enum class Sky(val label: String) {
    Clear("Clear"),
    PartlyCloudy("Partly Cloudy"),
    Cloudy("Cloudy"),
    Fog("Fog"),
    Drizzle("Drizzle"),
    Rain("Rain"),
    Snow("Snow"),
    Storm("Thunderstorm"),
}

data class WeatherSnapshot(
    val temperatureC: Double,
    val code: Int,
    val isDay: Boolean,
    val highC: Double,
    val lowC: Double,
    val city: String,
    val latitude: Double,
    val longitude: Double,
    val fetchedAt: Long,
) {
    val sky: Sky get() = WeatherCodes.sky(code)
}

/** WMO codes as used by Open-Meteo. Pure, unit tested. */
object WeatherCodes {
    fun sky(code: Int): Sky = when (code) {
        0 -> Sky.Clear
        1, 2 -> Sky.PartlyCloudy
        3 -> Sky.Cloudy
        45, 48 -> Sky.Fog
        51, 53, 55, 56, 57 -> Sky.Drizzle
        61, 63, 65, 66, 67, 80, 81, 82 -> Sky.Rain
        71, 73, 75, 77, 85, 86 -> Sky.Snow
        95, 96, 99 -> Sky.Storm
        else -> Sky.Cloudy
    }

    /** "27°", in Celsius or Fahrenheit. */
    fun degrees(celsius: Double, fahrenheit: Boolean): String {
        val value = if (fahrenheit) celsius * 9.0 / 5.0 + 32.0 else celsius
        return "${value.roundToInt()}\u00b0"
    }
}

/** Open-Meteo request and response. Pure, unit tested. */
object WeatherParser {

    fun url(latitude: Double, longitude: Double): String = String.format(
        Locale.US,
        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
            "&current=temperature_2m,weather_code,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=1",
        latitude,
        longitude,
    )

    fun parse(body: String, city: String, latitude: Double, longitude: Double, now: Long): WeatherSnapshot? =
        runCatching {
            val json = JSONObject(body)
            val current = json.getJSONObject("current")
            val daily = json.optJSONObject("daily")
            val temperature = current.getDouble("temperature_2m")
            val high = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, temperature) ?: temperature
            val low = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, temperature) ?: temperature
            WeatherSnapshot(
                temperatureC = temperature,
                code = current.optInt("weather_code", 3),
                isDay = current.optInt("is_day", 1) == 1,
                highC = if (high.isNaN()) temperature else high,
                lowC = if (low.isNaN()) temperature else low,
                city = city,
                latitude = latitude,
                longitude = longitude,
                fetchedAt = now,
            )
        }.getOrNull()

    fun toJson(s: WeatherSnapshot): String = JSONObject()
        .put("t", s.temperatureC)
        .put("c", s.code)
        .put("d", s.isDay)
        .put("h", s.highC)
        .put("l", s.lowC)
        .put("city", s.city)
        .put("lat", s.latitude)
        .put("lon", s.longitude)
        .put("at", s.fetchedAt)
        .toString()

    fun fromJson(raw: String?): WeatherSnapshot? {
        raw ?: return null
        return runCatching {
            val o = JSONObject(raw)
            WeatherSnapshot(
                temperatureC = o.getDouble("t"),
                code = o.getInt("c"),
                isDay = o.optBoolean("d", true),
                highC = o.getDouble("h"),
                lowC = o.getDouble("l"),
                city = o.optString("city"),
                latitude = o.getDouble("lat"),
                longitude = o.getDouble("lon"),
                fetchedAt = o.getLong("at"),
            )
        }.getOrNull()
    }
}

/**
 * Current weather for the lock screen, from the free Open-Meteo service (no
 * account, no key). Only the rounded coarse location is sent. Results are
 * cached for half an hour, and the last location is kept so sunrise and
 * sunset still work offline.
 */
object WeatherRepo {

    private const val FILE = "weather"
    private const val MAX_AGE_MS = 30 * 60_000L

    private var prefs: SharedPreferences? = null
    private val mutex = Mutex()

    private val _state = MutableStateFlow<WeatherSnapshot?>(null)
    val state: StateFlow<WeatherSnapshot?> = _state.asStateFlow()

    /** Last known coarse location (latitude, longitude), or null. */
    private val _place = MutableStateFlow<Pair<Double, Double>?>(null)
    val place: StateFlow<Pair<Double, Double>?> = _place.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        _state.value = WeatherParser.fromJson(store.getString("snapshot", null))
        if (store.contains("lat")) {
            _place.value = store.getFloat("lat", 0f).toDouble() to store.getFloat("lon", 0f).toDouble()
        }
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Updates location and weather if they are older than half an hour (or [force]). */
    suspend fun refresh(context: Context, force: Boolean = false, wantWeather: Boolean = true) {
        val app = context.applicationContext
        init(app)
        if (!hasLocationPermission(app)) return
        mutex.withLock {
            val cached = _state.value
            val fresh = cached != null && System.currentTimeMillis() - cached.fetchedAt < MAX_AGE_MS
            if (fresh && !force && _place.value != null) return
            val location = withContext(Dispatchers.IO) { locate(app) } ?: return
            savePlace(location.latitude, location.longitude)
            if (!wantWeather) return
            val city = withContext(Dispatchers.IO) { cityName(app, location) } ?: cached?.city.orEmpty()
            val body = withContext(Dispatchers.IO) { download(WeatherParser.url(location.latitude, location.longitude)) }
                ?: return
            val snapshot = WeatherParser.parse(
                body,
                city.ifEmpty { "My Location" },
                location.latitude,
                location.longitude,
                System.currentTimeMillis(),
            ) ?: return
            _state.value = snapshot
            prefs?.edit()?.putString("snapshot", WeatherParser.toJson(snapshot))?.apply()
        }
    }

    private fun savePlace(latitude: Double, longitude: Double) {
        _place.value = latitude to longitude
        prefs?.edit()?.putFloat("lat", latitude.toFloat())?.putFloat("lon", longitude.toFloat())?.apply()
    }

    // Callers check hasLocationPermission() first.
    @SuppressLint("MissingPermission")
    private suspend fun locate(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
        val last = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 6 * 60 * 60_000L) return last
        val provider = when {
            LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
            LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
            else -> return last
        }
        val current = withTimeoutOrNull(12_000L) { currentLocation(manager, provider, context) }
        return current ?: last
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(manager: LocationManager, provider: String, context: Context): Location? =
        suspendCancellableCoroutine { continuation ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val signal = android.os.CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                runCatching {
                    manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { location ->
                        if (continuation.isActive) continuation.resume(location)
                    }
                }.onFailure { if (continuation.isActive) continuation.resume(null) }
            } else {
                val listener = object : android.location.LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (continuation.isActive) continuation.resume(location)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                }
                continuation.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }
                runCatching {
                    @Suppress("DEPRECATION")
                    manager.requestSingleUpdate(provider, listener, android.os.Looper.getMainLooper())
                }.onFailure { if (continuation.isActive) continuation.resume(null) }
            }
        }

    private fun cityName(context: Context, location: Location): String? = runCatching {
        if (!Geocoder.isPresent()) return null
        @Suppress("DEPRECATION")
        val address = Geocoder(context, Locale.getDefault())
            .getFromLocation(location.latitude, location.longitude, 1)
            ?.firstOrNull() ?: return null
        address.locality ?: address.subAdminArea ?: address.adminArea
    }.getOrNull()

    private fun download(url: String): String? = runCatching {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}
