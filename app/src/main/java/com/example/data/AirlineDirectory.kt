package com.example.data

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

object AirlineDirectory {

    private val loadedAirlines = ConcurrentHashMap<String, String>()
    private val loadedIataToIcao = ConcurrentHashMap<String, String>()

    @Volatile
    private var initializedFromAssets = false

    // Core IATA -> ICAO fallback map so JVM unit tests & early calls work before assets load
    private val coreIataToIcao: Map<String, String> = mapOf(
        "6E" to "IGO", "AI" to "AIC", "IX" to "AXB", "QP" to "AKJ", "SG" to "SEJ",
        "UK" to "VTI", "I5" to "IAD", "9I" to "LLR", "S5" to "SDG",
        "EK" to "UAE", "EY" to "ETD", "QR" to "QTR", "FZ" to "FDB", "G9" to "ABY",
        "WY" to "OMA", "GF" to "GFA", "SV" to "SVA", "SQ" to "SIA", "TR" to "TGW",
        "CX" to "CPA", "JL" to "JAL", "NH" to "ANA", "KE" to "KAL", "TG" to "THA",
        "MH" to "MAS", "AK" to "AXM", "FD" to "AIQ", "LH" to "DLH", "BA" to "BAW",
        "AF" to "AFR", "KL" to "KLM", "TK" to "THY", "LX" to "SWR", "OS" to "AUA",
        "IB" to "IBE", "AZ" to "ITY", "VS" to "VIR", "FR" to "RYR", "U2" to "EZY",
        "W6" to "WZZ", "UA" to "UAL", "AA" to "AAL", "DL" to "DAL", "WN" to "SWA",
        "B6" to "JBU", "AS" to "ASA", "AC" to "ACA", "QF" to "QFA", "NZ" to "ANZ",
        "ET" to "ETH"
    )

    // Core fallback map so JVM unit tests & early calls always resolve even before assets load
    private val coreAirlines: Map<String, String> = mapOf(
        "6E" to "IndiGo",
        "AI" to "Air India",
        "IX" to "Air India Express",
        "QP" to "Akasa Air",
        "SG" to "SpiceJet",
        "UK" to "Vistara",
        "I5" to "AIX Connect",
        "9I" to "Alliance Air",
        "S5" to "Star Air",
        "EK" to "Emirates",
        "EY" to "Etihad Airways",
        "QR" to "Qatar Airways",
        "FZ" to "flydubai",
        "G9" to "Air Arabia",
        "WY" to "Oman Air",
        "GF" to "Gulf Air",
        "SV" to "Saudia",
        "SQ" to "Singapore Airlines",
        "TR" to "Scoot",
        "CX" to "Cathay Pacific",
        "JL" to "Japan Airlines",
        "NH" to "All Nippon Airways",
        "KE" to "Korean Air",
        "TG" to "Thai Airways",
        "MH" to "Malaysia Airlines",
        "AK" to "AirAsia",
        "FD" to "Thai AirAsia",
        "LH" to "Lufthansa",
        "BA" to "British Airways",
        "AF" to "Air France",
        "KL" to "KLM Royal Dutch Airlines",
        "TK" to "Turkish Airlines",
        "LX" to "SWISS",
        "OS" to "Austrian Airlines",
        "IB" to "Iberia",
        "AZ" to "ITA Airways",
        "VS" to "Virgin Atlantic",
        "FR" to "Ryanair",
        "U2" to "easyJet",
        "W6" to "Wizz Air",
        "UA" to "United Airlines",
        "AA" to "American Airlines",
        "DL" to "Delta Air Lines",
        "WN" to "Southwest Airlines",
        "B6" to "JetBlue Airways",
        "AS" to "Alaska Airlines",
        "AC" to "Air Canada",
        "QF" to "Qantas",
        "NZ" to "Air New Zealand",
        "ET" to "Ethiopian Airlines"
    )

    private val brandAccents: Map<String, Color> = mapOf(
        "6E" to Color(0xFF1D3E8A),
        "AI" to Color(0xFFB71C2E),
        "IX" to Color(0xFFE04D23),
        "QP" to Color(0xFFFF6A1A),
        "SG" to Color(0xFFD62027),
        "UK" to Color(0xFF562359),
        "EK" to Color(0xFFC8102E),
        "EY" to Color(0xFF8C6E3B),
        "QR" to Color(0xFF5C0632),
        "SQ" to Color(0xFF1B365D),
        "LH" to Color(0xFF05164D),
        "BA" to Color(0xFF075AAA),
        "AF" to Color(0xFF002157),
        "KL" to Color(0xFF00A1DE),
        "UA" to Color(0xFF005DAA),
        "AA" to Color(0xFF0078D2),
        "DL" to Color(0xFF003366),
        "TK" to Color(0xFFC70A0C),
        "QF" to Color(0xFFE40000),
        "CX" to Color(0xFF006564)
    )

    private val fallbackPalette = listOf(
        Color(0xFF1D4E89),
        Color(0xFF0F766E),
        Color(0xFF4338CA),
        Color(0xFF0369A1),
        Color(0xFF6D28D9),
        Color(0xFF1E40AF),
        Color(0xFF0E7490),
        Color(0xFF334155)
    )

    /**
     * Loads the bundled global offline IATA commercial airline names & IATA->ICAO callsign
     * JSON datasets into memory once.
     */
    fun init(context: Context) {
        if (initializedFromAssets) return
        synchronized(this) {
            if (initializedFromAssets) return
            try {
                val jsonText = context.assets.open("iata_airlines.json")
                    .bufferedReader()
                    .use { it.readText() }
                val root = JSONObject(jsonText)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val code = keys.next().trim().uppercase()
                    val name = root.optString(code).trim()
                    if (code.isNotEmpty() && name.isNotEmpty()) {
                        loadedAirlines[code] = name
                    }
                }
            } catch (_: Exception) {
                // Keep core fallback map active if asset read fails
            }
            try {
                val icaoJson = context.assets.open("iata_to_icao_airlines.json")
                    .bufferedReader()
                    .use { it.readText() }
                val root = JSONObject(icaoJson)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val iata = keys.next().trim().uppercase()
                    val icao = root.optString(iata).trim().uppercase()
                    if (iata.isNotEmpty() && icao.isNotEmpty()) {
                        loadedIataToIcao[iata] = icao
                    }
                }
            } catch (_: Exception) {
                // Keep core IATA->ICAO map active if asset read fails
            }
            initializedFromAssets = true
        }
    }

    fun normalizedCode(rawCode: String): String = rawCode.trim().uppercase()

    fun getAirlineName(code: String): String {
        val clean = normalizedCode(code)
        if (clean.isEmpty()) return "Unknown Airline"
        return loadedAirlines[clean]
            ?: coreAirlines[clean]
            ?: "$clean Airlines"
    }

    fun getIcaoCode(iataCode: String): String? {
        val clean = normalizedCode(iataCode)
        if (clean.isEmpty()) return null
        if (clean.length == 3 && clean.all { it.isLetter() }) return clean
        return loadedIataToIcao[clean] ?: coreIataToIcao[clean]
    }

    fun toIcaoCallsign(airlineCode: String, flightNumber: String): String {
        val cleanAirline = normalizedCode(airlineCode)
        val cleanNum = flightNumber.trim().uppercase().trimStart('0').ifEmpty {
            flightNumber.trim().uppercase()
        }
        val icaoPrefix = getIcaoCode(cleanAirline) ?: cleanAirline
        return "$icaoPrefix$cleanNum"
    }

    fun getAccentColor(code: String): Color {
        val clean = normalizedCode(code)
        brandAccents[clean]?.let { return it }
        val hash = clean.fold(0) { acc, c -> (acc * 31 + c.code) and 0x7FFFFFFF }
        return fallbackPalette[hash % fallbackPalette.size]
    }

    /**
     * Exact SHA-256 hash of Google Flights' generic grey airplane tailfin placeholder PNG
     * returned with HTTP 200 OK when gstatic has no official logo for an IATA carrier.
     */
    const val GOOGLE_GENERIC_TAILFIN_SHA256 =
        "b9ffde2bf8c2a7cb9eb6ee601ceece2a477b76157b8256290819c508832952fa"

    /**
     * Returns true if the downloaded bytes match Google Flights' generic grey tailfin placeholder
     * (or are empty), so the loader immediately cascades to MakeMyTrip -> Wego.
     */
    fun isGoogleGenericTailfinBytes(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        return sha256Hex(bytes) == GOOGLE_GENERIC_TAILFIN_SHA256
    }

    internal fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    /**
     * 4-Tier Airline Logo Cascade:
     * 1. Google Flights CDN (70px crisp PNG; generic grey tailfin auto-rejected)
     * 2. MakeMyTrip CDN (primary backup for missing/generic Google logos)
     * 3. Wego CDN (secondary square PNG backup)
     * 4. Duffel Vector SVG (final remote backup)
     */
    fun getLogoCascadeUrls(code: String): List<String> {
        val clean = normalizedCode(code).take(2)
        if (clean.isEmpty()) return emptyList()
        return listOf(
            "https://www.gstatic.com/flights/airline_logos/70px/$clean.png",
            "https://imgak.mmtcdn.com/flights/assets/media/dt/common/icons/$clean.png?v=19",
            "https://assets.wego.com/image/upload/h_240,c_fill,f_png,q_auto:best,g_auto/v20240602/flights/airlines_square/$clean.png",
            "https://assets.duffel.com/img/airlines/for-light-background/full-color-logo/$clean.svg"
        )
    }

    fun getLogoSvgUrl(code: String): String {
        val clean = normalizedCode(code).take(2)
        return "https://assets.duffel.com/img/airlines/for-light-background/full-color-logo/$clean.svg"
    }

    fun getAirportCity(iata: String): String? {
        return AirportDirectory.getCity(iata)
    }

    fun formatCabinName(cabinCode: String): String {
        return when (cabinCode.trim().uppercase()) {
            "F", "A", "P" -> "First"
            "C", "J", "D", "I", "Z" -> "Business"
            "W" -> "Premium Economy"
            "Y" -> "Economy"
            "" -> "Economy"
            else -> "Class ${cabinCode.trim().uppercase()}"
        }
    }
}
