package org.shjoo.flighttrack.service

import kotlinx.coroutines.runBlocking
import org.shjoo.flighttrack.application.service.AircraftService
import org.shjoo.flighttrack.domain.model.AircraftSnapshot
import org.shjoo.flighttrack.domain.model.BoundingBox
import org.shjoo.flighttrack.domain.model.FlightEndpoint
import org.shjoo.flighttrack.domain.model.FlightSchedule
import org.shjoo.flighttrack.domain.model.Icao24
import org.shjoo.flighttrack.domain.model.Track
import org.shjoo.flighttrack.domain.model.TrackWaypoint
import org.shjoo.flighttrack.domain.model.AircraftInfo
import org.shjoo.flighttrack.domain.port.out.AircraftMetadataPort
import org.shjoo.flighttrack.domain.port.out.AircraftTrackPort
import org.shjoo.flighttrack.domain.port.out.AircraftTrackingPort
import org.shjoo.flighttrack.domain.port.out.FlightSchedulePort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AircraftServiceScheduleTest {

    private fun endpoint(iata: String) = FlightEndpoint(iata, null, null, null, null, null, null, null, null)
    private fun schedule(callsign: String?) =
        FlightSchedule("KE17", callsign, "EnRoute", "Korean Air", null, endpoint("ICN"), endpoint("LAX"))

    private val track = Track("71be37", "KAL017", listOf(TrackWaypoint(0, 40.0, 170.0, 11000.0, 80.0, false)), "GMP", "SFO")

    private fun service(schedule: FlightSchedule?) = AircraftService(
        object : AircraftTrackingPort {
            override suspend fun fetchAircraft(box: BoundingBox?) = error("unused")
            override suspend fun fetchAircraftByCallsign(callsign: String): AircraftSnapshot = error("unused")
        },
        object : AircraftTrackPort { override suspend fun fetchTrack(icao24: Icao24) = track },
        object : AircraftMetadataPort { override suspend fun fetchAircraftMetadata(icao24: Icao24): AircraftInfo? = null },
        object : FlightSchedulePort { override suspend fun fetchSchedule(icao24: Icao24) = schedule },
    )

    @Test
    fun `schedule route overrides the estimated route`() = runBlocking<Unit> {
        val t = service(schedule("KAL017")).getTrack(Icao24.parse("71be37"))
        assertEquals("ICN", t.estDepartureAirport); assertEquals("LAX", t.estArrivalAirport)
        assertEquals("KE17", t.schedule?.flightNumber)
    }

    @Test
    fun `schedule for a different callsign is ignored`() = runBlocking<Unit> {
        val t = service(schedule("KAL012")).getTrack(Icao24.parse("71be37"))
        assertNull(t.schedule); assertEquals("GMP", t.estDepartureAirport)
    }
}
