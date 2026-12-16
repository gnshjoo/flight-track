package org.shjoo.flighttrack.domain.model

/** 항공사 운항 정보(편명·시각·게이트). 시각은 ISO-8601 UTC 문자열. */
data class FlightSchedule(
    val flightNumber: String,
    val callsign: String?,
    val status: String,
    val airline: String?,
    val aircraftModel: String?,
    val departure: FlightEndpoint,
    val arrival: FlightEndpoint,
)

data class FlightEndpoint(
    val iata: String?,
    val airportName: String?,
    val scheduledTime: String?,
    val revisedTime: String?,
    val runwayTime: String?,
    val terminal: String?,
    val gate: String?,
    val checkInDesk: String?,
    val baggageBelt: String?,
)
