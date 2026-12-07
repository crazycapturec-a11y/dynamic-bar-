package com.liquidglass.suite.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WeatherTest {

    private fun utc(epochDay: Long, h: Int, m: Int, s: Int) = epochDay * 86_400_000L + ((h * 60 + m) * 60 + s) * 1000L

    private fun near(expected: Long, actual: Long?) {
        assertNotNull(actual)
        assertTrue("off by ${abs(actual!! - expected) / 1000}s", abs(actual - expected) <= 90_000L)
    }

    @Test
    fun sunriseAndSunsetColombo() {
        val times = SunCalc.times(19895, 6.9271, 79.8612)
        near(utc(19895, 0, 26, 34), times.sunrise)
        near(utc(19895, 12, 58, 3), times.sunset)
    }

    @Test
    fun sunriseAndSunsetLondonInWinter() {
        val times = SunCalc.times(20078, 51.5074, -0.1278)
        near(utc(20078, 8, 3, 58), times.sunrise)
        near(utc(20078, 15, 53, 27), times.sunset)
    }

    @Test
    fun polarNight() {
        val times = SunCalc.times(20078, 78.22, 15.65)
        assertNull(times.sunrise)
        assertNull(times.sunset)
    }

    @Test
    fun nextEventIsSunsetDuringTheDay() {
        val noon = utc(19895, 6, 0, 0)
        val next = SunCalc.next(noon, 19895, 6.9271, 79.8612)
        assertNotNull(next)
        assertEquals(false, next!!.second)
    }

    @Test
    fun weatherCodes() {
        assertEquals(Sky.Clear, WeatherCodes.sky(0))
        assertEquals(Sky.Rain, WeatherCodes.sky(63))
        assertEquals(Sky.Storm, WeatherCodes.sky(95))
        assertEquals("27\u00b0", WeatherCodes.degrees(27.4, false))
        assertEquals("81\u00b0", WeatherCodes.degrees(27.4, true))
    }

    @Test
    fun parsesOpenMeteo() {
        val body = """
            {"current":{"temperature_2m":28.6,"weather_code":2,"is_day":1},
             "daily":{"weather_code":[61],"temperature_2m_max":[31.2],"temperature_2m_min":[24.1]}}
        """.trimIndent()
        val snapshot = WeatherParser.parse(body, "Colombo", 6.9, 79.9, 123L)
        assertNotNull(snapshot)
        assertEquals(28.6, snapshot!!.temperatureC, 0.001)
        assertEquals(Sky.PartlyCloudy, snapshot.sky)
        assertEquals(31.2, snapshot.highC, 0.001)
        assertEquals(24.1, snapshot.lowC, 0.001)
        assertEquals(snapshot, WeatherParser.fromJson(WeatherParser.toJson(snapshot)))
        assertNull(WeatherParser.parse("{}", "", 0.0, 0.0, 0L))
    }

    @Test
    fun parsesHourlyFromTheCurrentHour() {
        val body = """
            {"current":{"time":"2026-12-05T14:15","temperature_2m":28.6,"weather_code":2,"is_day":1},
             "daily":{"temperature_2m_max":[31.2],"temperature_2m_min":[24.1]},
             "hourly":{"time":["2026-12-05T13:00","2026-12-05T14:00","2026-12-05T15:00","2026-12-05T19:00"],
                       "temperature_2m":[27.0,28.4,29.1,25.5],"weather_code":[1,2,61,0],"is_day":[1,1,1,0]}}
        """.trimIndent()
        val snapshot = WeatherParser.parse(body, "Colombo", 6.9, 79.9, 123L)!!
        assertEquals(listOf(14, 15, 19), snapshot.hourly.map { it.hour })
        assertEquals(Sky.Rain, snapshot.hourly[1].sky)
        assertEquals(false, snapshot.hourly[2].isDay)
        assertEquals(snapshot, WeatherParser.fromJson(WeatherParser.toJson(snapshot)))
        assertTrue(WeatherParser.url(6.9, 79.9).contains("hourly=temperature_2m"))
    }

    @Test
    fun requestUrlRoundsCoordinatesToAKilometre() {
        val url = WeatherParser.url(6.927123, 79.861234)
        // Two decimals only: the request must not carry the exact position.
        assertTrue(url.startsWith("https://api.open-meteo.com/v1/forecast?latitude=6.93&longitude=79.86"))
        assertFalse(url.contains("6.927"))
        assertFalse(url.contains("79.861"))
    }
}
