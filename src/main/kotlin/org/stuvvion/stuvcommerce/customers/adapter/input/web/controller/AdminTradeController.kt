package org.stuvvion.stuvcommerce.customers.adapter.input.web.controller

import java.util.UUID
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request.TradeAccountRequest
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.AccountChargeResponse
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.TradeStatementResponse
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.customers.application.port.input.ManageTrade
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

/** Clientes de empresa: sus condiciones, lo que deben y los cobros. Fiar y dar por cobrado son decisiones del propietario. */
@RestController
@RequestMapping("/api/v1/admin/customers")
class AdminTradeController(private val trade: ManageTrade) {
    @GetMapping("/{id}/trade")
    suspend fun statement(auth: Authentication, @PathVariable id: UUID): TradeStatementResponse = trade.statement(auth.organizationId(), id).toResponse()

    @PutMapping("/{id}/trade")
    suspend fun save(auth: Authentication, @PathVariable id: UUID, @RequestBody body: TradeAccountRequest): TradeStatementResponse {
        auth.requireOwner()
        return trade.save(auth.organizationId(), body.toDomain(id)).toResponse()
    }

    @PostMapping("/charges/{ref}/settle")
    suspend fun settle(auth: Authentication, @PathVariable ref: UUID): AccountChargeResponse {
        auth.requireOwner()
        return trade.settle(auth.organizationId(), ref).toResponse()
    }
}
