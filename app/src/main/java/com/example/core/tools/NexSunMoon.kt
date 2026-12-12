package com.example.core.tools

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

data class SunTimes(
    val sunriseMs: Long?,
    val sunsetMs: Long?,
    val solarNoonMs: Long,
    val morningGoldenStartMs: Long?,
    val morningGoldenEndMs: Long?,
    val eveningGoldenStartMs: Long?,
    val eveningGoldenEndMs: Long?,
    val morningBlueStartMs: Long?,
    val morningBlueEndMs: Long?,
    val eveningBlueStartMs: Long?,
    val eveningBlueEndMs: Long?
)

data class MoonInfo(val age: Double, val illumination: Double, val phaseName: String)

/** NOAA solar-position approximation (about a minute accurate) and a simple lunar phase. */
object NexSunMoon {
    private const val SYNODIC_DAYS = 29.530588853
    private const val NEW_MOON_REF_MS = 947_182_440_000L // 2000-01-06 18:14 UTC

    private fun rad(d: Double) = d * PI / 180.0
    private fun deg(r: Double) = r * 180.0 / PI

    /** [dayMs] is any instant on the wanted UTC day; [latDeg] north positive, [lonDeg] east positive. */
    fun sunTimes(dayMs: Long, latDeg: Double, lonDeg: Double): SunTimes {
        val dayStart = floor(dayMs / 86_400_000.0).toLong() * 86_400_000L
        val jd = (dayStart + 43_200_000L) / 86_400_000.0 + 2440587.5
        val jc = (jd - 2451545.0) / 36525.0
        val l0 = (280.46646 + jc * (36000.76983 + jc * 0.0003032)).mod(360.0)
        val m = 357.52911 + jc * (35999.05029 - 0.0001537 * jc)
        val e = 0.016708634 - jc * (0.000042037 + 0.0000001267 * jc)
        val c = sin(rad(m)) * (1.914602 - jc * (0.004817 + 0.000014 * jc)) +
            sin(rad(2 * m)) * (0.019993 - 0.000101 * jc) + sin(rad(3 * m)) * 0.000289
        val trueLong = l0 + c
        val omega = 125.04 - 1934.136 * jc
        val appLong = trueLong - 0.00569 - 0.00478 * sin(rad(omega))
        val meanObliq = 23.0 + (26.0 + (21.448 - jc * (46.815 + jc * (0.00059 - jc * 0.001813))) / 60.0) / 60.0
        val obliq = meanObliq + 0.00256 * cos(rad(omega))
        val decl = asin(sin(rad(obliq)) * sin(rad(appLong)))
        val y = tan(rad(obliq) / 2).let { it * it }
        val eqTime = 4.0 * deg(
            y * sin(2 * rad(l0)) - 2 * e * sin(rad(m)) + 4 * e * y * sin(rad(m)) * cos(2 * rad(l0)) -
                0.5 * y * y * sin(4 * rad(l0)) - 1.25 * e * e * sin(2 * rad(m))
        )
        val noonMin = 720.0 - 4.0 * lonDeg - eqTime
        val lat = rad(latDeg)

        /** Minutes from solar noon at which the sun is at [elevDeg], or null if it never gets there. */
        fun halfDayMin(elevDeg: Double): Double? {
            val cosH = (sin(rad(elevDeg)) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl))
            if (cosH < -1.0 || cosH > 1.0) return null
            return 4.0 * deg(acos(cosH))
        }
        fun at(min: Double) = dayStart + (min * 60_000.0).toLong()
        fun rise(elev: Double) = halfDayMin(elev)?.let { at(noonMin - it) }
        fun set(elev: Double) = halfDayMin(elev)?.let { at(noonMin + it) }

        // Golden hour: sun between -4 and +6 degrees. Blue hour: between -8 and -4 degrees.
        return SunTimes(
            sunriseMs = rise(-0.833), sunsetMs = set(-0.833), solarNoonMs = at(noonMin),
            morningGoldenStartMs = rise(-4.0), morningGoldenEndMs = rise(6.0),
            eveningGoldenStartMs = set(6.0), eveningGoldenEndMs = set(-4.0),
            morningBlueStartMs = rise(-8.0), morningBlueEndMs = rise(-4.0),
            eveningBlueStartMs = set(-4.0), eveningBlueEndMs = set(-8.0)
        )
    }

    fun moon(timeMs: Long): MoonInfo {
        val days = (timeMs - NEW_MOON_REF_MS) / 86_400_000.0
        val age = (days % SYNODIC_DAYS + SYNODIC_DAYS) % SYNODIC_DAYS
        val frac = age / SYNODIC_DAYS
        val illum = (1.0 - cos(2 * PI * frac)) / 2.0
        val name = when {
            frac < 0.03 || frac >= 0.97 -> "New Moon"
            frac < 0.22 -> "Waxing Crescent"
            frac < 0.28 -> "First Quarter"
            frac < 0.47 -> "Waxing Gibbous"
            frac < 0.53 -> "Full Moon"
            frac < 0.72 -> "Waning Gibbous"
            frac < 0.78 -> "Last Quarter"
            else -> "Waning Crescent"
        }
        return MoonInfo(age, illum, name)
    }
}
