package com.example

import com.example.data.AircraftLookupService
import com.example.data.AirlineDirectory
import com.example.data.AirportDirectory
import com.example.data.BcbpParseResult
import com.example.data.BcbpParser
import com.example.data.FlightBackupManager
import com.example.data.FlightRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BcbpParserTest {

    @Test
    fun parsesStandardIndiGoBoardingPassAtExactFixedIndices() {
        val raw = "M1" +
            "VERMA/AVYAAN        " +
            "E" +
            "XY9K2L " +
            "DEL" +
            "BOM" +
            "6E " +
            "0214 " +
            "345" +
            "Y" +
            "014A" +
            "0025 100"

        assertEquals(60, raw.length)

        val result = BcbpParser.parse(raw)
        assertTrue(result is BcbpParseResult.Success)
        val pass = (result as BcbpParseResult.Success).pass

        assertEquals("Avyaan Verma", pass.passengerName)
        assertEquals("XY9K2L", pass.pnrCode)
        assertEquals("DEL", pass.originAirport)
        assertEquals("BOM", pass.destinationAirport)
        assertEquals("6E", pass.airlineCode)
        assertEquals("214", pass.flightNumber)
        assertEquals(345, pass.julianDay)
        assertEquals("Dec 11", BcbpParser.formatMonthDay(pass.julianDay, 2026))
        assertEquals("Dec 11, 2026", BcbpParser.formatFullDate(pass.julianDay, 2026))
        assertEquals("2026-12-11", BcbpParser.formatIsoDate(pass.julianDay, 2026))
        assertEquals("Y", pass.cabinCode)
        assertEquals("Economy", pass.cabinLabel)
        assertEquals("14A", pass.seatNumber)
        assertEquals("IndiGo", AirlineDirectory.getAirlineName(pass.airlineCode))
    }

    @Test
    fun parsesBusinessAndFirstCabinClassesAndLeapYearJulianDates() {
        val businessPass = "M1" +
            "SHARMA/ROHAN        " +
            "E" +
            "EK8821 " +
            "BOM" +
            "DXB" +
            "EK " +
            "00501" +
            "060" +
            "J" +
            "002K" +
            "0001 100"

        val result = BcbpParser.parse(businessPass)
        assertTrue(result is BcbpParseResult.Success)
        val pass = (result as BcbpParseResult.Success).pass

        assertEquals("Rohan Sharma", pass.passengerName)
        assertEquals("EK", pass.airlineCode)
        assertEquals("Emirates", AirlineDirectory.getAirlineName(pass.airlineCode))
        assertEquals("501", pass.flightNumber)
        assertEquals("Business", pass.cabinLabel)
        assertEquals("2K", pass.seatNumber)
        assertEquals("Feb 29, 2024", BcbpParser.formatFullDate(pass.julianDay, 2024))
        assertEquals("Mar 1, 2026", BcbpParser.formatFullDate(pass.julianDay, 2026))
    }

    @Test
    fun fourTierAirlineLogoCascadeMatchesExactOrder() {
        val urls = AirlineDirectory.getLogoCascadeUrls("6e ")
        assertEquals(4, urls.size)
        assertEquals("https://www.gstatic.com/flights/airline_logos/70px/6E.png", urls[0])
        assertEquals("https://imgak.mmtcdn.com/flights/assets/media/dt/common/icons/6E.png?v=19", urls[1])
        assertEquals(
            "https://assets.wego.com/image/upload/h_240,c_fill,f_png,q_auto:best,g_auto/v20240602/flights/airlines_square/6E.png",
            urls[2]
        )
        assertEquals("https://assets.duffel.com/img/airlines/for-light-background/full-color-logo/6E.svg", urls[3])
    }

    @Test
    fun checksFlightradarPast7DaysWindowAccurately() {
        // Fixed reference: 2026-06-15 12:00:00 UTC = 1781524800000L
        val refNowMs = 1781524800000L
        assertTrue(AircraftLookupService.isWithinPast7Days("2026-06-15", refNowMs))
        assertTrue(AircraftLookupService.isWithinPast7Days("2026-06-10", refNowMs))
        assertTrue(AircraftLookupService.isWithinPast7Days("2026-06-08", refNowMs))
        assertEquals(false, AircraftLookupService.isWithinPast7Days("2026-06-06", refNowMs))
        assertEquals(false, AircraftLookupService.isWithinPast7Days("2025-12-01", refNowMs))
    }

    @Test
    fun syntheticBcbpRoundTripsCleanlyForManualFlights() {
        val manual = FlightRecord(
            passengerName = "Avyaan Verma",
            passengerRaw = "VERMA/AVYAAN",
            pnrCode = "QP7788",
            originAirport = "BLR",
            destinationAirport = "DEL",
            airlineCode = "QP",
            flightNumber = "1352",
            julianDay = 150,
            flightYear = 2026,
            cabinCode = "W",
            seatNumber = "8C"
        )
        val synthetic = BcbpParser.buildSyntheticBcbp(manual)
        val reparsed = BcbpParser.parse(synthetic)
        assertTrue(reparsed is BcbpParseResult.Success)
        val pass = (reparsed as BcbpParseResult.Success).pass
        assertEquals("QP7788", pass.pnrCode)
        assertEquals("BLR", pass.originAirport)
        assertEquals("DEL", pass.destinationAirport)
        assertEquals("QP", pass.airlineCode)
        assertEquals("1352", pass.flightNumber)
        assertEquals("Premium Economy", pass.cabinLabel)
        assertEquals("8C", pass.seatNumber)
    }

    @Test
    fun detectsGoogleGenericTailfinPlaceholderAndEmptyPayloads() {
        assertTrue(AirlineDirectory.isGoogleGenericTailfinBytes(ByteArray(0)))
        assertEquals(
            false,
            AirlineDirectory.isGoogleGenericTailfinBytes("not-a-placeholder-airline-logo".toByteArray())
        )
        assertEquals(
            64,
            AirlineDirectory.GOOGLE_GENERIC_TAILFIN_SHA256.length
        )
    }

    @Test
    fun resolvesAirportCitiesAndGreatCircleDistancesOffline() {
        assertEquals("Kolkata", AirportDirectory.getCity("CCU"))
        assertEquals("Singapore", AirportDirectory.getCity("SIN"))
        assertEquals("New Delhi", AirportDirectory.getCity("DEL"))
        assertEquals("Mumbai", AirportDirectory.getCity("BOM"))

        val ccuToSinKm = AirportDirectory.calculateDistanceKm("CCU", "SIN")
        assertNotNull(ccuToSinKm)
        assertTrue("Expected CCU->SIN ~2890 km, got $ccuToSinKm", ccuToSinKm in 2850..2930)
        val ccuToSinMiles = AirportDirectory.kmToMiles(ccuToSinKm!!)
        assertTrue("Expected CCU->SIN ~1800 mi, got $ccuToSinMiles", ccuToSinMiles in 1770..1830)
        assertEquals("12,450", AirportDirectory.formatNumber(12450))
    }

    @Test
    fun backupJsonDeduplicatesByPnrFlightNumberAndDate() {
        val existing = listOf(
            FlightRecord(
                id = 1,
                passengerName = "Avyaan Verma",
                passengerRaw = "VERMA/AVYAAN",
                pnrCode = "XY9K2L",
                originAirport = "DEL",
                destinationAirport = "BOM",
                airlineCode = "6E",
                flightNumber = "214",
                julianDay = 345,
                flightYear = 2026,
                cabinCode = "Y",
                seatNumber = "14A",
                aircraftRegistration = "VT-IZT",
                aircraftType = "Airbus A321-251NX",
                aircraftPhotoUrl = "https://cdn.planespotters.net/example.jpg"
            )
        )

        val duplicateIncoming = existing.first().copy(id = 99)
        val freshIncoming = existing.first().copy(id = 100, pnrCode = "NEW999", flightNumber = "501")

        val (toInsert, skipped) = FlightBackupManager.filterNewFlights(
            existing = existing,
            incoming = listOf(duplicateIncoming, freshIncoming)
        )
        assertEquals(1, toInsert.size)
        assertEquals(1, skipped)
        assertEquals("NEW999", toInsert.first().pnrCode)
        assertEquals("VT-IZT", toInsert.first().aircraftRegistration)
    }

    @Test
    fun mapsAirlinesAndAirportsToIcaoAndParsesOpenSkyDepartures() {
        assertEquals("SIA517", AircraftLookupService.toIcaoCallsign("SQ", "0517"))
        assertEquals("IGO214", AircraftLookupService.toIcaoCallsign("6E", "214"))
        assertEquals("AIC101", AircraftLookupService.toIcaoCallsign("AI", "101"))
        assertEquals("VECC", AircraftLookupService.toAirportIcao("CCU"))
        assertEquals("WSSS", AircraftLookupService.toAirportIcao("SIN"))
        assertEquals("VIDP", AircraftLookupService.toAirportIcao("DEL"))
        assertEquals("OMDB", AircraftLookupService.toAirportIcao("DXB"))
        assertEquals("EGLL", AircraftLookupService.toAirportIcao("LHR"))

        val sampleDepartures = listOf(
            AircraftLookupService.OpenSkyDepartureEntry(
                icao24 = "800b21",
                callsign = "IGO6142 ",
                firstSeen = 1740000100L,
                estArrivalAirport = "VIDP"
            ),
            AircraftLookupService.OpenSkyDepartureEntry(
                icao24 = "76cd6e",
                callsign = "SIA517  ",
                firstSeen = 1740002400L,
                estArrivalAirport = "WSSS"
            )
        )

        val matchedHex = AircraftLookupService.selectBestOpenSkyHex(
            entries = sampleDepartures,
            airlineCode = "SQ",
            flightNumber = "517",
            destIcao = "WSSS",
            targetMiddayUtc = 1740000000L
        )
        assertEquals("76cd6e", matchedHex)
    }
}
