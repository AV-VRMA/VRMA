package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class AircraftLookupResult(
    val registration: String,
    val aircraftType: String,
    val operatorName: String,
    val photoUrl: String,
    val photographer: String,
    val photoSource: String
)

/**
 * 100% keyless multi-source aircraft registration & real plane photo pipeline:
 * 1. Airplanes.live + ADSB.lol keyless ADS-B v2 callsign API (https://api.airplanes.live/v2/callsign/{ICAO})
 * 2. ADSBDB keyless callsign & aircraft API (https://api.adsbdb.com/v0/callsign/{ICAO} & /v0/aircraft/{REG_OR_HEX})
 * 3. OpenSky historical departures (48h UTC window -> icao24 hex -> ADSBDB)
 * 4. Flightradar24 public flight history JSON (date-matched registration & aircraft sub-type)
 * 5. Real Plane Photo Auto-Grab on registration:
 *    - Planespotters.net (https://api.planespotters.net/pub/photos/reg/{REG})
 *    - Wikimedia Commons (exact tail first, then "{AIRLINE_NAME} {AIRCRAFT_MODEL}" fallback, 800px thumb)
 */
object AircraftLookupService {

    internal val sharedHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    internal const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val APP_USER_AGENT = "AeroLog-Android/2.3 (FlightLogbook; contact@aerolog.app)"

    // Common ICAO aircraft type codes -> human-readable aircraft names
    private val icaoTypeNames: Map<String, String> = mapOf(
        "A20N" to "Airbus A320neo", "A21N" to "Airbus A321neo", "A320" to "Airbus A320",
        "A321" to "Airbus A321", "A319" to "Airbus A319", "A19N" to "Airbus A319neo",
        "A332" to "Airbus A330-200", "A333" to "Airbus A330-300", "A339" to "Airbus A330-900neo",
        "A359" to "Airbus A350-900", "A35K" to "Airbus A350-1000", "A388" to "Airbus A380-800",
        "BCS1" to "Airbus A220-100", "BCS3" to "Airbus A220-300",
        "B38M" to "Boeing 737 MAX 8", "B39M" to "Boeing 737 MAX 9", "B738" to "Boeing 737-800",
        "B737" to "Boeing 737-700", "B739" to "Boeing 737-900", "B77W" to "Boeing 777-300ER",
        "B772" to "Boeing 777-200", "B77L" to "Boeing 777-200LR", "B788" to "Boeing 787-8 Dreamliner",
        "B789" to "Boeing 787-9 Dreamliner", "B78X" to "Boeing 787-10 Dreamliner",
        "B744" to "Boeing 747-400", "B748" to "Boeing 747-8", "B763" to "Boeing 767-300",
        "AT76" to "ATR 72-600", "AT75" to "ATR 72-500", "DH8D" to "De Havilland Dash 8-400",
        "E190" to "Embraer E190", "E195" to "Embraer E195", "E295" to "Embraer E195-E2",
        "E75L" to "Embraer E175", "CRJ9" to "Bombardier CRJ900"
    )

    fun toIcaoCallsign(airlineCode: String, flightNumber: String): String {
        return AirlineDirectory.toIcaoCallsign(airlineCode, flightNumber)
    }

    fun toAirportIcao(iataCode: String): String? {
        return AirportDirectory.getIcao(iataCode)
    }

    private const val PAST_DAYS_AUTO_WINDOW = 7L

    /**
     * Returns true when [isoDate] (YYYY-MM-DD) falls within the past 7 days
     * (including up to +1 day ahead for UTC/local timezone differences).
     */
    fun isWithinPast7Days(
        isoDate: String,
        nowUtcMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val middayUtcSec = parseIsoDateMiddayUtc(isoDate)
        if (middayUtcSec <= 0L) return false
        val nowSec = nowUtcMillis / 1000L
        val diffSeconds = nowSec - middayUtcSec
        // Allow up to 36h ahead (timezone/today) and up to 7.5 days in the past
        val minDiff = -36L * 3600L
        val maxDiff = (PAST_DAYS_AUTO_WINDOW * 86_400L) + 12L * 3600L
        return diffSeconds in minDiff..maxDiff
    }

    suspend fun lookupForFlight(
        airlineCode: String,
        flightNumber: String,
        originAirport: String,
        isoDate: String,
        destinationAirport: String = "",
        existingRegistration: String = ""
    ): AircraftLookupResult? = withContext(Dispatchers.IO) {
        val cleanAirline = airlineCode.trim().uppercase(Locale.US)
        val cleanFlightNum = flightNumber.trim().uppercase(Locale.US)
        val cleanOrigin = originAirport.trim().uppercase(Locale.US)
        val cleanDest = destinationAirport.trim().uppercase(Locale.US)
        val airlineName = AirlineDirectory.getAirlineName(cleanAirline)

        var resolvedReg = existingRegistration.trim().uppercase(Locale.US)
        var resolvedModel = ""
        var resolvedOperator = airlineName
        var resolvedPhotoUrl = ""
        var resolvedPhotographer = ""

        // If user already has or entered a tail registration, fetch real aircraft photo & specs immediately (any date)
        if (resolvedReg.isNotEmpty()) {
            return@withContext lookupByRegistrationInternal(
                registration = resolvedReg,
                fallbackType = resolvedModel,
                fallbackOperator = resolvedOperator,
                fallbackPhotoUrl = resolvedPhotoUrl,
                fallbackPhotographer = resolvedPhotographer
            )
        }

        val hasFlightDesignator = cleanAirline.isNotBlank() && cleanFlightNum.isNotBlank() && cleanFlightNum != "—"
        if (!hasFlightDesignator) return@withContext null

        // Auto-tail lookup only runs for flights within the past 7 days; older flights prompt for manual entry
        if (!isWithinPast7Days(isoDate)) {
            return@withContext null
        }

        // Primary background source: Flightradar24 7-day history (+ Airplanes.live & OpenSky backup in parallel)
        coroutineScope {
            val fr24Deferred = async {
                withTimeoutOrNull(8_500L) {
                    fetchFromFlightradar24(
                        airlineCode = cleanAirline,
                        flightNumber = cleanFlightNum,
                        originAirport = cleanOrigin,
                        destinationAirport = cleanDest,
                        isoDate = isoDate
                    )
                }
            }
            val adsbLiveDeferred = async {
                withTimeoutOrNull(5_000L) {
                    fetchFromLiveAdsbCallsign(cleanAirline, cleanFlightNum)
                }
            }
            val openSkyDeferred = async {
                withTimeoutOrNull(6_500L) {
                    fetchFromOpenSkyAndAdsbdb(
                        airlineCode = cleanAirline,
                        flightNumber = cleanFlightNum,
                        originAirport = cleanOrigin,
                        destinationAirport = cleanDest,
                        isoDate = isoDate
                    )
                }
            }

            val fr24 = fr24Deferred.await()
            val adsbLive = adsbLiveDeferred.await()
            val openSky = openSkyDeferred.await()

            // Priority 1: Flightradar24 exact date-matched flight (past 7 days)
            if (fr24 != null) {
                if (fr24.registration.isNotBlank()) resolvedReg = fr24.registration
                if (fr24.aircraftModel.isNotBlank()) resolvedModel = fr24.aircraftModel
                if (fr24.photoUrl.isNotBlank()) {
                    resolvedPhotoUrl = fr24.photoUrl
                    resolvedPhotographer = fr24.photographer
                }
            }
            // Priority 2: OpenSky historical departure (within 48h window)
            if (openSky != null) {
                if (resolvedReg.isBlank() && openSky.registration.isNotBlank()) {
                    resolvedReg = openSky.registration
                }
                if (resolvedModel.isBlank() && openSky.aircraftType.isNotBlank()) {
                    resolvedModel = openSky.aircraftType
                }
                if (resolvedPhotoUrl.isBlank() && openSky.photoUrl.isNotBlank()) {
                    resolvedPhotoUrl = openSky.photoUrl
                }
            }
            // Priority 3: Live ADS-B callsign (Airplanes.live / ADSB.lol) for today/recent flights
            if (adsbLive != null) {
                if (resolvedReg.isBlank() && adsbLive.first.isNotBlank()) {
                    resolvedReg = adsbLive.first
                }
                if (resolvedModel.isBlank() && adsbLive.second.isNotBlank()) {
                    resolvedModel = adsbLive.second
                }
            }
        }

        // Once tail registration is found from Flightradar24, pull real plane photos from Planespotters + Wikimedia
        if (resolvedReg.isNotEmpty()) {
            return@withContext lookupByRegistrationInternal(
                registration = resolvedReg,
                fallbackType = resolvedModel,
                fallbackOperator = resolvedOperator,
                fallbackPhotoUrl = resolvedPhotoUrl,
                fallbackPhotographer = resolvedPhotographer
            )
        }

        null
    }

    suspend fun lookupByRegistration(
        registration: String,
        fallbackOperator: String = ""
    ): AircraftLookupResult? = withContext(Dispatchers.IO) {
        val clean = registration.trim().uppercase(Locale.US)
        if (clean.length < 3) return@withContext null
        lookupByRegistrationInternal(
            registration = clean,
            fallbackType = "",
            fallbackOperator = fallbackOperator,
            fallbackPhotoUrl = "",
            fallbackPhotographer = ""
        )
    }

    private suspend fun lookupByRegistrationInternal(
        registration: String,
        fallbackType: String,
        fallbackOperator: String,
        fallbackPhotoUrl: String,
        fallbackPhotographer: String
    ): AircraftLookupResult = coroutineScope {
        // Fetch ADSBDB specs, Planespotters tail photo, and Wikimedia Commons tail photo in parallel
        val adsbDeferred = async { fetchAdsbdbAircraft(registration) }
        val planespottersDeferred = async { fetchPlanespottersPhoto(registration) }
        val wikiTailDeferred = async { fetchWikimediaAircraftPhoto(registration) }

        val adsb = adsbDeferred.await()
        val planespotters = planespottersDeferred.await()
        val wikiTail = wikiTailDeferred.await()

        val finalType = adsb?.aircraftType?.ifBlank { fallbackType } ?: fallbackType
        val finalOperator = adsb?.operatorName?.ifBlank { fallbackOperator } ?: fallbackOperator

        var finalPhotoUrl = planespotters?.photoUrl.orEmpty()
        var finalPhotographer = planespotters?.photographer.orEmpty()
        var finalPhotoSource = planespotters?.link.orEmpty()

        if (finalPhotoUrl.isBlank() && wikiTail != null) {
            finalPhotoUrl = wikiTail.photoUrl
            finalPhotographer = wikiTail.photographer
            finalPhotoSource = wikiTail.sourceUrl
        }

        if (finalPhotoUrl.isBlank() && fallbackPhotoUrl.isNotBlank()) {
            finalPhotoUrl = fallbackPhotoUrl
            finalPhotographer = fallbackPhotographer
        }

        if (finalPhotoUrl.isBlank() && !adsb?.photoUrl.isNullOrBlank()) {
            finalPhotoUrl = adsb!!.photoUrl
        }

        // If no exact-tail photo exists anywhere, pull "{AIRLINE_NAME} {AIRCRAFT_MODEL}" from Wikimedia Commons
        if (finalPhotoUrl.isBlank()) {
            val fallbackQuery = when {
                finalOperator.isNotBlank() && finalType.isNotBlank() -> "$finalOperator $finalType"
                finalType.isNotBlank() -> finalType
                finalOperator.isNotBlank() -> "$finalOperator aircraft"
                else -> ""
            }
            val wikiModel = if (fallbackQuery.isNotBlank()) {
                fetchWikimediaAircraftPhoto(fallbackQuery)
                    ?: if (finalOperator.isNotBlank()) fetchWikimediaAircraftPhoto("$finalOperator aircraft") else null
            } else {
                null
            }
            if (wikiModel != null) {
                finalPhotoUrl = wikiModel.photoUrl
                finalPhotographer = wikiModel.photographer
                finalPhotoSource = wikiModel.sourceUrl
            }
        }

        AircraftLookupResult(
            registration = registration,
            aircraftType = finalType,
            operatorName = finalOperator,
            photoUrl = finalPhotoUrl,
            photographer = finalPhotographer,
            photoSource = finalPhotoSource
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Source 1: Airplanes.live & ADSB.lol Keyless Live Callsign API
    // ─────────────────────────────────────────────────────────────────────────

    private fun fetchFromLiveAdsbCallsign(
        airlineCode: String,
        flightNumber: String
    ): Pair<String, String>? {
        val cleanNum = flightNumber.trim().uppercase(Locale.US).trimStart('0').ifEmpty {
            flightNumber.trim().uppercase(Locale.US)
        }
        val icaoCallsign = toIcaoCallsign(airlineCode, cleanNum)
        val callsigns = listOf(icaoCallsign, "$airlineCode$cleanNum").distinct()

        for (cs in callsigns) {
            val encoded = URLEncoder.encode(cs, "UTF-8")
            val endpoints = listOf(
                "https://api.airplanes.live/v2/callsign/$encoded",
                "https://api.adsb.lol/v2/callsign/$encoded"
            )
            for (url in endpoints) {
                val body = executeGet(url, APP_USER_AGENT) ?: continue
                try {
                    val root = JSONObject(body)
                    val ac = root.optJSONArray("ac") ?: continue
                    if (ac.length() == 0) continue
                    val first = ac.getJSONObject(0)
                    val reg = first.optString("r").trim().uppercase(Locale.US)
                    val typeCode = first.optString("t").trim().uppercase(Locale.US)
                    val typeName = icaoTypeNames[typeCode] ?: typeCode
                    if (reg.length >= 4) {
                        return reg to typeName
                    }
                } catch (_: Exception) {
                    // Try next endpoint
                }
            }
        }
        return null
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Source 2: ADSBDB Keyless Callsign Lookup (https://api.adsbdb.com/v0/callsign/{ICAO})
    // ─────────────────────────────────────────────────────────────────────────

    private fun fetchFromAdsbdbCallsign(
        airlineCode: String,
        flightNumber: String
    ): AdsbdbInfo? {
        val icaoCallsign = toIcaoCallsign(airlineCode, flightNumber)
        val encoded = URLEncoder.encode(icaoCallsign, "UTF-8")
        val body = executeGet("https://api.adsbdb.com/v0/callsign/$encoded", APP_USER_AGENT)
            ?: return null
        return try {
            val root = JSONObject(body)
            val responseObj = root.optJSONObject("response") ?: return null
            val aircraft = responseObj.optJSONObject("aircraft")
                ?: responseObj.optJSONObject("flightroute")?.optJSONObject("aircraft")
                ?: return null

            val reg = aircraft.optString("registration").trim().uppercase(Locale.US)
                .takeIf { it != "NULL" && it.length >= 3 }.orEmpty()
            val modeS = aircraft.optString("mode_s").trim()
                .takeIf { it != "null" && it.length == 6 }.orEmpty()
            val manufacturer = aircraft.optString("manufacturer").trim()
                .takeIf { it != "null" }.orEmpty()
            val type = aircraft.optString("type").trim()
                .takeIf { it != "null" }.orEmpty()
            val fullType = when {
                manufacturer.isNotEmpty() && type.isNotEmpty() && !type.startsWith(manufacturer, ignoreCase = true) ->
                    "$manufacturer $type"
                type.isNotEmpty() -> type
                else -> manufacturer
            }
            val owner = aircraft.optString("registered_owner").trim()
                .takeIf { it != "null" }.orEmpty()
            val photo = aircraft.optString("url_photo").takeIf { it.startsWith("http") }
                ?: aircraft.optString("url_photo_thumbnail").takeIf { it.startsWith("http") }
                ?: ""

            if (reg.isNotBlank()) {
                AdsbdbInfo(reg, fullType, owner, photo)
            } else if (modeS.isNotBlank()) {
                fetchAdsbdbAircraft(modeS)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Source 3: OpenSky Historical Departures (48h window) + ADSBDB icao24 hex
    // ─────────────────────────────────────────────────────────────────────────

    private data class OpenSkyResolvedAircraft(
        val registration: String,
        val aircraftType: String,
        val operatorName: String,
        val photoUrl: String
    )

    private fun fetchFromOpenSkyAndAdsbdb(
        airlineCode: String,
        flightNumber: String,
        originAirport: String,
        destinationAirport: String,
        isoDate: String
    ): OpenSkyResolvedAircraft? {
        val originIcao = toAirportIcao(originAirport) ?: return null
        val destIcao = toAirportIcao(destinationAirport)
        val middayUtc = parseIsoDateMiddayUtc(isoDate)
        if (middayUtc <= 0L) return null

        val dayStartUnix = middayUtc - 24L * 3600L
        val dayEndUnix = middayUtc + 24L * 3600L

        val url = "https://opensky-network.org/api/flights/departure" +
            "?airport=${URLEncoder.encode(originIcao, "UTF-8")}" +
            "&begin=$dayStartUnix&end=$dayEndUnix"

        val body = executeGet(
            url = url,
            userAgent = APP_USER_AGENT,
            extraHeaders = mapOf("Accept" to "application/json")
        ) ?: return null

        val icao24Hex = parseOpenSkyDeparturesJson(
            jsonBody = body,
            airlineCode = airlineCode,
            flightNumber = flightNumber,
            destIcao = destIcao,
            targetMiddayUtc = middayUtc
        ) ?: return null

        val adsbInfo = fetchAdsbdbAircraft(icao24Hex) ?: return null
        if (adsbInfo.registration.isBlank()) return null

        return OpenSkyResolvedAircraft(
            registration = adsbInfo.registration,
            aircraftType = adsbInfo.aircraftType,
            operatorName = adsbInfo.operatorName,
            photoUrl = adsbInfo.photoUrl
        )
    }

    internal data class OpenSkyDepartureEntry(
        val icao24: String,
        val callsign: String,
        val firstSeen: Long,
        val estArrivalAirport: String
    )

    internal fun parseOpenSkyDeparturesJson(
        jsonBody: String,
        airlineCode: String,
        flightNumber: String,
        destIcao: String?,
        targetMiddayUtc: Long
    ): String? {
        return try {
            val array = JSONArray(jsonBody)
            if (array.length() == 0) return null
            val entries = ArrayList<OpenSkyDepartureEntry>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                entries.add(
                    OpenSkyDepartureEntry(
                        icao24 = item.optString("icao24"),
                        callsign = item.optString("callsign"),
                        firstSeen = item.optLong("firstSeen", targetMiddayUtc),
                        estArrivalAirport = item.optString("estArrivalAirport")
                    )
                )
            }
            selectBestOpenSkyHex(
                entries = entries,
                airlineCode = airlineCode,
                flightNumber = flightNumber,
                destIcao = destIcao,
                targetMiddayUtc = targetMiddayUtc
            )
        } catch (_: Exception) {
            null
        }
    }

    internal fun selectBestOpenSkyHex(
        entries: List<OpenSkyDepartureEntry>,
        airlineCode: String,
        flightNumber: String,
        destIcao: String?,
        targetMiddayUtc: Long
    ): String? {
        if (entries.isEmpty()) return null

        val cleanAirline = airlineCode.trim().uppercase(Locale.US)
        val cleanNumNoZero = flightNumber.trim().uppercase(Locale.US).trimStart('0').ifEmpty {
            flightNumber.trim().uppercase(Locale.US)
        }
        val icaoPrefix = AirlineDirectory.getIcaoCode(cleanAirline)

        var bestHex: String? = null
        var bestScore = Long.MAX_VALUE

        for (entry in entries) {
            val rawCallsign = entry.callsign.trim().uppercase(Locale.US)
            if (rawCallsign.isBlank()) continue

            if (!callsignMatchesFlight(rawCallsign, cleanAirline, icaoPrefix, cleanNumNoZero)) {
                continue
            }

            val hex = entry.icao24.trim().lowercase(Locale.US)
            if (hex.length != 6) continue

            val arrivalIcao = entry.estArrivalAirport.trim().uppercase(Locale.US)
            val routePenalty = if (!destIcao.isNullOrBlank() && arrivalIcao.isNotBlank() && arrivalIcao != destIcao) {
                18L * 3600L
            } else {
                0L
            }
            val score = abs(entry.firstSeen - targetMiddayUtc) + routePenalty
            if (score < bestScore) {
                bestScore = score
                bestHex = hex
            }
        }
        return bestHex
    }

    internal fun callsignMatchesFlight(
        callsign: String,
        iataAirline: String,
        icaoAirline: String?,
        flightNumNoLeadingZero: String
    ): Boolean {
        val cs = callsign.trim().uppercase(Locale.US)
        if (flightNumNoLeadingZero.isBlank()) return false

        val prefixes = buildList {
            if (!icaoAirline.isNullOrBlank()) add(icaoAirline)
            if (iataAirline.isNotBlank()) add(iataAirline)
        }

        for (prefix in prefixes) {
            if (cs.startsWith(prefix)) {
                val suffix = cs.removePrefix(prefix).trim()
                val suffixNoZero = suffix.trimStart('0').ifEmpty { suffix }
                if (suffixNoZero == flightNumNoLeadingZero) {
                    return true
                }
            }
        }
        return false
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Source 4: Flightradar24 Public Flight History
    // ─────────────────────────────────────────────────────────────────────────

    private data class Fr24Match(
        val registration: String,
        val aircraftModel: String,
        val photoUrl: String,
        val photographer: String
    )

    private fun fetchFromFlightradar24(
        airlineCode: String,
        flightNumber: String,
        originAirport: String,
        destinationAirport: String,
        isoDate: String
    ): Fr24Match? {
        val cleanNum = flightNumber.trim().uppercase(Locale.US).trimStart('0').ifEmpty {
            flightNumber.trim().uppercase(Locale.US)
        }
        val queries = listOf(
            "$airlineCode$cleanNum",
            toIcaoCallsign(airlineCode, cleanNum)
        ).distinct()

        for (rawQuery in queries) {
            val match = queryFlightradar24Single(
                rawQuery = rawQuery,
                originAirport = originAirport,
                destinationAirport = destinationAirport,
                isoDate = isoDate
            )
            if (match != null && match.registration.isNotBlank()) {
                return match
            }
        }
        return null
    }

    private fun queryFlightradar24Single(
        rawQuery: String,
        originAirport: String,
        destinationAirport: String,
        isoDate: String
    ): Fr24Match? {
        val query = URLEncoder.encode(rawQuery, "UTF-8")
        val url = "https://api.flightradar24.com/common/v1/flight/list.json?query=$query&fetchBy=flight&page=1&limit=25"
        val body = executeGet(
            url = url,
            userAgent = BROWSER_USER_AGENT,
            extraHeaders = mapOf(
                "Accept" to "application/json",
                "Origin" to "https://www.flightradar24.com",
                "Referer" to "https://www.flightradar24.com/"
            )
        ) ?: return null

        return try {
            val root = JSONObject(body)
            val data = root.optJSONObject("result")
                ?.optJSONObject("response")
                ?.optJSONArray("data")
                ?: return null
            if (data.length() == 0) return null

            val targetEpochSec = parseIsoDateMiddayUtc(isoDate)
            var bestDateMatch: Fr24Match? = null
            var bestDateDelta = Long.MAX_VALUE
            var fallbackModel = ""
            var fallbackReg = ""
            var fallbackPhoto = ""
            var fallbackPhotographer = ""

            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val aircraft = item.optJSONObject("aircraft")
                val reg = aircraft?.optString("registration")?.trim()?.uppercase(Locale.US).orEmpty()
                    .takeIf { it != "NULL" && it.length >= 4 }
                    .orEmpty()
                val modelObj = aircraft?.optJSONObject("model")
                val modelText = modelObj?.optString("text")?.trim().orEmpty()
                    .takeIf { it != "NULL" && it.isNotBlank() }
                    ?: icaoTypeNames[modelObj?.optString("code")?.trim()?.uppercase(Locale.US).orEmpty()].orEmpty()

                val imagesObj = aircraft?.optJSONObject("images")
                val imgArray = imagesObj?.optJSONArray("large")
                    ?: imagesObj?.optJSONArray("medium")
                    ?: imagesObj?.optJSONArray("thumbnails")
                val firstImg = imgArray?.optJSONObject(0)
                val imgSrc = firstImg?.optString("src")?.trim().orEmpty()
                    .takeIf { it.startsWith("http") }.orEmpty()
                val imgCredit = firstImg?.optString("copyright")?.trim().orEmpty()

                val originIata = item.optJSONObject("airport")
                    ?.optJSONObject("origin")
                    ?.optJSONObject("code")
                    ?.optString("iata")?.trim()?.uppercase(Locale.US).orEmpty()
                val destIata = item.optJSONObject("airport")
                    ?.optJSONObject("destination")
                    ?.optJSONObject("code")
                    ?.optString("iata")?.trim()?.uppercase(Locale.US).orEmpty()

                val routeMatches = (originAirport.isBlank() || originIata == originAirport) &&
                    (destinationAirport.isBlank() || destIata == destinationAirport)

                if (fallbackModel.isBlank() && modelText.isNotBlank() && routeMatches) {
                    fallbackModel = modelText
                }
                if (fallbackModel.isBlank() && modelText.isNotBlank()) {
                    fallbackModel = modelText
                }
                if (fallbackReg.isBlank() && reg.isNotBlank() && routeMatches) {
                    fallbackReg = reg
                    fallbackPhoto = imgSrc
                    fallbackPhotographer = imgCredit
                }

                val timeObj = item.optJSONObject("time")
                val depEpoch = timeObj?.optJSONObject("real")?.optLong("departure", 0L)?.takeIf { it > 0L }
                    ?: timeObj?.optJSONObject("scheduled")?.optLong("departure", 0L)?.takeIf { it > 0L }
                    ?: 0L

                if (targetEpochSec > 0L && depEpoch > 0L && reg.isNotBlank()) {
                    val delta = abs(depEpoch - targetEpochSec)
                    val routeBonus = if (routeMatches) 0L else 12 * 3600L
                    if (delta <= 36 * 3600L && (delta + routeBonus) < bestDateDelta) {
                        bestDateDelta = delta + routeBonus
                        bestDateMatch = Fr24Match(
                            registration = reg,
                            aircraftModel = modelText,
                            photoUrl = imgSrc,
                            photographer = imgCredit
                        )
                    }
                }
            }

            if (bestDateMatch != null) {
                bestDateMatch
            } else if (fallbackModel.isNotBlank() || fallbackReg.isNotBlank()) {
                val nowSec = System.currentTimeMillis() / 1000L
                val isRecentFlight = targetEpochSec > 0L && abs(nowSec - targetEpochSec) <= 14L * 86400L
                Fr24Match(
                    registration = if (isRecentFlight) fallbackReg else "",
                    aircraftModel = fallbackModel,
                    photoUrl = fallbackPhoto,
                    photographer = fallbackPhotographer
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseIsoDateMiddayUtc(isoDate: String): Long {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = sdf.parse(isoDate) ?: return 0L
            (date.time / 1000L) + 12L * 3600L
        } catch (_: Exception) {
            0L
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Source 5: ADSBDB Aircraft Specs (accepts EITHER icao24 hex OR tail reg)
    // ─────────────────────────────────────────────────────────────────────────

    private data class AdsbdbInfo(
        val registration: String,
        val aircraftType: String,
        val operatorName: String,
        val photoUrl: String
    )

    private fun fetchAdsbdbAircraft(regOrIcao24: String): AdsbdbInfo? {
        val encoded = URLEncoder.encode(regOrIcao24.trim(), "UTF-8")
        val body = executeGet("https://api.adsbdb.com/v0/aircraft/$encoded", APP_USER_AGENT)
            ?: return null
        return try {
            val root = JSONObject(body)
            val responseObj = root.optJSONObject("response") ?: return null
            val aircraft = responseObj.optJSONObject("aircraft") ?: return null
            val reg = aircraft.optString("registration").trim().uppercase(Locale.US)
                .takeIf { it != "NULL" && it.length >= 3 }
                .orEmpty()
            val manufacturer = aircraft.optString("manufacturer").trim()
                .takeIf { it != "null" }.orEmpty()
            val type = aircraft.optString("type").trim()
                .takeIf { it != "null" }.orEmpty()
            val fullType = when {
                manufacturer.isNotEmpty() && type.isNotEmpty() && !type.startsWith(manufacturer, ignoreCase = true) ->
                    "$manufacturer $type"
                type.isNotEmpty() -> type
                else -> manufacturer
            }
            val owner = aircraft.optString("registered_owner").trim()
                .takeIf { it != "null" }.orEmpty()
            val photo = aircraft.optString("url_photo").takeIf { it.startsWith("http") }
                ?: aircraft.optString("url_photo_thumbnail").takeIf { it.startsWith("http") }
                ?: ""
            AdsbdbInfo(
                registration = reg,
                aircraftType = fullType,
                operatorName = owner,
                photoUrl = photo
            )
        } catch (_: Exception) {
            null
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Source 6: Real Plane Photos (Planespotters.net + Wikimedia Commons)
    // ─────────────────────────────────────────────────────────────────────────

    private data class PlanespottersPhoto(
        val photoUrl: String,
        val photographer: String,
        val link: String
    )

    private fun fetchPlanespottersPhoto(registration: String): PlanespottersPhoto? {
        val encoded = URLEncoder.encode(registration, "UTF-8")
        val body = executeGet(
            "https://api.planespotters.net/pub/photos/reg/$encoded",
            APP_USER_AGENT
        ) ?: return null

        return try {
            val root = JSONObject(body)
            val photos = root.optJSONArray("photos") ?: return null
            if (photos.length() == 0) return null
            val first = photos.getJSONObject(0)
            val thumbLarge = first.optJSONObject("thumbnail_large")?.optString("src").orEmpty()
            val thumbSmall = first.optJSONObject("thumbnail")?.optString("src").orEmpty()
            val src = thumbLarge.ifBlank { thumbSmall }
            if (!src.startsWith("http")) return null

            PlanespottersPhoto(
                photoUrl = src,
                photographer = first.optString("photographer").trim(),
                link = first.optString("link").trim()
            )
        } catch (_: Exception) {
            null
        }
    }

    private data class WikimediaPhoto(
        val photoUrl: String,
        val photographer: String,
        val sourceUrl: String
    )

    private fun fetchWikimediaAircraftPhoto(searchQuery: String): WikimediaPhoto? {
        val cleanQuery = searchQuery.trim()
        if (cleanQuery.length < 3) return null
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val url = "https://commons.wikimedia.org/w/api.php" +
            "?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=8" +
            "&prop=imageinfo&iiprop=url|mime|size|extmetadata&iiurlwidth=800&format=json"

        val body = executeGet(url, APP_USER_AGENT) ?: return null
        return try {
            val pages = JSONObject(body)
                .optJSONObject("query")
                ?.optJSONObject("pages")
                ?: return null

            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val title = page.optString("title").lowercase(Locale.US)
                if (title.contains("logo") || title.contains("icon") || title.contains("map") ||
                    title.contains("seat") || title.contains("flag") || title.contains("diagram")
                ) {
                    continue
                }
                val infoArr = page.optJSONArray("imageinfo") ?: continue
                val info = infoArr.optJSONObject(0) ?: continue
                val mime = info.optString("mime").lowercase(Locale.US)
                if (mime != "image/jpeg" && mime != "image/png" && mime != "image/webp") continue

                val width = info.optInt("width", 0)
                val height = info.optInt("height", 0)
                if (width < 400 || height < 240) continue

                val thumbUrl = info.optString("thumburl").takeIf { it.startsWith("http") }
                    ?: info.optString("url").takeIf { it.startsWith("http") }
                    ?: continue

                val rawArtist = info.optJSONObject("extmetadata")
                    ?.optJSONObject("Artist")
                    ?.optString("value")
                    .orEmpty()
                val cleanArtist = rawArtist
                    .replace(Regex("<[^>]*>"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(48)

                return WikimediaPhoto(
                    photoUrl = thumbUrl,
                    photographer = cleanArtist.ifBlank { "Wikimedia Commons" },
                    sourceUrl = info.optString("descriptionurl").trim()
                )
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun executeGet(
        url: String,
        userAgent: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): String? {
        return try {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }

            sharedHttpClient.newCall(builder.build()).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
