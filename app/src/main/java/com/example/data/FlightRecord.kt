package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "flights")
data class FlightRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val passengerName: String,
    val passengerRaw: String,
    val pnrCode: String,
    val originAirport: String,
    val destinationAirport: String,
    val airlineCode: String,
    val flightNumber: String,
    val julianDay: Int,
    val flightYear: Int,
    val cabinCode: String,
    val seatNumber: String,
    val rawBcbp: String = "",
    val notes: String = "",
    val loggedAtMillis: Long = System.currentTimeMillis(),
    // v2 lossless migration columns for cached aircraft registration, type, and plane photo
    val aircraftRegistration: String = "",
    val aircraftType: String = "",
    val aircraftOperator: String = "",
    val aircraftPhotoUrl: String = "",
    val aircraftPhotographer: String = "",
    val aircraftPhotoSource: String = ""
) {
    val airlineName: String
        get() = AirlineDirectory.getAirlineName(airlineCode)

    val cabinLabel: String
        get() = BcbpParser.mapCabinClass(cabinCode)

    val formattedDate: String
        get() = BcbpParser.formatFullDate(julianDay, flightYear)

    val formattedMonthDay: String
        get() = BcbpParser.formatMonthDay(julianDay, flightYear)

    val isoDate: String
        get() = BcbpParser.formatIsoDate(julianDay, flightYear)

    val displayFlightDesignator: String
        get() = listOf(airlineCode, flightNumber)
            .filter { it.isNotBlank() && it != "—" }
            .joinToString(" ")

    val effectiveBcbpPayload: String
        get() = rawBcbp.ifBlank { BcbpParser.buildSyntheticBcbp(this) }
}
