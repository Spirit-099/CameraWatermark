package com.example.camerawatermark

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import com.google.android.gms.location.LocationServices
import com.google.openlocationcode.OpenLocationCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

class LocationHelper(private val context: Context) {

    private val fused = LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): Location? =
        suspendCancellableCoroutine { cont ->
            try {
                fused.lastLocation
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            } catch (e: SecurityException) {
                if (cont.isActive) cont.resume(null)
            }
        }

    @Suppress("DEPRECATION")
    suspend fun getShortLocationLabel(location: Location?): String {
        if (location == null) return ""
        return withContext(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(context, Locale.getDefault())
                val addresses: List<Address>? =
                    geocoder.getFromLocation(location.latitude, location.longitude, 1)
                val addr = addresses?.firstOrNull() ?: return@withContext ""
                buildShortLabel(addr)
            } catch (e: Exception) { "" }
        }
    }

    private fun buildShortLabel(addr: Address): String {
        val feature = addr.featureName?.trim().orEmpty()
        val road = addr.thoroughfare?.trim().orEmpty()
        val subLocality = addr.subLocality?.trim().orEmpty()
        val chosen = when {
            feature.isNotBlank() && !feature.equals("unnamed", true) -> feature
            road.isNotBlank() -> road
            subLocality.isNotBlank() -> subLocality
            else -> ""
        }
        return stripAdminPrefixes(chosen)
    }

    private fun stripAdminPrefixes(input: String): String {
        if (input.isBlank()) return ""
        val prefixes = listOf(
            "บ้านเลขที่", "หมู่ที่", "หมู่บ้าน", "หมู่", "ซอย", "แยก",
            "ตำบล", "แขวง", "อำเภอ", "เขต", "จังหวัด", "จ.",
            "ต.", "อ.", "Tambon ", "Amphoe ", "Changwat ",
            "Soi ", "Moo ", "Ban "
        )
        var result = input.trim()
        for (p in prefixes) {
            if (result.startsWith(p, ignoreCase = true)) {
                result = result.substring(p.length).trim().trimStart(., -,  )
            }
        }
        return result
    }

    fun plusCode(location: Location?): String {
        if (location == null) return ""
        return try {
            val code = OpenLocationCode.encode(location.latitude, location.longitude, 10)
            OpenLocationCode.shorten(code, location.latitude, location.longitude)
        } catch (e: Exception) { "" }
    }
}
