package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class BackupImportSummary(
    val importedCount: Int,
    val skippedDuplicates: Int,
    val totalInFile: Int
)

/**
 * Cross-device JSON flight log export & duplicate-safe import merge.
 * Preserves all flight fields plus cached aircraft registrations, types, and photo metadata.
 */
object FlightBackupManager {

    private const val BACKUP_SCHEMA_VERSION = 2

    fun exportToJson(flights: List<FlightRecord>): String {
        val root = JSONObject().apply {
            put("app", "AeroLog")
            put("schemaVersion", BACKUP_SCHEMA_VERSION)
            put("exportedAtMillis", System.currentTimeMillis())
            put("flightCount", flights.size)
            val array = JSONArray()
            flights.forEach { flight ->
                array.put(
                    JSONObject().apply {
                        put("passengerName", flight.passengerName)
                        put("passengerRaw", flight.passengerRaw)
                        put("pnrCode", flight.pnrCode)
                        put("originAirport", flight.originAirport)
                        put("destinationAirport", flight.destinationAirport)
                        put("airlineCode", flight.airlineCode)
                        put("flightNumber", flight.flightNumber)
                        put("julianDay", flight.julianDay)
                        put("flightYear", flight.flightYear)
                        put("cabinCode", flight.cabinCode)
                        put("seatNumber", flight.seatNumber)
                        put("rawBcbp", flight.rawBcbp)
                        put("notes", flight.notes)
                        put("loggedAtMillis", flight.loggedAtMillis)
                        put("aircraftRegistration", flight.aircraftRegistration)
                        put("aircraftType", flight.aircraftType)
                        put("aircraftOperator", flight.aircraftOperator)
                        put("aircraftPhotoUrl", flight.aircraftPhotoUrl)
                        put("aircraftPhotographer", flight.aircraftPhotographer)
                        put("aircraftPhotoSource", flight.aircraftPhotoSource)
                    }
                )
            }
            put("flights", array)
        }
        return root.toString(2)
    }

    fun parseBackupJson(jsonText: String): List<FlightRecord> {
        val trimmed = jsonText.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            root.optJSONArray("flights")
                ?: throw IllegalArgumentException("Backup file is missing a 'flights' list.")
        }

        val parsed = mutableListOf<FlightRecord>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val origin = obj.optString("originAirport").trim().uppercase(Locale.US)
            val dest = obj.optString("destinationAirport").trim().uppercase(Locale.US)
            if (origin.length != 3 || dest.length != 3) continue

            parsed.add(
                FlightRecord(
                    id = 0L, // Let Room auto-generate fresh local IDs
                    passengerName = obj.optString("passengerName", "Passenger").ifBlank { "Passenger" },
                    passengerRaw = obj.optString("passengerRaw", ""),
                    pnrCode = obj.optString("pnrCode", "—").ifBlank { "—" }.uppercase(Locale.US),
                    originAirport = origin,
                    destinationAirport = dest,
                    airlineCode = obj.optString("airlineCode", "").trim().uppercase(Locale.US),
                    flightNumber = obj.optString("flightNumber", "—").trim().ifBlank { "—" },
                    julianDay = obj.optInt("julianDay", 1).coerceIn(1, 366),
                    flightYear = obj.optInt("flightYear", BcbpParser.currentYear()).coerceIn(1970, 2100),
                    cabinCode = obj.optString("cabinCode", "Y").trim().uppercase(Locale.US).ifBlank { "Y" },
                    seatNumber = obj.optString("seatNumber", "—").trim().uppercase(Locale.US).ifBlank { "—" },
                    rawBcbp = obj.optString("rawBcbp", ""),
                    notes = obj.optString("notes", ""),
                    loggedAtMillis = obj.optLong("loggedAtMillis", System.currentTimeMillis()),
                    aircraftRegistration = obj.optString("aircraftRegistration", "").trim().uppercase(Locale.US),
                    aircraftType = obj.optString("aircraftType", "").trim(),
                    aircraftOperator = obj.optString("aircraftOperator", "").trim(),
                    aircraftPhotoUrl = obj.optString("aircraftPhotoUrl", "").trim(),
                    aircraftPhotographer = obj.optString("aircraftPhotographer", "").trim(),
                    aircraftPhotoSource = obj.optString("aircraftPhotoSource", "").trim()
                )
            )
        }
        return parsed
    }

    /**
     * Duplicate-matching key based on PNR + flight number + ISO date (YYYY-MM-DD).
     * If PNR is absent ("—"), falls back to airline + flight number + route + ISO date.
     */
    fun dedupeKey(flight: FlightRecord): String {
        val cleanPnr = flight.pnrCode.trim().uppercase(Locale.US).replace("—", "")
        val cleanFlightNum = BcbpParser.trimLeadingZeros(flight.flightNumber).uppercase(Locale.US)
        val date = flight.isoDate
        return if (cleanPnr.isNotEmpty()) {
            "$cleanPnr|$cleanFlightNum|$date"
        } else {
            "${flight.airlineCode.trim().uppercase(Locale.US)}|$cleanFlightNum|${flight.originAirport}|${flight.destinationAirport}|$date"
        }
    }

    fun filterNewFlights(
        existing: List<FlightRecord>,
        incoming: List<FlightRecord>
    ): Pair<List<FlightRecord>, Int> {
        val seenKeys = existing.map { dedupeKey(it) }.toMutableSet()
        val toInsert = mutableListOf<FlightRecord>()
        var skipped = 0
        for (flight in incoming) {
            val key = dedupeKey(flight)
            if (seenKeys.add(key)) {
                toInsert.add(flight)
            } else {
                skipped++
            }
        }
        return toInsert to skipped
    }
}
