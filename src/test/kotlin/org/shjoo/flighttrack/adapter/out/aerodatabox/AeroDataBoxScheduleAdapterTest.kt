package org.shjoo.flighttrack.adapter.out.aerodatabox

import kotlinx.coroutines.runBlocking
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AeroDataBoxScheduleAdapterTest {

    // 실제 응답(2026-12-16, HL7637)을 줄인 것: 직전 편(도착 완료)과 현재 편(비행 중)
    private val hl7637 = """[
      {"number":"KE 12","callSign":"KAL012","status":"Arrived","airline":{"name":"Korean Air"},
       "departure":{"airport":{"iata":"LAX","name":"Los Angeles"},"scheduledTime":{"utc":"2026-12-15 06:00Z"}},
       "arrival":{"airport":{"iata":"ICN","name":"Seoul Incheon"},"scheduledTime":{"utc":"2026-12-15 18:50Z"}}},
      {"number":"KE 17","callSign":"KAL017","status":"EnRoute","airline":{"name":"Korean Air"},"aircraft":{"model":"Boeing 747"},
       "departure":{"airport":{"iata":"ICN","name":"Seoul Incheon"},"scheduledTime":{"utc":"2026-12-16 05:30Z"},
                    "revisedTime":{"utc":"2026-12-16 05:52Z"},"terminal":"2","gate":"232","checkInDesk":"ABCD"},
       "arrival":{"airport":{"iata":"LAX","name":"Los Angeles"},"scheduledTime":{"utc":"2026-12-16 16:30Z"},
                  "revisedTime":{"utc":"2026-12-16 15:53Z"},"terminal":"B"}}
    ]"""

    private var now = Instant.parse("2026-12-16T12:00:00Z")
    private var status = HttpStatus.OK
    private var calls = 0
    private val client = WebClient.builder().baseUrl("https://aerodatabox.p.rapidapi.com")
        .exchangeFunction {
            calls++
            Mono.just(ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .body(if (status == HttpStatus.OK) hl7637 else """{"message":"quota"}""").build())
        }.build()
    private val adapter = AeroDataBoxScheduleAdapter(client) { now }

    @Test
    fun `picks the airborne leg and maps times to ISO UTC`() = runBlocking<Unit> {
        val s = adapter.fetchSchedule("KAL017")!!
        assertEquals("KE17", s.flightNumber)
        assertEquals("KAL017", s.callsign)
        assertEquals("ICN", s.departure.iata); assertEquals("LAX", s.arrival.iata)
        assertEquals("2026-12-16T05:52:00Z", s.departure.revisedTime)
        assertEquals("232", s.departure.gate); assertEquals("B", s.arrival.terminal)
    }

    @Test
    fun `caches per callsign and keeps last value when the quota runs out`() = runBlocking<Unit> {
        adapter.fetchSchedule("KAL017")
        adapter.fetchSchedule("KAL017")
        assertEquals(1, calls)

        now += Duration.ofMinutes(11)
        status = HttpStatus.TOO_MANY_REQUESTS
        assertEquals("KE17", adapter.fetchSchedule("KAL017")?.flightNumber)
        assertEquals(2, calls)
    }

    @Test
    fun `ignores the same flight number from another day`() = runBlocking<Unit> {
        now += Duration.ofDays(2)
        assertNull(adapter.fetchSchedule("KAL017"))
    }

    @Test
    fun `does not spend quota on registration callsigns`() = runBlocking<Unit> {
        assertNull(adapter.fetchSchedule("HL8277"))
        assertEquals(0, calls)
    }

    @Test
    fun `disabled without an api key`() = runBlocking<Unit> {
        assertNull(AeroDataBoxScheduleAdapter("").fetchSchedule("KAL017"))
    }
}
