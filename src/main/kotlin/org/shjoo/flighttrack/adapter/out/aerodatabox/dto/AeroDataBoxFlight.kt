package org.shjoo.flighttrack.adapter.out.aerodatabox.dto

import com.fasterxml.jackson.annotation.JsonIgnoreProperties

// GET /flights/Icao24/{icao24} 응답(FlightContract 배열)의 필요한 필드만
@JsonIgnoreProperties(ignoreUnknown = true)
data class AdbFlight(
    val number: String = "",
    val callSign: String? = null,
    val status: String = "Unknown",
    val airline: AdbName? = null,
    val aircraft: AdbAircraft? = null,
    val departure: AdbMovement? = null,
    val arrival: AdbMovement? = null,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class AdbName(val name: String? = null)

@JsonIgnoreProperties(ignoreUnknown = true)
data class AdbAircraft(val model: String? = null)

@JsonIgnoreProperties(ignoreUnknown = true)
data class AdbMovement(
    val airport: AdbAirport? = null,
    val scheduledTime: AdbTime? = null,
    val revisedTime: AdbTime? = null,
    val runwayTime: AdbTime? = null,
    val terminal: String? = null,
    val gate: String? = null,
    val checkInDesk: String? = null,
    val baggageBelt: String? = null,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class AdbAirport(val iata: String? = null, val name: String? = null)

/** utc 는 "2026-12-16 05:30Z" 형식 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class AdbTime(val utc: String? = null)
