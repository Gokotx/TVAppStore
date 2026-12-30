package com.tvappstore.tv.ui.theme

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private const val PREFS_NAME = "tvappstore_prefs"
private const val KEY_THEME_MODE = "app_theme_mode"

enum class AppThemeMode(val code: String) {
    DARK("dark"),
    LIGHT("light"),
    AUTO("auto"),
    ;

    companion object {
        fun fromCode(code: String?): AppThemeMode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DARK
    }
}

fun loadSavedThemeMode(context: Context): AppThemeMode {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return AppThemeMode.fromCode(prefs.getString(KEY_THEME_MODE, null))
}

fun saveThemeMode(context: Context, mode: AppThemeMode) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_THEME_MODE, mode.code)
        .apply()
}

/**
 * "Auto" follows local sunrise/sunset: dark outside the daylight window, light inside it.
 * Uses the device's time zone as the location hint (offline, no permission prompt).
 */
fun isAutoThemeDark(now: ZonedDateTime = ZonedDateTime.now()): Boolean {
    val zone = now.zone
    val (latitude, longitude) = approximateCoordinates(zone, now)
    val (sunrise, sunset) = sunriseSunset(now.toLocalDate(), latitude, longitude, zone)
        ?: (360f to 1080f)
    val minutes = now.hour * 60 + now.minute
    return minutes < sunrise || minutes >= sunset
}

private val ZONE_COORDINATES: Map<String, Pair<Double, Double>> = mapOf(
    "Asia/Shanghai" to (31.23 to 121.47),
    "Asia/Chongqing" to (29.56 to 106.55),
    "Asia/Harbin" to (45.75 to 126.65),
    "Asia/Urumqi" to (43.83 to 87.62),
    "Asia/Hong_Kong" to (22.32 to 114.17),
    "Asia/Taipei" to (25.03 to 121.56),
    "Asia/Tokyo" to (35.68 to 139.69),
    "Asia/Seoul" to (37.57 to 126.98),
    "Asia/Singapore" to (1.35 to 103.82),
    "Asia/Kolkata" to (28.61 to 77.21),
    "Asia/Dubai" to (25.20 to 55.27),
    "Europe/London" to (51.51 to -0.13),
    "Europe/Paris" to (48.86 to 2.35),
    "Europe/Berlin" to (52.52 to 13.40),
    "Europe/Moscow" to (55.76 to 37.62),
    "America/New_York" to (40.71 to -74.01),
    "America/Chicago" to (41.88 to -87.63),
    "America/Denver" to (39.74 to -104.99),
    "America/Los_Angeles" to (34.05 to -118.24),
    "America/Sao_Paulo" to (-23.55 to -46.63),
    "Australia/Sydney" to (-33.87 to 151.21),
    "Pacific/Auckland" to (-36.85 to 174.76),
    "UTC" to (51.51 to 0.0),
)

private fun approximateCoordinates(zone: ZoneId, now: ZonedDateTime): Pair<Double, Double> {
    ZONE_COORDINATES[zone.id]?.let { return it }
    val offsetHours = zone.getRules().getOffset(now.toInstant()).totalSeconds / 3600.0
    val longitude = (offsetHours * 15.0).coerceIn(-180.0, 180.0)
    return 35.0 to longitude
}

/**
 * NOAA solar calculation returning local clock minutes (0..1439) for sunrise and sunset.
 * Returns null for polar day/night so the caller can fall back to a neutral daylight window.
 */
private fun sunriseSunset(
    date: LocalDate,
    latitudeDeg: Double,
    longitudeDeg: Double,
    zone: ZoneId,
): Pair<Float, Float>? {
    val dayOfYear = date.dayOfYear
    val gamma = 2.0 * PI / 365.0 * (dayOfYear - 1)
    val eqTime = 229.18 * (
        0.000075 +
            0.001868 * cos(gamma) -
            0.032077 * sin(gamma) -
            0.014615 * cos(2 * gamma) -
            0.040849 * sin(2 * gamma)
        )
    val declination = 0.006918 -
        0.399912 * cos(gamma) +
        0.070257 * sin(gamma) -
        0.006758 * cos(2 * gamma) +
        0.000907 * sin(2 * gamma) -
        0.002697 * cos(3 * gamma) +
        0.00148 * sin(3 * gamma)
    val latRad = Math.toRadians(latitudeDeg)
    val zenith = Math.toRadians(90.833)
    val cosHa = (cos(zenith) / (cos(latRad) * cos(declination))) -
        tan(latRad) * tan(declination)
    if (cosHa < -1.0 || cosHa > 1.0) return null
    val hourAngle = Math.toDegrees(acos(cosHa))
    val sunriseUtcMinutes = 720.0 - 4.0 * (longitudeDeg + hourAngle) - eqTime
    val sunsetUtcMinutes = 720.0 - 4.0 * (longitudeDeg - hourAngle) - eqTime
    val noon = date.atTime(12, 0).atZone(zone).toInstant()
    val offsetMinutes = zone.getRules().getOffset(noon).totalSeconds / 60.0
    return normalizeMinutes(sunriseUtcMinutes + offsetMinutes) to
        normalizeMinutes(sunsetUtcMinutes + offsetMinutes)
}

private fun normalizeMinutes(raw: Double): Float {
    val wrapped = ((raw % 1440.0) + 1440.0) % 1440.0
    return wrapped.toFloat()
}
