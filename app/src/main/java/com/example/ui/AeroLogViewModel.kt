package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AircraftLookupService
import com.example.data.AirlineDirectory
import com.example.data.AirportDirectory
import com.example.data.BcbpParseResult
import com.example.data.BcbpParser
import com.example.data.FlightBackupManager
import com.example.data.FlightRecord
import com.example.data.FlightRepository
import com.example.data.ParsedBoardingPass
import com.example.ui.components.AeroTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class FlightStats(
    val totalFlights: Int = 0,
    val totalDistanceKm: Int = 0,
    val totalDistanceMiles: Int = 0,
    val uniqueAirports: Int = 0,
    val uniqueAirlines: Int = 0,
    val topAirlineCode: String = "",
    val topAirlineName: String = "",
    val topAirlineCount: Int = 0
)

data class PendingFlightReview(
    val pass: ParsedBoardingPass,
    val selectedYear: Int = BcbpParser.currentYear(),
    val notes: String = ""
)

data class AeroLogUiState(
    val activeTab: AeroTab = AeroTab.FLIGHTS,
    val allFlights: List<FlightRecord> = emptyList(),
    val filteredFlights: List<FlightRecord> = emptyList(),
    val availableYears: List<Int> = emptyList(),
    val selectedYearFilter: Int? = null,
    val searchQuery: String = "",
    val stats: FlightStats = FlightStats(),
    val pendingReview: PendingFlightReview? = null,
    val selectedFlight: FlightRecord? = null,
    val boardingPassPreviewFlight: FlightRecord? = null,
    val showManualEntrySheet: Boolean = false,
    val showBackupSheet: Boolean = false,
    val refreshingAircraftIds: Set<Long> = emptySet(),
    val bannerMessage: String? = null,
    val isBannerError: Boolean = false
)

private data class LocalUiState(
    val activeTab: AeroTab = AeroTab.FLIGHTS,
    val selectedYearFilter: Int? = null,
    val searchQuery: String = "",
    val pendingReview: PendingFlightReview? = null,
    val selectedFlightId: Long? = null,
    val boardingPassPreviewFlightId: Long? = null,
    val showManualEntrySheet: Boolean = false,
    val showBackupSheet: Boolean = false,
    val refreshingAircraftIds: Set<Long> = emptySet(),
    val bannerMessage: String? = null,
    val isBannerError: Boolean = false
)

class AeroLogViewModel(
    private val repository: FlightRepository
) : ViewModel() {

    private val localState = MutableStateFlow(LocalUiState())
    private val autoLookupAttemptedIds = mutableSetOf<Long>()

    init {
        // Automatically backfill tail registrations (past 7 days via Flightradar24)
        // and real aircraft photos (for any flight with a saved tail registration).
        viewModelScope.launch {
            repository.allFlights.collect { flights ->
                val eligible = flights
                    .filter { flight ->
                        flight.id !in autoLookupAttemptedIds && (
                            (flight.aircraftRegistration.isNotBlank() && flight.aircraftPhotoUrl.isBlank()) ||
                                (flight.aircraftRegistration.isBlank() && AircraftLookupService.isWithinPast7Days(flight.isoDate))
                            )
                    }
                    .take(6)

                eligible.forEach { flight ->
                    autoLookupAttemptedIds.add(flight.id)
                    resolveAircraftInBackground(flight, silent = true)
                }
            }
        }
    }

    val uiState: StateFlow<AeroLogUiState> = combine(
        repository.allFlights,
        localState
    ) { flights, ui ->
        val years = flights.map { it.flightYear }.distinct().sortedDescending()
        val effectiveYearFilter = ui.selectedYearFilter?.takeIf { it in years }
        val q = ui.searchQuery.trim().lowercase(Locale.US)

        val filtered = flights.filter { flight ->
            val matchesYear = effectiveYearFilter == null || flight.flightYear == effectiveYearFilter
            val originCity = AirportDirectory.getCity(flight.originAirport).orEmpty()
            val destCity = AirportDirectory.getCity(flight.destinationAirport).orEmpty()
            val matchesQuery = q.isEmpty() ||
                flight.originAirport.lowercase(Locale.US).contains(q) ||
                flight.destinationAirport.lowercase(Locale.US).contains(q) ||
                originCity.lowercase(Locale.US).contains(q) ||
                destCity.lowercase(Locale.US).contains(q) ||
                flight.airlineCode.lowercase(Locale.US).contains(q) ||
                flight.airlineName.lowercase(Locale.US).contains(q) ||
                flight.flightNumber.lowercase(Locale.US).contains(q) ||
                flight.pnrCode.lowercase(Locale.US).contains(q) ||
                flight.passengerName.lowercase(Locale.US).contains(q) ||
                flight.seatNumber.lowercase(Locale.US).contains(q) ||
                flight.aircraftRegistration.lowercase(Locale.US).contains(q) ||
                flight.aircraftType.lowercase(Locale.US).contains(q)
            matchesYear && matchesQuery
        }

        val uniqueAirports = flights
            .flatMap { listOf(it.originAirport, it.destinationAirport) }
            .filter { it.isNotBlank() }
            .toSet()
            .size

        val airlineCounts = flights
            .map { AirlineDirectory.normalizedCode(it.airlineCode) }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()

        val uniqueAirlines = airlineCounts.size
        val topAirlineEntry = airlineCounts.entries.maxByOrNull { it.value }
        val topCode = topAirlineEntry?.key.orEmpty()
        val topName = if (topCode.isNotBlank()) AirlineDirectory.getAirlineName(topCode) else "—"
        val topCount = topAirlineEntry?.value ?: 0

        val totalDistanceKm = flights.sumOf { flight ->
            AirportDirectory.calculateDistanceKm(flight.originAirport, flight.destinationAirport) ?: 0
        }
        val totalDistanceMiles = AirportDirectory.kmToMiles(totalDistanceKm)

        val refreshedDetail = ui.selectedFlightId?.let { id ->
            flights.firstOrNull { it.id == id }
        }
        val refreshedBoardingPass = ui.boardingPassPreviewFlightId?.let { id ->
            flights.firstOrNull { it.id == id }
        }

        AeroLogUiState(
            activeTab = ui.activeTab,
            allFlights = flights,
            filteredFlights = filtered,
            availableYears = years,
            selectedYearFilter = effectiveYearFilter,
            searchQuery = ui.searchQuery,
            stats = FlightStats(
                totalFlights = flights.size,
                totalDistanceKm = totalDistanceKm,
                totalDistanceMiles = totalDistanceMiles,
                uniqueAirports = uniqueAirports,
                uniqueAirlines = uniqueAirlines,
                topAirlineCode = topCode,
                topAirlineName = topName,
                topAirlineCount = topCount
            ),
            pendingReview = ui.pendingReview,
            selectedFlight = refreshedDetail,
            boardingPassPreviewFlight = refreshedBoardingPass,
            showManualEntrySheet = ui.showManualEntrySheet,
            showBackupSheet = ui.showBackupSheet,
            refreshingAircraftIds = ui.refreshingAircraftIds,
            bannerMessage = ui.bannerMessage,
            isBannerError = ui.isBannerError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AeroLogUiState()
    )

    fun selectTab(tab: AeroTab) {
        localState.update { it.copy(activeTab = tab) }
    }

    fun selectYearFilter(year: Int?) {
        localState.update { it.copy(selectedYearFilter = year) }
    }

    fun updateSearchQuery(query: String) {
        localState.update { it.copy(searchQuery = query) }
    }

    fun openManualEntry() {
        localState.update { it.copy(showManualEntrySheet = true) }
    }

    fun dismissManualEntry() {
        localState.update { it.copy(showManualEntrySheet = false) }
    }

    fun openBackupSheet() {
        localState.update { it.copy(showBackupSheet = true) }
    }

    fun dismissBackupSheet() {
        localState.update { it.copy(showBackupSheet = false) }
    }

    fun selectFlight(flight: FlightRecord?) {
        localState.update { it.copy(selectedFlightId = flight?.id) }
        if (flight != null && flight.id !in autoLookupAttemptedIds) {
            val needsPhotoForKnownTail = flight.aircraftRegistration.isNotBlank() && flight.aircraftPhotoUrl.isBlank()
            val eligibleForAutoTail = flight.aircraftRegistration.isBlank() &&
                AircraftLookupService.isWithinPast7Days(flight.isoDate)
            if (needsPhotoForKnownTail || eligibleForAutoTail) {
                autoLookupAttemptedIds.add(flight.id)
                resolveAircraftInBackground(flight, silent = true)
            }
        }
    }

    fun openBoardingPassPreview(flight: FlightRecord) {
        localState.update { it.copy(boardingPassPreviewFlightId = flight.id) }
    }

    fun dismissBoardingPassPreview() {
        localState.update { it.copy(boardingPassPreviewFlightId = null) }
    }

    fun clearBanner() {
        localState.update { it.copy(bannerMessage = null, isBannerError = false) }
    }

    fun showBanner(message: String, isError: Boolean = false) {
        localState.update { it.copy(bannerMessage = message, isBannerError = isError) }
    }

    fun showErrorMessage(message: String) {
        showBanner(message, isError = true)
    }

    fun onRawBcbpDetected(rawPayload: String): Boolean {
        return when (val result = BcbpParser.parse(rawPayload)) {
            is BcbpParseResult.Success -> {
                localState.update {
                    it.copy(
                        pendingReview = PendingFlightReview(
                            pass = result.pass,
                            selectedYear = BcbpParser.currentYear(),
                            notes = ""
                        ),
                        showManualEntrySheet = false,
                        bannerMessage = null,
                        isBannerError = false
                    )
                }
                true
            }

            is BcbpParseResult.Error -> {
                localState.update {
                    it.copy(
                        bannerMessage = result.reason,
                        isBannerError = true
                    )
                }
                false
            }
        }
    }

    fun updatePendingYear(year: Int) {
        localState.update { state ->
            state.copy(pendingReview = state.pendingReview?.copy(selectedYear = year))
        }
    }

    fun updatePendingNotes(notes: String) {
        localState.update { state ->
            state.copy(pendingReview = state.pendingReview?.copy(notes = notes))
        }
    }

    fun dismissPendingReview() {
        localState.update { it.copy(pendingReview = null) }
    }

    fun confirmSavePendingFlight() {
        val review = localState.value.pendingReview ?: return
        val pass = review.pass
        val record = FlightRecord(
            passengerName = pass.passengerName,
            passengerRaw = pass.passengerRaw,
            pnrCode = pass.pnrCode,
            originAirport = pass.originAirport,
            destinationAirport = pass.destinationAirport,
            airlineCode = pass.airlineCode,
            flightNumber = pass.flightNumber,
            julianDay = pass.julianDay,
            flightYear = review.selectedYear,
            cabinCode = pass.cabinCode,
            seatNumber = pass.seatNumber,
            rawBcbp = pass.rawBcbp,
            notes = review.notes.trim()
        )
        viewModelScope.launch {
            val insertedId = repository.saveFlight(record)
            localState.update {
                it.copy(
                    pendingReview = null,
                    activeTab = AeroTab.FLIGHTS,
                    selectedYearFilter = null,
                    bannerMessage = "Logged ${record.displayFlightDesignator} · ${record.originAirport} → ${record.destinationAirport}",
                    isBannerError = false
                )
            }
            // Automatically resolve tail registration, aircraft sub-type, and real plane photo in background
            resolveAircraftInBackground(record.copy(id = insertedId), silent = true)
        }
    }

    fun saveManualFlight(
        originAirport: String,
        destinationAirport: String,
        airlineCode: String,
        flightNumber: String,
        passengerName: String,
        pnrCode: String,
        cabinCode: String,
        seatNumber: String,
        month: Int,
        day: Int,
        year: Int,
        notes: String
    ) {
        val cleanOrigin = originAirport.trim().uppercase(Locale.US).take(3)
        val cleanDest = destinationAirport.trim().uppercase(Locale.US).take(3)
        val cleanAirline = airlineCode.trim().uppercase(Locale.US).take(3)
        val cleanFlightNum = BcbpParser.trimLeadingZeros(flightNumber.trim())
        val cleanSeat = BcbpParser.trimLeadingZeros(seatNumber.trim()).uppercase(Locale.US).ifEmpty { "—" }
        val cleanPnr = pnrCode.trim().uppercase(Locale.US).ifEmpty { "—" }
        val cleanPassenger = passengerName.trim().ifEmpty { "Passenger" }
        val julian = BcbpParser.monthDayToJulian(month, day, year)

        val record = FlightRecord(
            passengerName = cleanPassenger,
            passengerRaw = cleanPassenger.uppercase(Locale.US),
            pnrCode = cleanPnr,
            originAirport = cleanOrigin,
            destinationAirport = cleanDest,
            airlineCode = cleanAirline,
            flightNumber = cleanFlightNum.ifEmpty { "—" },
            julianDay = julian,
            flightYear = year,
            cabinCode = cabinCode.trim().uppercase(Locale.US).ifEmpty { "Y" },
            seatNumber = cleanSeat,
            rawBcbp = "",
            notes = notes.trim()
        )

        viewModelScope.launch {
            val insertedId = repository.saveFlight(record)
            localState.update {
                it.copy(
                    showManualEntrySheet = false,
                    activeTab = AeroTab.FLIGHTS,
                    selectedYearFilter = null,
                    bannerMessage = "Logged ${record.displayFlightDesignator} · ${record.originAirport} → ${record.destinationAirport}",
                    isBannerError = false
                )
            }
            resolveAircraftInBackground(record.copy(id = insertedId), silent = true)
        }
    }

    fun refreshAircraftForFlight(flight: FlightRecord) {
        resolveAircraftInBackground(flight, silent = false)
    }

    fun updateRegistrationAndLookup(flight: FlightRecord, rawRegistration: String) {
        val cleanReg = rawRegistration.trim().uppercase(Locale.US)
        if (cleanReg.isEmpty()) {
            viewModelScope.launch {
                repository.updateAircraftInfo(
                    id = flight.id,
                    registration = "",
                    aircraftType = "",
                    operatorName = "",
                    photoUrl = "",
                    photographer = "",
                    photoSource = ""
                )
                showBanner("Tail registration cleared")
            }
            return
        }

        viewModelScope.launch {
            localState.update { it.copy(refreshingAircraftIds = it.refreshingAircraftIds + flight.id) }
            try {
                val result = AircraftLookupService.lookupByRegistration(
                    registration = cleanReg,
                    fallbackOperator = flight.airlineName
                )
                if (result != null) {
                    repository.updateAircraftInfo(
                        id = flight.id,
                        registration = result.registration,
                        aircraftType = result.aircraftType,
                        operatorName = result.operatorName,
                        photoUrl = result.photoUrl,
                        photographer = result.photographer,
                        photoSource = result.photoSource
                    )
                    val summary = listOf(result.registration, result.aircraftType)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    showBanner("Aircraft updated: $summary")
                } else {
                    repository.updateAircraftInfo(
                        id = flight.id,
                        registration = cleanReg,
                        aircraftType = flight.aircraftType,
                        operatorName = flight.aircraftOperator,
                        photoUrl = "",
                        photographer = "",
                        photoSource = ""
                    )
                    showBanner("Saved tail $cleanReg")
                }
            } finally {
                localState.update { it.copy(refreshingAircraftIds = it.refreshingAircraftIds - flight.id) }
            }
        }
    }

    private fun resolveAircraftInBackground(flight: FlightRecord, silent: Boolean) {
        viewModelScope.launch {
            if (flight.id in localState.value.refreshingAircraftIds) return@launch

            if (flight.aircraftRegistration.isBlank() && !AircraftLookupService.isWithinPast7Days(flight.isoDate)) {
                if (!silent) {
                    showBanner("Older than 7 days — enter tail no. manually", isError = true)
                }
                return@launch
            }

            localState.update { it.copy(refreshingAircraftIds = it.refreshingAircraftIds + flight.id) }
            try {
                val result = AircraftLookupService.lookupForFlight(
                    airlineCode = flight.airlineCode,
                    flightNumber = flight.flightNumber,
                    originAirport = flight.originAirport,
                    isoDate = flight.isoDate,
                    destinationAirport = flight.destinationAirport,
                    existingRegistration = flight.aircraftRegistration
                )
                if (result != null) {
                    repository.updateAircraftInfo(
                        id = flight.id,
                        registration = result.registration.ifBlank { flight.aircraftRegistration },
                        aircraftType = result.aircraftType.ifBlank { flight.aircraftType },
                        operatorName = result.operatorName.ifBlank { flight.aircraftOperator },
                        photoUrl = result.photoUrl.ifBlank { flight.aircraftPhotoUrl },
                        photographer = result.photographer.ifBlank { flight.aircraftPhotographer },
                        photoSource = result.photoSource.ifBlank { flight.aircraftPhotoSource }
                    )
                    if (!silent) {
                        val label = listOf(result.registration, result.aircraftType)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                            .ifBlank { "Aircraft details updated" }
                        showBanner(label)
                    }
                } else if (!silent) {
                    showBanner("Tail not found on Flightradar24 — enter manually", isError = true)
                }
            } finally {
                localState.update { it.copy(refreshingAircraftIds = it.refreshingAircraftIds - flight.id) }
            }
        }
    }

    fun importBackupJson(jsonText: String) {
        viewModelScope.launch {
            try {
                val incoming = FlightBackupManager.parseBackupJson(jsonText)
                val existing = repository.getAllFlightsSnapshot()
                val (newFlights, skipped) = FlightBackupManager.filterNewFlights(existing, incoming)
                newFlights.forEach { flight ->
                    repository.saveFlight(flight)
                }
                localState.update {
                    it.copy(
                        showBackupSheet = false,
                        bannerMessage = when {
                            newFlights.isEmpty() && skipped > 0 ->
                                "All $skipped flights already in your log"
                            skipped > 0 ->
                                "Imported ${newFlights.size} flights ($skipped duplicates skipped)"
                            else ->
                                "Imported ${newFlights.size} flights"
                        },
                        isBannerError = false
                    )
                }
            } catch (_: Exception) {
                showBanner("Invalid backup JSON file", isError = true)
            }
        }
    }

    fun deleteFlight(id: Long) {
        viewModelScope.launch {
            repository.deleteFlight(id)
            localState.update {
                it.copy(
                    selectedFlightId = null,
                    boardingPassPreviewFlightId = null,
                    bannerMessage = "Flight removed",
                    isBannerError = false
                )
            }
        }
    }

    class Factory(private val repository: FlightRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AeroLogViewModel(repository) as T
        }
    }
}
