package org.stuvvion.stuvcommerce.observability.application.service

import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.observability.application.port.input.Overview
import org.stuvvion.stuvcommerce.observability.application.port.input.QueryObservability
import org.stuvvion.stuvcommerce.observability.application.port.input.RequestPage
import org.stuvvion.stuvcommerce.observability.application.port.output.RequestLogRepository
import org.stuvvion.stuvcommerce.observability.domain.model.Period
import org.stuvvion.stuvcommerce.observability.domain.model.StatusRange
import org.stuvvion.stuvcommerce.payments.api.PaymentHealthApi
import org.stuvvion.stuvcommerce.payments.api.PaymentsApi
import org.stuvvion.stuvcommerce.saga.api.CheckoutHealthApi

class ObservabilityService(
    private val requests: RequestLogRepository, private val checkouts: CheckoutHealthApi, private val paymentHealth: PaymentHealthApi,
    private val payments: PaymentsApi, private val clock: Clock,
) : QueryObservability {

    override suspend fun overview(organizationId: UUID, period: Period): Overview {
        val to = clock.instant()
        val from = to.minus(period.length)
        return Overview(
            period, from, checkouts.totals(organizationId, from, to), checkouts.totals(organizationId, from.minus(period.length), from),
            checkouts.duration(organizationId, from, to), checkouts.series(organizationId, from, to, period.bucket), checkouts.failures(organizationId, from, to, TOP),
            paymentHealth.totals(organizationId, from, to), paymentHealth.declines(organizationId, from, to, TOP),
            payments.ready(organizationId), checkouts.awaitingPerson(organizationId), paymentHealth.awaitingPerson(organizationId),
            paymentHealth.notices(organizationId, from, to), requests.health(organizationId, from, to, TOP),
        )
    }

    override suspend fun requests(organizationId: UUID, period: Period, status: StatusRange?, before: Long?, limit: Int): RequestPage {
        val size = limit.coerceIn(1, 200)
        val rows = requests.list(organizationId, clock.instant().minus(period.length), status, before, size + 1)
        return RequestPage(rows.take(size), if (rows.size > size) rows[size - 1].id else null)
    }

    private companion object { const val TOP = 10 }
}
