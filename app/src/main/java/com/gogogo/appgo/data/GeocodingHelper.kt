package com.gogogo.appgo.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Reusable reverse-geocoding helper backed exclusively by Android's native [Geocoder]
 * (zero third-party commercial SDKs).
 */
object GeocodingHelper {

    fun formatAddressLine(parts: List<String?>): String =
        parts
            .mapNotNull { it?.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" ")

    suspend fun resolveAddressText(context: Context, location: Location): String {
        val geocoder = Geocoder(context, Locale.getDefault())
        val first: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocation(
                    location.latitude,
                    location.longitude,
                    1,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (cont.isActive) cont.resume(addresses.firstOrNull())
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
        }

        if (first == null) return ""
        return formatAddressLine(
            listOf(
                first.countryName,
                first.adminArea,
                first.subAdminArea,
                first.locality,
                first.subLocality,
                first.thoroughfare,
                first.featureName,
            ),
        )
    }
}
