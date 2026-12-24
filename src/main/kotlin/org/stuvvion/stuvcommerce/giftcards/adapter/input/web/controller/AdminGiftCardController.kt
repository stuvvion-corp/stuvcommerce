package org.stuvvion.stuvcommerce.giftcards.adapter.input.web.controller

import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.giftcards.adapter.input.web.dto.request.GiftCardStatusRequest
import org.stuvvion.stuvcommerce.giftcards.adapter.input.web.dto.request.IssueGiftCardRequest
import org.stuvvion.stuvcommerce.giftcards.adapter.input.web.dto.response.GiftCardResponse
import org.stuvvion.stuvcommerce.giftcards.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.giftcards.application.port.input.ManageGiftCards
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

/** Tarjetas regalo. Emitirlas es crear dinero de la tienda, así que solo lo hace el propietario. No se borran: se desactivan. */
@RestController
@RequestMapping("/api/v1/admin/gift-cards")
class AdminGiftCardController(private val cards: ManageGiftCards) {
    @GetMapping
    suspend fun list(auth: Authentication): List<GiftCardResponse> = cards.list(auth.organizationId()).map { it.toResponse() }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun issue(auth: Authentication, @RequestBody body: IssueGiftCardRequest): GiftCardResponse {
        auth.requireOwner()
        val issued = cards.issue(auth.organizationId(), body.amountCents, body.currency, body.expiresAt, body.note)
        return issued.card.toResponse(issued.code)
    }

    @PutMapping("/{id}/status")
    suspend fun status(auth: Authentication, @PathVariable id: UUID, @RequestBody body: GiftCardStatusRequest): GiftCardResponse {
        auth.requireOwner()
        return cards.setActive(auth.organizationId(), id, body.active).toResponse()
    }
}
