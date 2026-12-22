package org.stuvvion.stuvcommerce.observability.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.observability.domain.model.ApiHealth
import org.stuvvion.stuvcommerce.observability.domain.model.RecordedRequest
import org.stuvvion.stuvcommerce.observability.domain.model.RequestLog
import org.stuvvion.stuvcommerce.observability.domain.model.StatusRange

interface RequestLogRepository {
    suspend fun insert(logs: List<RequestLog>)
    suspend fun health(org: UUID, from: Instant, to: Instant, routes: Int): ApiHealth
    suspend fun list(org: UUID, from: Instant, status: StatusRange?, before: Long?, limit: Int): List<RecordedRequest>
    /** Borra registros anteriores a [before], por lotes. */
    suspend fun prune(before: Instant)
}
