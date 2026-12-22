package org.stuvvion.stuvcommerce.payments.adapter.input.web.controller

import jakarta.validation.Valid
import java.time.Instant
import java.util.UUID
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.request.NuveiAccountRequest
import org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.request.ResolvePaymentRequest
import org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.response.NuveiAccountResponse
import org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.response.PaymentPageResponse
import org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.response.PaymentResponse
import org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.payments.application.port.input.ManageNuveiAccount
import org.stuvvion.stuvcommerce.payments.application.port.input.ManagePayments
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentStatus
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

@RestController
@RequestMapping("/api/v1/admin/payments")
class AdminPaymentController(private val payments: ManagePayments, private val accounts: ManageNuveiAccount) {

    @GetMapping
    suspend fun list(
        auth: Authentication, @RequestParam(required = false) status: PaymentStatus?, @RequestParam(defaultValue = "50") limit: Int, @RequestParam(required = false) before: Instant?,
    ): PaymentPageResponse {
        val items = payments.list(auth.organizationId(), status, limit, before)
        return PaymentPageResponse(items.map { it.toResponse() }, if (items.size == limit.coerceIn(1, 200)) items.last().createdAt else null)
    }

    /** Pago enviado cuyo resultado se perdió. Con `transactionId` se consulta a Nuvei; sin él, el propietario declara que no se cobró. */
    @PostMapping("/{id}/resolve")
    suspend fun resolve(auth: Authentication, @PathVariable id: UUID, @Valid @RequestBody body: ResolvePaymentRequest): PaymentResponse {
        auth.requireOwner()
        val transaction = body.transactionId?.takeIf { it.isNotBlank() }
        return (if (transaction == null) payments.markNotCharged(auth.organizationId(), id) else payments.confirmWithTransaction(auth.organizationId(), id, transaction)).toResponse()
    }

    @GetMapping("/nuvei")
    suspend fun account(auth: Authentication): NuveiAccountResponse {
        auth.requireOwner()
        return accounts.account(auth.organizationId()).toResponse(auth.organizationId())
    }

    @PutMapping("/nuvei")
    suspend fun save(auth: Authentication, @Valid @RequestBody body: NuveiAccountRequest): NuveiAccountResponse {
        auth.requireOwner()
        return accounts.save(auth.organizationId(), body.toInput()).toResponse(auth.organizationId())
    }
}
