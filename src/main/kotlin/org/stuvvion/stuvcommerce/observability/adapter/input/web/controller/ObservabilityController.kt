package org.stuvvion.stuvcommerce.observability.adapter.input.web.controller

import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.observability.adapter.input.web.dto.response.ObservabilityOverviewResponse
import org.stuvvion.stuvcommerce.observability.adapter.input.web.dto.response.RequestPageResponse
import org.stuvvion.stuvcommerce.observability.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.observability.application.port.input.QueryObservability
import org.stuvvion.stuvcommerce.observability.domain.model.Period
import org.stuvvion.stuvcommerce.observability.domain.model.StatusRange
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

/** `period`: `24h`, `7d` (por defecto) o `30d`. Solo OWNER. */
@RestController
@RequestMapping("/api/v1/admin/observability")
class ObservabilityController(private val observability: QueryObservability) {

    @GetMapping("/overview")
    suspend fun overview(auth: Authentication, @RequestParam(required = false) period: String?): ObservabilityOverviewResponse {
        auth.requireOwner()
        return observability.overview(auth.organizationId(), Period.of(period)).toResponse()
    }

    @GetMapping("/requests")
    suspend fun requests(
        auth: Authentication, @RequestParam(required = false) period: String?, @RequestParam(required = false) status: String?,
        @RequestParam(required = false) before: Long?, @RequestParam(defaultValue = "50") limit: Int,
    ): RequestPageResponse {
        auth.requireOwner()
        return observability.requests(auth.organizationId(), Period.of(period), StatusRange.of(status), before, limit).toResponse()
    }
}
