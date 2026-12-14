package com.example.data

import kotlinx.coroutines.flow.Flow

class FlightRepository(private val flightDao: FlightDao) {
    val allFlights: Flow<List<FlightRecord>> = flightDao.observeAllFlights()

    suspend fun getAllFlightsSnapshot(): List<FlightRecord> = flightDao.getAllFlightsSnapshot()

    suspend fun saveFlight(record: FlightRecord): Long = flightDao.insertFlight(record)

    suspend fun deleteFlight(id: Long) = flightDao.deleteFlightById(id)

    suspend fun updateFlightMeta(id: Long, flightYear: Int, notes: String) =
        flightDao.updateFlightMeta(id, flightYear, notes)

    suspend fun updateAircraftInfo(
        id: Long,
        registration: String,
        aircraftType: String,
        operatorName: String,
        photoUrl: String,
        photographer: String,
        photoSource: String
    ) = flightDao.updateAircraftInfo(
        id = id,
        registration = registration,
        aircraftType = aircraftType,
        operatorName = operatorName,
        photoUrl = photoUrl,
        photographer = photographer,
        photoSource = photoSource
    )
}
