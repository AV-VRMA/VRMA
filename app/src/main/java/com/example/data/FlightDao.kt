package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FlightDao {
    @Query("SELECT * FROM flights ORDER BY flightYear DESC, julianDay DESC, loggedAtMillis DESC")
    fun observeAllFlights(): Flow<List<FlightRecord>>

    @Query("SELECT * FROM flights ORDER BY flightYear DESC, julianDay DESC, loggedAtMillis DESC")
    suspend fun getAllFlightsSnapshot(): List<FlightRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFlight(flight: FlightRecord): Long

    @Query("DELETE FROM flights WHERE id = :id")
    suspend fun deleteFlightById(id: Long)

    @Query("UPDATE flights SET notes = :notes, flightYear = :flightYear WHERE id = :id")
    suspend fun updateFlightMeta(id: Long, flightYear: Int, notes: String)

    @Query(
        """
        UPDATE flights
        SET aircraftRegistration = :registration,
            aircraftType = :aircraftType,
            aircraftOperator = :operatorName,
            aircraftPhotoUrl = :photoUrl,
            aircraftPhotographer = :photographer,
            aircraftPhotoSource = :photoSource
        WHERE id = :id
        """
    )
    suspend fun updateAircraftInfo(
        id: Long,
        registration: String,
        aircraftType: String,
        operatorName: String,
        photoUrl: String,
        photographer: String,
        photoSource: String
    )
}
