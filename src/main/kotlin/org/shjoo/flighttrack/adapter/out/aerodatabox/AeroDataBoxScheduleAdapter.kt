package org.shjoo.flighttrack.adapter.out.aerodatabox

import io.netty.channel.ChannelOption
import kotlinx.coroutines.CancellationException
import org.shjoo.flighttrack.adapter.out.aerodatabox.dto.AdbFlight
import org.shjoo.flighttrack.adapter.out.aerodatabox.dto.AdbMovement
import org.shjoo.flighttrack.adapter.out.aerodatabox.dto.AdbTime
import org.shjoo.flighttrack.domain.model.FlightEndpoint
import org.shjoo.flighttrack.domain.model.FlightSchedule
import org.shjoo.flighttrack.domain.model.Icao24
import org.shjoo.flighttrack.domain.port.out.FlightSchedulePort
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.awaitBodyOrNull
import reactor.netty.http.client.HttpClient
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * AeroDataBox(RapidAPI) 운항 정보. 키(AERODATABOX_RAPIDAPI_KEY)가 없으면 꺼진다.
 * 호출마다 API 사용량이 차감되므로 기체별로 캐시한다.
 */
@Component
class AeroDataBoxScheduleAdapter internal constructor(
    private val client: WebClient?,
    private val clock: () -> Instant = Instant::now,
) : FlightSchedulePort {

    @Autowired
    constructor(@Value("\${AERODATABOX_RAPIDAPI_KEY:}") apiKey: String) :
        this(apiKey.trim().ifBlank { null }?.let(::defaultClient))

    private val log = LoggerFactory.getLogger(AeroDataBoxScheduleAdapter::class.java)

    // icao24 → (조회 시각, 결과). 결과 없음/실패도 저장해 사용량을 아낀다.
    private val cache = ConcurrentHashMap<String, Pair<Instant, FlightSchedule?>>()

    override suspend fun fetchSchedule(icao24: Icao24): FlightSchedule? {
        val client = client ?: return null
        val now = clock()
        cache[icao24.hex]?.let { (at, value) ->
            val ttl = if (value != null) POSITIVE_TTL else NEGATIVE_TTL
            if (Duration.between(at, now) < ttl) return value
        }
        val result = try {
            val flights = client.get()
                .uri("/flights/Icao24/{icao24}?withAircraftImage=false&withLocation=false", icao24.hex)
                .retrieve()
                .awaitBodyOrNull<List<AdbFlight>>()
                .orEmpty()
            pick(flights, now)?.toSchedule()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.warn("AeroDataBox lookup failed for ${icao24.hex}: ${e.message}")
            // 실패 시 직전 값을 유지하되, 한도 초과(429) 중 재시도 폭주를 막기 위해 시각은 갱신
            cache[icao24.hex]?.second
        }
        cache[icao24.hex] = now to result
        if (cache.size > MAX_CACHE_SIZE) cache.entries.removeIf { Duration.between(it.value.first, now) > POSITIVE_TTL }
        return result
    }

    internal companion object {
        val POSITIVE_TTL: Duration = Duration.ofMinutes(10)
        val NEGATIVE_TTL: Duration = Duration.ofMinutes(30)
        const val MAX_CACHE_SIZE = 2000
        private val AIRBORNE = setOf("Departed", "EnRoute", "Approaching")
        private val UTC_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mmX")

        /** 비행 중인 편 우선, 없으면 예정 출발이 지금과 가장 가까운 편 */
        fun pick(flights: List<AdbFlight>, now: Instant): AdbFlight? =
            flights.filter { it.status in AIRBORNE }.maxByOrNull { it.departure?.scheduledTime.toInstant() ?: Instant.MIN }
                ?: flights.minByOrNull { f ->
                    f.departure?.scheduledTime.toInstant()?.let { abs(Duration.between(it, now).toMinutes()) } ?: Long.MAX_VALUE
                }

        fun AdbTime?.toInstant(): Instant? =
            this?.utc?.let { runCatching { OffsetDateTime.parse(it, UTC_FORMAT).toInstant() }.getOrNull() }

        private fun AdbFlight.toSchedule() = FlightSchedule(
            flightNumber = number.replace(" ", ""),
            callsign = callSign?.trim()?.ifBlank { null },
            status = status,
            airline = airline?.name,
            aircraftModel = aircraft?.model,
            departure = departure.toEndpoint(),
            arrival = arrival.toEndpoint(),
        )

        private fun AdbMovement?.toEndpoint() = FlightEndpoint(
            iata = this?.airport?.iata,
            airportName = this?.airport?.name,
            scheduledTime = this?.scheduledTime.toInstant()?.toString(),
            revisedTime = this?.revisedTime.toInstant()?.toString(),
            runwayTime = this?.runwayTime.toInstant()?.toString(),
            terminal = this?.terminal,
            gate = this?.gate,
            checkInDesk = this?.checkInDesk,
            baggageBelt = this?.baggageBelt,
        )

        fun defaultClient(apiKey: String): WebClient = WebClient.builder()
            .baseUrl("https://aerodatabox.p.rapidapi.com")
            .defaultHeader("X-RapidAPI-Key", apiKey)
            .defaultHeader("X-RapidAPI-Host", "aerodatabox.p.rapidapi.com")
            .clientConnector(
                ReactorClientHttpConnector(
                    HttpClient.create()
                        .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 10_000)
                        .responseTimeout(Duration.ofSeconds(15))
                )
            )
            .codecs { it.defaultCodecs().maxInMemorySize(1024 * 1024) }
            .build()
    }
}
