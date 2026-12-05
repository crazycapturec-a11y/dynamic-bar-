package com.liquidglass.suite.weather

import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/** Sunrise and sunset in epoch milliseconds (UTC), or null on polar day / night. */
data class SunTimes(val sunrise: Long?, val sunset: Long?)

/**
 * Sunrise equation (NOAA / Wikipedia form), accurate to a minute or two. Works
 * offline from the last known location. Pure, unit tested.
 */
object SunCalc {

    private const val J2000 = 2451545.0
    private const val UNIX_EPOCH_JD = 2440587.5
    private const val DAY_MS = 86_400_000.0

    /**
     * @param epochDay the local calendar date as days since 1970-01-01.
     * @param longitude east positive.
     */
    fun times(epochDay: Long, latitude: Double, longitude: Double): SunTimes {
        val n = (epochDay - 10_957L).toDouble()
        val meanSolarNoon = n - longitude / 360.0
        val anomaly = (357.5291 + 0.98560028 * meanSolarNoon).mod(360.0)
        val m = Math.toRadians(anomaly)
        val center = 1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m)
        val eclipticLongitude = Math.toRadians((anomaly + center + 180.0 + 102.9372).mod(360.0))
        val transit = J2000 + meanSolarNoon + 0.0053 * sin(m) - 0.0069 * sin(2 * eclipticLongitude)
        val sinDeclination = sin(eclipticLongitude) * sin(Math.toRadians(23.4397))
        val cosDeclination = cos(asin(sinDeclination))
        val phi = Math.toRadians(latitude)
        val cosHourAngle = (sin(Math.toRadians(-0.833)) - sin(phi) * sinDeclination) / (cos(phi) * cosDeclination)
        if (cosHourAngle > 1.0 || cosHourAngle < -1.0) return SunTimes(null, null)
        val hourAngle = Math.toDegrees(acos(cosHourAngle))
        val rise = transit - hourAngle / 360.0
        val set = transit + hourAngle / 360.0
        return SunTimes(toMillis(rise), toMillis(set))
    }

    private fun toMillis(julian: Double): Long = ((julian - UNIX_EPOCH_JD) * DAY_MS).toLong()

    /** The next sunrise or sunset after [now], and whether it is a sunrise. */
    fun next(now: Long, epochDay: Long, latitude: Double, longitude: Double): Pair<Long, Boolean>? {
        for (day in epochDay..epochDay + 2) {
            val t = times(day, latitude, longitude)
            val candidates = listOfNotNull(t.sunrise?.let { it to true }, t.sunset?.let { it to false })
                .filter { it.first > now }
                .sortedBy { it.first }
            if (candidates.isNotEmpty()) return candidates.first()
        }
        return null
    }
}
