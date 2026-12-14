package com.example.data

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class AirportInfo(
    val iata: String,
    val icao: String,
    val city: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * 100% offline global commercial airport database loaded once from assets/iata_airports.json
 * (420+ global airports with ICAO codes, full city names, and WGS-84 coordinates) for
 * instant city labels, OpenSky ICAO lookup, and Haversine great-circle distance calculation.
 */
object AirportDirectory {

    private val loadedAirports = ConcurrentHashMap<String, AirportInfo>()

    @Volatile
    private var initializedFromAssets = false

    // Core in-memory fallback so JVM unit tests & early calls always resolve even without Context
    private val coreAirports: Map<String, AirportInfo> = mapOf(
        "DEL" to AirportInfo("DEL", "VIDP", "New Delhi", 28.5562, 77.1000),
        "BOM" to AirportInfo("BOM", "VABB", "Mumbai", 19.0896, 72.8656),
        "BLR" to AirportInfo("BLR", "VOBL", "Bengaluru", 13.1986, 77.7066),
        "MAA" to AirportInfo("MAA", "VOMM", "Chennai", 12.9941, 80.1709),
        "HYD" to AirportInfo("HYD", "VOHS", "Hyderabad", 17.2403, 78.4294),
        "CCU" to AirportInfo("CCU", "VECC", "Kolkata", 22.6547, 88.4467),
        "COK" to AirportInfo("COK", "VOCI", "Kochi", 10.1520, 76.4019),
        "AMD" to AirportInfo("AMD", "VAAH", "Ahmedabad", 23.0772, 72.6347),
        "PNQ" to AirportInfo("PNQ", "VAPO", "Pune", 18.5822, 73.9197),
        "GOI" to AirportInfo("GOI", "VOGO", "Goa", 15.3808, 73.8314),
        "GOX" to AirportInfo("GOX", "VOGA", "North Goa", 15.7313, 73.8682),
        "SIN" to AirportInfo("SIN", "WSSS", "Singapore", 1.3644, 103.9915),
        "DXB" to AirportInfo("DXB", "OMDB", "Dubai", 25.2532, 55.3657),
        "DOH" to AirportInfo("DOH", "OTHH", "Doha", 25.2731, 51.6081),
        "AUH" to AirportInfo("AUH", "OMAA", "Abu Dhabi", 24.4330, 54.6511),
        "BKK" to AirportInfo("BKK", "VTBS", "Bangkok", 13.6900, 100.7501),
        "KUL" to AirportInfo("KUL", "WMKK", "Kuala Lumpur", 2.7456, 101.7099),
        "HKG" to AirportInfo("HKG", "VHHH", "Hong Kong", 22.3080, 113.9185),
        "NRT" to AirportInfo("NRT", "RJAA", "Tokyo Narita", 35.7647, 140.3864),
        "HND" to AirportInfo("HND", "RJTT", "Tokyo Haneda", 35.5494, 139.7798),
        "LHR" to AirportInfo("LHR", "EGLL", "London Heathrow", 51.4700, -0.4543),
        "CDG" to AirportInfo("CDG", "LFPG", "Paris CDG", 49.0097, 2.5479),
        "FRA" to AirportInfo("FRA", "EDDF", "Frankfurt", 50.0379, 8.5622),
        "AMS" to AirportInfo("AMS", "EHAM", "Amsterdam", 52.3105, 4.7683),
        "IST" to AirportInfo("IST", "LTFM", "Istanbul", 41.2753, 28.7519),
        "JFK" to AirportInfo("JFK", "KJFK", "New York JFK", 40.6413, -73.7781),
        "SFO" to AirportInfo("SFO", "KSFO", "San Francisco", 37.6213, -122.3790),
        "LAX" to AirportInfo("LAX", "KLAX", "Los Angeles", 33.9416, -118.4085),
        "SYD" to AirportInfo("SYD", "YSSY", "Sydney", -33.9399, 151.1753)
    )

    fun init(context: Context) {
        if (initializedFromAssets) return
        synchronized(this) {
            if (initializedFromAssets) return
            try {
                val jsonText = context.assets.open("iata_airports.json")
                    .bufferedReader()
                    .use { it.readText() }
                val root = JSONObject(jsonText)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val iata = keys.next().trim().uppercase(Locale.US)
                    val arr = root.optJSONArray(iata) ?: continue
                    if (arr.length() >= 4) {
                        val icao = arr.optString(0).trim().uppercase(Locale.US)
                        val city = arr.optString(1).trim()
                        val lat = arr.optDouble(2, Double.NaN)
                        val lon = arr.optDouble(3, Double.NaN)
                        if (iata.length == 3 && city.isNotEmpty() && !lat.isNaN() && !lon.isNaN()) {
                            loadedAirports[iata] = AirportInfo(
                                iata = iata,
                                icao = icao,
                                city = city,
                                latitude = lat,
                                longitude = lon
                            )
                        }
                    }
                }
                initializedFromAssets = true
            } catch (_: Exception) {
                // Keep core fallback map active
            }
        }
    }

    fun getAirport(iataCode: String): AirportInfo? {
        val clean = iataCode.trim().uppercase(Locale.US)
        if (clean.length != 3) return null
        return loadedAirports[clean] ?: coreAirports[clean]
    }

    fun getCity(iataCode: String): String? = getAirport(iataCode)?.city

    fun getIcao(iataCode: String): String? {
        val clean = iataCode.trim().uppercase(Locale.US)
        if (clean.length == 4) return clean
        return getAirport(clean)?.icao?.takeIf { it.length == 4 }
    }

    /**
     * Exact great-circle distance in kilometers via Haversine formula (100% offline).
     */
    fun calculateDistanceKm(originIata: String, destinationIata: String): Int? {
        val orig = getAirport(originIata) ?: return null
        val dest = getAirport(destinationIata) ?: return null
        if (orig.iata == dest.iata) return 0

        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(dest.latitude - orig.latitude)
        val dLon = Math.toRadians(dest.longitude - orig.longitude)
        val lat1 = Math.toRadians(orig.latitude)
        val lat2 = Math.toRadians(dest.latitude)

        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(lat1) * cos(lat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return (earthRadiusKm * c).roundToInt()
    }

    fun kmToMiles(km: Int): Int = (km * 0.621371).roundToInt()

    fun formatNumber(value: Int): String = String.format(Locale.US, "%,d", value)
}
