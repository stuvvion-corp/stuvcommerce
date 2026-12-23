package org.stuvvion.stuvcommerce.observability

import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking
import org.stuvvion.stuvcommerce.observability.application.port.output.RequestLogRepository
import org.stuvvion.stuvcommerce.observability.application.service.RequestLogBuffer
import org.stuvvion.stuvcommerce.observability.domain.model.ApiHealth
import org.stuvvion.stuvcommerce.observability.domain.model.Period
import org.stuvvion.stuvcommerce.observability.domain.model.RecordedRequest
import org.stuvvion.stuvcommerce.observability.domain.model.RequestLog
import org.stuvvion.stuvcommerce.observability.domain.model.StatusRange
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException

class ObservabilityTest {
    private class Recording : RequestLogRepository {
        val batches = mutableListOf<Int>()
        override suspend fun insert(logs: List<RequestLog>) { batches += logs.size }
        override suspend fun health(org: UUID, from: Instant, to: Instant, routes: Int) = ApiHealth(0, 0, 0, 0, 0, emptyList())
        override suspend fun list(org: UUID, from: Instant, status: StatusRange?, before: Long?, limit: Int) = emptyList<RecordedRequest>()
        override suspend fun prune(before: Instant) {}
    }
    private val entry = RequestLog(UUID.randomUUID(), UUID.randomUUID(), "GET", "/store/v1/products", 200, 5, null, null, Instant.EPOCH)

    @Test fun `period and status are validated`() {
        assertEquals(Period.WEEK, Period.of(null))
        assertEquals(StatusRange(500, 599), StatusRange.of("5xx"))
        assertEquals(StatusRange(404, 404), StatusRange.of("404"))
        listOf("9xx", "abc", "42").forEach { assertFailsWith<InvalidInputException>(it) { StatusRange.of(it) } }
        assertFailsWith<InvalidInputException> { Period.of("1y") }
    }

    @Test fun `requests are saved in batches and never wait for the database`() = runBlocking<Unit> {
        val repo = Recording()
        val buffer = RequestLogBuffer(repo)
        repeat(12_000) { buffer.record(entry) }          // más de lo que cabe: se descartan, no se bloquea
        buffer.flush(4_000)
        assertEquals(10_000, repo.batches.sum())
        assertEquals(listOf(4_000, 4_000, 2_000), repo.batches)
    }
}
