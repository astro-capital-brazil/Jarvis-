package com.example.intelligence

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "NavigationLocationEngine"
private const val PREFS_NAV = "jarvis_navigation_location_vault_v1"
private const val KEY_SAVED_LOCATIONS = "saved_locations_json"
private const val KEY_LOCATION_REMINDERS = "location_reminders_json"

enum class SavedPlaceCategory(val label: String) {
    HOME("Home"),
    WORK_SCHOOL("Work / School"),
    CUSTOM("Custom");

    companion object {
        fun fromRaw(raw: String?): SavedPlaceCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true) }
                ?: CUSTOM
    }
}

data class DeviceCoordinates(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float = 0f,
    val provider: String = "gps",
    val capturedAtMillis: Long = System.currentTimeMillis()
)

data class SavedLocationPlace(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val category: String = SavedPlaceCategory.CUSTOM.name,
    val addressOrQuery: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class LocationReminderItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val placeLabel: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 250f,
    val triggered: Boolean = false
)

sealed interface ResolvedDestination {
    data class CurrentGps(val coordinates: DeviceCoordinates) : ResolvedDestination
    data class SavedPlace(val place: SavedLocationPlace) : ResolvedDestination
    data class FreeformQuery(val query: String) : ResolvedDestination
}

/**
 * System 10: Navigation & Location Intelligence.
 * Uses Play-compliant foreground location, user-defined Saved Locations (Home, Work/School, Custom),
 * Google Maps routing/traffic & nearby service Intents, Haversine ETA estimation,
 * and location-based reminders with zero hardcoded personal addresses.
 */
class NavigationLocationEngine(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAV, Context.MODE_PRIVATE)

    fun hasForegroundLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun getBestCurrentLocation(): DeviceCoordinates? {
        if (!hasForegroundLocationPermission()) return null

        val fused = withTimeoutOrNull(2500L) {
            suspendCancellableCoroutine<DeviceCoordinates?> { cont ->
                runCatching {
                    val client = LocationServices.getFusedLocationProviderClient(context)
                    client.lastLocation
                        .addOnSuccessListener { loc: Location? ->
                            if (loc != null && cont.isActive) {
                                cont.resume(
                                    DeviceCoordinates(
                                        latitude = loc.latitude,
                                        longitude = loc.longitude,
                                        accuracyMeters = loc.accuracy,
                                        provider = loc.provider ?: "fused",
                                        capturedAtMillis = loc.time.takeIf { it > 0 } ?: System.currentTimeMillis()
                                    )
                                )
                            } else if (cont.isActive) {
                                cont.resume(null)
                            }
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        if (fused != null) return fused

        return getLastKnownLocationSync()
    }

    @SuppressLint("MissingPermission")
    fun getLastKnownLocationSync(): DeviceCoordinates? {
        if (!hasForegroundLocationPermission()) return null
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val gps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val net = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val passive = lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            val pick = listOfNotNull(gps, net, passive).maxByOrNull { it.time } ?: return null
            DeviceCoordinates(
                latitude = pick.latitude,
                longitude = pick.longitude,
                accuracyMeters = pick.accuracy,
                provider = pick.provider ?: "location_manager",
                capturedAtMillis = pick.time.takeIf { it > 0 } ?: System.currentTimeMillis()
            )
        }.getOrNull()
    }

    fun saveLocation(
        label: String,
        category: SavedPlaceCategory,
        addressOrQuery: String,
        latitude: Double? = null,
        longitude: Double? = null
    ): SavedLocationPlace {
        val cleanLabel = label.trim().ifBlank { category.label }
        val cleanAddress = addressOrQuery.trim()
        val list = getSavedLocations().toMutableList()
        val existingIdx = list.indexOfFirst {
            it.label.equals(cleanLabel, ignoreCase = true) ||
                (category != SavedPlaceCategory.CUSTOM && it.category.equals(category.name, ignoreCase = true))
        }
        val item = SavedLocationPlace(
            id = if (existingIdx >= 0) list[existingIdx].id else UUID.randomUUID().toString(),
            label = cleanLabel,
            category = category.name,
            addressOrQuery = cleanAddress,
            latitude = latitude,
            longitude = longitude,
            updatedAtMillis = System.currentTimeMillis()
        )
        if (existingIdx >= 0) list[existingIdx] = item else list.add(0, item)
        persistSavedLocations(list)
        return item
    }

    fun getSavedLocations(): List<SavedLocationPlace> {
        val raw = prefs.getString(KEY_SAVED_LOCATIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SavedLocationPlace(
                    id = o.optString("id"),
                    label = o.optString("label"),
                    category = o.optString("category", SavedPlaceCategory.CUSTOM.name),
                    addressOrQuery = o.optString("addressOrQuery"),
                    latitude = if (o.has("latitude") && !o.isNull("latitude")) o.optDouble("latitude") else null,
                    longitude = if (o.has("longitude") && !o.isNull("longitude")) o.optDouble("longitude") else null,
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            }.filter { it.label.isNotBlank() && it.addressOrQuery.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun removeSavedLocation(id: String): Boolean {
        val list = getSavedLocations().toMutableList()
        val removed = list.removeAll { it.id == id }
        if (removed) persistSavedLocations(list)
        return removed
    }

    fun resolveDestination(rawQuery: String, currentCoords: DeviceCoordinates? = null): ResolvedDestination {
        val lower = rawQuery.lowercase().trim()
        if ((lower.contains("current location") || lower.contains("where am i") || lower == "here") && currentCoords != null) {
            return ResolvedDestination.CurrentGps(currentCoords)
        }
        val saved = getSavedLocations()
        val matchedSaved = saved.firstOrNull { place ->
            val cat = SavedPlaceCategory.fromRaw(place.category)
            lower == place.label.lowercase() ||
                lower.contains("to ${place.label.lowercase()}") ||
                (cat == SavedPlaceCategory.HOME && (lower.contains("home") || lower.contains("my house"))) ||
                (cat == SavedPlaceCategory.WORK_SCHOOL && (lower.contains("work") || lower.contains("school") || lower.contains("campus") || lower.contains("office")))
        }
        return if (matchedSaved != null) {
            ResolvedDestination.SavedPlace(matchedSaved)
        } else {
            val stripped = rawQuery
                .replace(Regex("^(?:navigate to|directions to|route to|take me to|go to|find route to)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            ResolvedDestination.FreeformQuery(stripped.ifBlank { rawQuery.trim() })
        }
    }

    fun addLocationReminder(
        title: String,
        placeLabel: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float = 250f
    ): LocationReminderItem {
        val item = LocationReminderItem(
            title = title.trim(),
            placeLabel = placeLabel.trim(),
            latitude = latitude,
            longitude = longitude,
            radiusMeters = radiusMeters.coerceIn(50f, 5000f)
        )
        val list = getLocationReminders().toMutableList()
        list.add(0, item)
        persistLocationReminders(list)
        return item
    }

    fun getLocationReminders(): List<LocationReminderItem> {
        val raw = prefs.getString(KEY_LOCATION_REMINDERS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LocationReminderItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    placeLabel = o.optString("placeLabel"),
                    latitude = o.optDouble("latitude"),
                    longitude = o.optDouble("longitude"),
                    radiusMeters = o.optDouble("radiusMeters", 250.0).toFloat(),
                    triggered = o.optBoolean("triggered", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun evaluateProximityReminders(currentLat: Double, currentLon: Double): List<LocationReminderItem> {
        val list = getLocationReminders().toMutableList()
        val triggeredNow = mutableListOf<LocationReminderItem>()
        for (i in list.indices) {
            val item = list[i]
            if (item.triggered) continue
            val distMeters = haversineKm(currentLat, currentLon, item.latitude, item.longitude) * 1000.0
            if (distMeters <= item.radiusMeters) {
                val updated = item.copy(triggered = true)
                list[i] = updated
                triggeredNow.add(updated)
            }
        }
        if (triggeredNow.isNotEmpty()) {
            persistLocationReminders(list)
        }
        return triggeredNow
    }

    fun launchNavigation(
        destinationQuery: String,
        currentCoords: DeviceCoordinates? = null,
        travelMode: String = "driving"
    ): ActionExecutionResult {
        val resolved = resolveDestination(destinationQuery, currentCoords)
        val (label, navUriQuery, destLat, destLon) = when (resolved) {
            is ResolvedDestination.CurrentGps -> Quadruple(
                "Current GPS Location",
                "${resolved.coordinates.latitude},${resolved.coordinates.longitude}",
                resolved.coordinates.latitude,
                resolved.coordinates.longitude
            )
            is ResolvedDestination.SavedPlace -> Quadruple(
                "${resolved.place.label} (${SavedPlaceCategory.fromRaw(resolved.place.category).label})",
                if (resolved.place.latitude != null && resolved.place.longitude != null) {
                    "${resolved.place.latitude},${resolved.place.longitude}"
                } else {
                    resolved.place.addressOrQuery
                },
                resolved.place.latitude,
                resolved.place.longitude
            )
            is ResolvedDestination.FreeformQuery -> Quadruple(
                resolved.query,
                resolved.query,
                null,
                null
            )
        }

        val etaHint = if (currentCoords != null && destLat != null && destLon != null) {
            val km = haversineKm(currentCoords.latitude, currentCoords.longitude, destLat, destLon)
            val mins = estimateTravelEtaMinutes(km, travelMode)
            " • ~${"%.1f".format(km)} km (est. $mins min by $travelMode)"
        } else ""

        val navIntent = buildNavigationIntent(navUriQuery, travelMode)
        val launched = runCatching {
            if (navIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(navIntent)
                true
            } else {
                val webIntent = buildWebDirectionsIntent(navUriQuery, currentCoords, travelMode)
                context.startActivity(webIntent)
                true
            }
        }.getOrDefault(false)

        return ActionExecutionResult(
            success = launched,
            toolName = "NAVIGATION_LOCATION",
            target = label,
            methodUsed = if (launched) "google_maps_navigation" else "navigation_unavailable",
            userMessage = if (launched) {
                "Opening shortest route & live traffic directions to $label$etaHint."
            } else {
                "Could not launch Maps on this device for $label."
            },
            failureReason = if (launched) null else "No Maps or Browser Activity resolved route intent.",
            rootCause = if (launched) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    fun launchNearbyServicesSearch(
        serviceType: String,
        currentCoords: DeviceCoordinates? = null
    ): ActionExecutionResult {
        val cleanService = serviceType.trim().ifBlank { "hospital" }
        val geoUri = if (currentCoords != null) {
            Uri.parse("geo:${currentCoords.latitude},${currentCoords.longitude}?q=${Uri.encode(cleanService)}")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode("$cleanService near me")}")
        }
        val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            if (mapsIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapsIntent)
                true
            } else {
                val genericGeoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (genericGeoIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(genericGeoIntent)
                    true
                } else {
                    val webUrl = if (currentCoords != null) {
                        "https://www.google.com/maps/search/${Uri.encode(cleanService)}/@${currentCoords.latitude},${currentCoords.longitude},15z"
                    } else {
                        "https://www.google.com/maps/search/?api=1&query=${Uri.encode("$cleanService near me")}"
                    }
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                    true
                }
            }
        }.getOrDefault(false)

        val coordNote = if (currentCoords != null) {
            " near (${String.format("%.4f", currentCoords.latitude)}, ${String.format("%.4f", currentCoords.longitude)})"
        } else " using your device's location"

        return ActionExecutionResult(
            success = launched,
            toolName = "NAVIGATION_NEARBY",
            target = cleanService,
            methodUsed = "maps_geo_search",
            userMessage = if (launched) {
                "Opening Maps to find the nearest $cleanService$coordNote."
            } else {
                "Could not open Maps to search nearby $cleanService."
            },
            failureReason = if (launched) null else "No Maps or Browser Activity resolved nearby search.",
            rootCause = if (launched) FailureRootCause.NONE else FailureRootCause.ACTIVITY_NOT_FOUND
        )
    }

    fun buildNavigationIntent(destinationQuery: String, travelMode: String = "driving"): Intent {
        val modeChar = when (travelMode.lowercase()) {
            "walking", "walk" -> "w"
            "bicycling", "bike" -> "b"
            else -> "d"
        }
        val uri = Uri.parse("google.navigation:q=${Uri.encode(destinationQuery)}&mode=$modeChar")
        return Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildWebDirectionsIntent(
        destinationQuery: String,
        originCoords: DeviceCoordinates? = null,
        travelMode: String = "driving"
    ): Intent {
        val originParam = if (originCoords != null) {
            "&origin=${originCoords.latitude},${originCoords.longitude}"
        } else ""
        val url = "https://www.google.com/maps/dir/?api=1$originParam&destination=${Uri.encode(destinationQuery)}&travelmode=${Uri.encode(travelMode)}"
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun persistSavedLocations(list: List<SavedLocationPlace>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { p ->
                arr.put(JSONObject().apply {
                    put("id", p.id)
                    put("label", p.label)
                    put("category", p.category)
                    put("addressOrQuery", p.addressOrQuery)
                    if (p.latitude != null) put("latitude", p.latitude)
                    if (p.longitude != null) put("longitude", p.longitude)
                    put("updatedAtMillis", p.updatedAtMillis)
                })
            }
            prefs.edit().putString(KEY_SAVED_LOCATIONS, arr.toString()).apply()
        }.onFailure { Log.w(TAG, "Persist saved locations failed", it) }
    }

    private fun persistLocationReminders(list: List<LocationReminderItem>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { r ->
                arr.put(JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("placeLabel", r.placeLabel)
                    put("latitude", r.latitude)
                    put("longitude", r.longitude)
                    put("radiusMeters", r.radiusMeters.toDouble())
                    put("triggered", r.triggered)
                })
            }
            prefs.edit().putString(KEY_LOCATION_REMINDERS, arr.toString()).apply()
        }.onFailure { Log.w(TAG, "Persist location reminders failed", it) }
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    companion object {
        fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val earthRadiusKm = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * earthRadiusKm * asin(sqrt(a.coerceIn(0.0, 1.0)))
        }

        fun estimateTravelEtaMinutes(distanceKm: Double, travelMode: String = "driving"): Int {
            val avgSpeedKmh = when (travelMode.lowercase()) {
                "walking", "walk" -> 4.8
                "bicycling", "bike" -> 15.0
                else -> 38.0
            }
            return ((distanceKm / avgSpeedKmh) * 60.0).roundToInt().coerceAtLeast(1)
        }
    }
}
