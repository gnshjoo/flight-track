package org.shjoo.flighttrack.domain.model

data class AircraftSnapshot(
    val time: Long,
    val aircraft: List<AircraftState>
)

data class AircraftState(
    val icao24: String,
    val callsign: String,
    val originCountry: String,
    val longitude: Double,
    val latitude: Double,
    val altitude: Double?,
    val velocity: Double?,
    val heading: Double?,
    val verticalRate: Double?,
    /** IATA 편명 (KE53). 콜사인에서 알 수 없으면 null */
    val flightNumber: String? = null,
)

data class AircraftInfo(
    val icao24: String,
    val registration: String?,
    val manufacturerName: String?,
    val model: String?,
    val operator: String?,
    val owner: String?,
    val built: String?,
    val categoryDescription: String?
)
