package org.stuvvion.stuvcommerce.catalog.application.service

import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.api.CatalogApi
import org.stuvvion.stuvcommerce.catalog.api.SellableProduct
import org.stuvvion.stuvcommerce.catalog.application.port.input.ManageCatalog
import org.stuvvion.stuvcommerce.catalog.application.port.output.ProductRepository
import org.stuvvion.stuvcommerce.catalog.domain.model.Product
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.shared.domain.Cents
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.Currency
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

class CatalogService(
    private val repo: ProductRepository,
    private val entitlements: EntitlementsGate,
    private val clock: Clock,
) : ManageCatalog, CatalogApi {

    override suspend fun create(organizationId: UUID, sku: String, name: String, priceCents: Long, currency: String): Product {
        val e = entitlements.forOrganization(organizationId)
        if (!e.active) throw EntitlementException("subscription is not active")
        e.productLimit?.let { max -> if (repo.count(organizationId) >= max) throw EntitlementException("product limit reached ($max)") }
        val p = Product(
            UUID.randomUUID(), organizationId, normalizeSku(sku), name.trim().also { if (it.isEmpty()) throw InvalidInputException("name is required") },
            cents(priceCents), currency(currency), true, clock.instant(),
        )
        if (!repo.insert(p)) throw ConflictException("sku already exists")
        return p
    }

    override suspend fun update(organizationId: UUID, sku: String, name: String?, priceCents: Long?, active: Boolean?): Product {
        val cur = get(organizationId, sku)
        val next = cur.copy(name = name?.trim()?.takeIf { it.isNotEmpty() } ?: cur.name, price = priceCents?.let(::cents) ?: cur.price, active = active ?: cur.active)
        repo.update(next)
        return next
    }

    override suspend fun get(organizationId: UUID, sku: String): Product =
        repo.find(organizationId, normalizeSku(sku)) ?: throw NotFoundException("product not found")

    override suspend fun list(organizationId: UUID, limit: Int, afterSku: String?): List<Product> =
        repo.list(organizationId, limit.coerceIn(1, 200), afterSku)

    override suspend fun sellable(organizationId: UUID, sku: String): SellableProduct? =
        repo.find(organizationId, sku)?.takeIf { it.active }?.let { SellableProduct(it.sku, it.name, it.price.value, it.currency.code) }

    override suspend fun listSellable(organizationId: UUID, limit: Int, afterSku: String?): List<SellableProduct> =
        repo.list(organizationId, limit.coerceIn(1, 100), afterSku?.uppercase(), activeOnly = true).map { SellableProduct(it.sku, it.name, it.price.value, it.currency.code) }

    private fun normalizeSku(sku: String): String = sku.trim().uppercase().also {
        if (it.isEmpty() || it.length > 64 || !SKU.matches(it)) throw InvalidInputException("invalid sku")
    }
    private fun cents(v: Long) = try { Cents(v) } catch (e: IllegalArgumentException) { throw InvalidInputException(e.message ?: "invalid price") }
    private fun currency(v: String) = try { Currency(v.uppercase()) } catch (e: IllegalArgumentException) { throw InvalidInputException(e.message ?: "invalid currency") }

    private companion object { val SKU = Regex("^[A-Z0-9][A-Z0-9._-]*$") }
}
