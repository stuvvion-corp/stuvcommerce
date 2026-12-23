package org.stuvvion.stuvcommerce.promotions.application.service

import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.promotions.api.DiscountIssue
import org.stuvvion.stuvcommerce.promotions.api.DiscountResult
import org.stuvvion.stuvcommerce.promotions.api.PromotionsApi
import org.stuvvion.stuvcommerce.promotions.application.port.input.DiscountInput
import org.stuvvion.stuvcommerce.promotions.application.port.input.ManageDiscounts
import org.stuvvion.stuvcommerce.promotions.application.port.output.DiscountRepository
import org.stuvvion.stuvcommerce.promotions.domain.model.Discount
import org.stuvvion.stuvcommerce.promotions.domain.model.DiscountKind
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

class DiscountService(private val repo: DiscountRepository, private val tx: TransactionRunner, private val clock: Clock) : ManageDiscounts, PromotionsApi {

    override suspend fun evaluate(organizationId: UUID, code: String, currency: String, subtotalCents: Long, customerEmail: String?): DiscountResult {
        val d = repo.find(organizationId, code.trim().uppercase()) ?: return DiscountResult.Rejected(DiscountIssue.UNKNOWN)
        d.issue(clock.instant(), currency, subtotalCents)?.let { return DiscountResult.Rejected(it) }
        if (d.oncePerCustomer && customerEmail != null && repo.usedBy(d.id, customerEmail)) return DiscountResult.Rejected(DiscountIssue.ALREADY_USED)
        return DiscountResult.Applied(d.code, d.amountOff(subtotalCents), d.kind == DiscountKind.FREE_SHIPPING)
    }

    override suspend fun redeem(organizationId: UUID, ref: UUID, code: String, customerEmail: String) = tx.inTransaction {
        val d = repo.find(organizationId, code) ?: throw rejected(DiscountIssue.UNKNOWN)
        if (!repo.insertRedemption(organizationId, ref, d.id, customerEmail, clock.instant())) return@inTransaction
        if (!repo.takeUse(d.id)) throw rejected(DiscountIssue.USED_UP)
        if (d.oncePerCustomer && repo.usedBy(d.id, customerEmail, exceptRef = ref)) throw rejected(DiscountIssue.ALREADY_USED)
    }

    override suspend fun release(organizationId: UUID, ref: UUID) = tx.inTransaction { repo.release(organizationId, ref) }

    override suspend fun list(organizationId: UUID): List<Discount> = repo.list(organizationId)

    override suspend fun create(organizationId: UUID, input: DiscountInput): Discount {
        if (repo.list(organizationId).size >= MAX) throw ConflictException("at most $MAX discount codes")
        return build(organizationId, UUID.randomUUID(), input).also { if (!repo.insert(it)) throw ConflictException("code already exists") }
    }

    override suspend fun update(organizationId: UUID, id: UUID, input: DiscountInput): Discount {
        val current = repo.list(organizationId).firstOrNull { it.id == id } ?: throw NotFoundException("discount not found")
        return build(organizationId, id, input).copy(used = current.used, createdAt = current.createdAt).also { if (!repo.update(it)) throw ConflictException("code already exists") }
    }

    private fun build(org: UUID, id: UUID, i: DiscountInput): Discount {
        val code = i.code.trim().uppercase()
        if (!CODE.matches(code)) throw InvalidInputException("the code must have 3 to 40 letters, numbers, dashes or underscores")
        if (i.kind == DiscountKind.PERCENT && i.percent !in 1..100) throw InvalidInputException("percent must be between 1 and 100")
        if (i.kind == DiscountKind.FIXED && (i.amountCents == null || i.amountCents !in 1..MAX_CENTS)) throw InvalidInputException("amountCents is required")
        // Un mínimo de compra es un importe: necesita moneda igual que un descuento fijo.
        val currency = i.currency?.trim()?.uppercase()?.ifEmpty { null }
        if (currency != null && (currency.length != 3 || !currency.all { it in 'A'..'Z' })) throw InvalidInputException("invalid currency")
        if (currency == null && (i.kind == DiscountKind.FIXED || i.minSubtotalCents > 0)) throw InvalidInputException("currency is required")
        if (i.minSubtotalCents !in 0..MAX_CENTS) throw InvalidInputException("invalid minimum")
        if (i.usageLimit != null && i.usageLimit < 1) throw InvalidInputException("usageLimit must be at least 1")
        if (i.startsAt != null && i.endsAt != null && i.endsAt <= i.startsAt) throw InvalidInputException("endsAt must be after startsAt")
        return Discount(
            id, org, code, i.kind, i.percent.takeIf { i.kind == DiscountKind.PERCENT }, i.amountCents.takeIf { i.kind == DiscountKind.FIXED }, currency,
            i.minSubtotalCents, i.usageLimit, i.oncePerCustomer, i.startsAt, i.endsAt, i.active, 0, clock.instant(),
        )
    }

    private fun rejected(issue: DiscountIssue) = ConflictException("discount_${issue.name.lowercase()}")

    private companion object { val CODE = Regex("^[A-Z0-9_-]{3,40}$"); const val MAX = 500; const val MAX_CENTS = 100_000_000_00L }
}
