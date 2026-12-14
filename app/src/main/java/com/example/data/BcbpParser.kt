package com.example.data

import java.util.Calendar
import java.util.Locale

data class ParsedBoardingPass(
    val passengerName: String,
    val passengerRaw: String,
    val pnrCode: String,
    val originAirport: String,
    val destinationAirport: String,
    val airlineCode: String,
    val flightNumber: String,
    val julianDay: Int,
    val cabinCode: String,
    val cabinLabel: String,
    val seatNumber: String,
    val rawBcbp: String
)

sealed class BcbpParseResult {
    data class Success(val pass: ParsedBoardingPass) : BcbpParseResult()
    data class Error(val reason: String) : BcbpParseResult()
}

object BcbpParser {

    private val monthNamesShort = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    private val monthNamesFull = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    /**
     * Parses an IATA Resolution 792 BCBP PDF417 barcode string using exact fixed character positions:
     * - Passenger Name: index 2 to 22 (trim spaces, split LAST/FIRST)
     * - PNR Code: index 23 to 30 (trim spaces)
     * - Origin Airport: index 30 to 33
     * - Destination Airport: index 33 to 36
     * - Airline Code: index 36 to 39 (trim spaces)
     * - Flight Number: index 39 to 44 (trim leading zeros/spaces)
     * - Julian Date: index 44 to 47 (3-digit day-of-year 001..366)
     * - Cabin Class: index 47 (F=First, C/J=Business, Y=Economy)
     * - Seat Number: index 48 to 52 (trim leading zeros)
     */
    fun parse(rawInput: String): BcbpParseResult {
        val raw = rawInput.replace("\r", "").replace("\n", "")
        if (raw.length < 48) {
            return BcbpParseResult.Error(
                "Barcode is too short (${raw.length} chars). Expected a standard IATA boarding pass PDF417 payload."
            )
        }

        // Fixed-position slices
        val passengerSlice = raw.substring(2, 22).trim()
        val passengerName = formatPassengerName(passengerSlice)

        val pnrCode = raw.substring(23, 30).trim().uppercase(Locale.US)
        val originAirport = raw.substring(30, 33).trim().uppercase(Locale.US)
        val destinationAirport = raw.substring(33, 36).trim().uppercase(Locale.US)
        val airlineCode = raw.substring(36, 39).trim().uppercase(Locale.US)

        val flightNumRaw = raw.substring(39, 44).trim()
        val flightNumber = trimLeadingZeros(flightNumRaw)

        val julianRaw = raw.substring(44, 47).trim()
        val julianDay = julianRaw.toIntOrNull()
        if (julianDay == null || julianDay !in 1..366) {
            return BcbpParseResult.Error(
                "Invalid Julian flight date '$julianRaw' at positions 44–47."
            )
        }

        if (originAirport.length != 3 || destinationAirport.length != 3) {
            return BcbpParseResult.Error(
                "Could not read valid 3-letter airport codes ($originAirport → $destinationAirport)."
            )
        }

        val cabinCode = raw[47].uppercaseChar().toString().trim()
        val cabinLabel = mapCabinClass(cabinCode)

        val seatEnd = minOf(52, raw.length)
        val seatRaw = if (raw.length > 48) raw.substring(48, seatEnd).trim() else ""
        val seatNumber = trimLeadingZeros(seatRaw).uppercase(Locale.US).ifEmpty { "—" }

        return BcbpParseResult.Success(
            ParsedBoardingPass(
                passengerName = passengerName,
                passengerRaw = passengerSlice,
                pnrCode = pnrCode.ifEmpty { "—" },
                originAirport = originAirport,
                destinationAirport = destinationAirport,
                airlineCode = airlineCode,
                flightNumber = flightNumber.ifEmpty { "—" },
                julianDay = julianDay,
                cabinCode = cabinCode,
                cabinLabel = cabinLabel,
                seatNumber = seatNumber,
                rawBcbp = raw
            )
        )
    }

    fun formatPassengerName(rawSlice: String): String {
        val cleaned = rawSlice.trim()
        if (cleaned.isEmpty()) return "Passenger"

        val parts = cleaned.split("/", limit = 2)
        return if (parts.size == 2) {
            val last = toTitleCase(parts[0].trim())
            val first = toTitleCase(parts[1].trim())
            listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ")
        } else {
            toTitleCase(cleaned)
        }
    }

    fun mapCabinClass(code: String): String {
        return when (code.trim().uppercase(Locale.US)) {
            "F" -> "First"
            "C", "J" -> "Business"
            "Y" -> "Economy"
            "W" -> "Premium Economy"
            "A", "P" -> "First"
            "D", "I", "Z" -> "Business"
            else -> AirlineDirectory.formatCabinName(code)
        }
    }

    fun trimLeadingZeros(value: String): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return ""
        val withoutZeros = trimmed.trimStart('0')
        return if (withoutZeros.isEmpty()) "0" else withoutZeros
    }

    fun isLeapYear(year: Int): Boolean {
        return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
    }

    /**
     * Converts a 1..366 Julian day of year + selected year into (month 1..12, day 1..31).
     * Clamps day 366 to Dec 31 if the user selects a non-leap year.
     */
    fun julianToMonthDay(julianDay: Int, year: Int): Pair<Int, Int> {
        val maxDay = if (isLeapYear(year)) 366 else 365
        var remaining = julianDay.coerceIn(1, maxDay)
        val monthLengths = intArrayOf(
            31,
            if (isLeapYear(year)) 29 else 28,
            31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        for (i in monthLengths.indices) {
            if (remaining <= monthLengths[i]) {
                return (i + 1) to remaining
            }
            remaining -= monthLengths[i]
        }
        return 12 to 31
    }

    fun monthDayToJulian(month: Int, day: Int, year: Int): Int {
        val monthLengths = intArrayOf(
            31,
            if (isLeapYear(year)) 29 else 28,
            31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        val clampedMonth = month.coerceIn(1, 12)
        val clampedDay = day.coerceIn(1, monthLengths[clampedMonth - 1])
        var total = 0
        for (m in 0 until clampedMonth - 1) {
            total += monthLengths[m]
        }
        return total + clampedDay
    }

    fun formatMonthDay(julianDay: Int, year: Int): String {
        val (month, day) = julianToMonthDay(julianDay, year)
        return "${monthNamesShort[month - 1]} $day"
    }

    fun formatFullDate(julianDay: Int, year: Int): String {
        val (month, day) = julianToMonthDay(julianDay, year)
        return "${monthNamesShort[month - 1]} $day, $year"
    }

    fun formatLongDate(julianDay: Int, year: Int): String {
        val (month, day) = julianToMonthDay(julianDay, year)
        return "${monthNamesFull[month - 1]} $day, $year"
    }

    fun formatIsoDate(julianDay: Int, year: Int): String {
        val (month, day) = julianToMonthDay(julianDay, year)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    /**
     * Generates a valid 60-character IATA Resolution 792 BCBP payload from a FlightRecord
     * when the flight was entered manually without a raw scanned barcode.
     */
    fun buildSyntheticBcbp(flight: FlightRecord): String {
        val paxRaw = if (flight.passengerRaw.contains("/")) {
            flight.passengerRaw.uppercase(Locale.US)
        } else {
            val tokens = flight.passengerName.trim().uppercase(Locale.US).split(Regex("\\s+"))
            when {
                tokens.size >= 2 -> "${tokens.last()}/${tokens.dropLast(1).joinToString(" ")}"
                tokens.size == 1 && tokens[0].isNotEmpty() -> "${tokens[0]}/PAX"
                else -> "PASSENGER/AEROLOG"
            }
        }
        val paxField = paxRaw.take(20).padEnd(20, ' ')
        val pnrField = flight.pnrCode.replace("—", "").uppercase(Locale.US).take(7).padEnd(7, ' ')
        val origField = flight.originAirport.uppercase(Locale.US).take(3).padEnd(3, ' ')
        val destField = flight.destinationAirport.uppercase(Locale.US).take(3).padEnd(3, ' ')
        val airlineField = flight.airlineCode.uppercase(Locale.US).take(3).padEnd(3, ' ')
        val flightNumClean = flight.flightNumber.replace("—", "").trim().uppercase(Locale.US)
        val flightNumField = if (flightNumClean.all { it.isDigit() } && flightNumClean.isNotEmpty()) {
            flightNumClean.padStart(4, '0').padEnd(5, ' ')
        } else {
            flightNumClean.take(5).padEnd(5, ' ')
        }
        val julianField = String.format(Locale.US, "%03d", flight.julianDay.coerceIn(1, 366))
        val cabinField = flight.cabinCode.uppercase(Locale.US).take(1).ifEmpty { "Y" }
        val seatClean = flight.seatNumber.replace("—", "").trim().uppercase(Locale.US)
        val seatField = if (seatClean.isNotEmpty() && seatClean.length < 4 && seatClean.first().isDigit()) {
            seatClean.padStart(4, '0')
        } else {
            seatClean.take(4).padEnd(4, ' ')
        }
        return "M1${paxField}E${pnrField}${origField}${destField}${airlineField}${flightNumField}${julianField}${cabinField}${seatField}0001 100"
    }

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    private fun toTitleCase(input: String): String {
        return input.lowercase(Locale.US)
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { ch -> ch.titlecase(Locale.US) }
            }
    }
}
