package org.stuvvion.stuvcommerce.catalog.application.service

import java.net.URI
import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.api.CatalogApi
import org.stuvvion.stuvcommerce.catalog.api.SellableProduct
import org.stuvvion.stuvcommerce.catalog.application.port.input.BrowseCatalog
import org.stuvvion.stuvcommerce.catalog.application.port.input.ManageCatalog
import org.stuvvion.stuvcommerce.catalog.application.port.input.Page
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductInput
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductSearch
import org.stuvvion.stuvcommerce.catalog.application.port.input.StoreProduct
import org.stuvvion.stuvcommerce.catalog.application.port.input.StoreSearch
import org.stuvvion.stuvcommerce.catalog.application.port.input.VariantInput
import org.stuvvion.stuvcommerce.catalog.application.port.output.CatalogDuplicate
import org.stuvvion.stuvcommerce.catalog.application.port.output.CategoryRepository
import org.stuvvion.stuvcommerce.catalog.application.port.output.ProductFilter
import org.stuvvion.stuvcommerce.catalog.application.port.output.ProductRepository
import org.stuvvion.stuvcommerce.catalog.domain.model.Category
import org.stuvvion.stuvcommerce.catalog.domain.model.CategoryTree
import org.stuvvion.stuvcommerce.catalog.domain.model.Product
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductImage
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductOption
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductStatus
import org.stuvvion.stuvcommerce.catalog.domain.model.Variant
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.inventory.api.InventoryApi
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.Cents
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.Currency
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.folded
import org.stuvvion.stuvcommerce.shared.domain.slugified

class CatalogService(
    private val repo: ProductRepository,
    private val categories: CategoryRepository,
    private val inventory: InventoryApi,
    private val entitlements: EntitlementsGate,
    private val tx: TransactionRunner,
    private val clock: Clock,
) : ManageCatalog, BrowseCatalog, CatalogApi {

    // ---- panel ----

    override suspend fun create(organizationId: UUID, input: ProductInput): Product {
        if (input.status != ProductStatus.ARCHIVED) requireRoom(organizationId)
        val now = clock.instant()
        val slug = input.slug?.trim()?.ifEmpty { null }?.let(::slug) ?: freeSlug(organizationId, input.name)
        val p = build(organizationId, UUID.randomUUID(), slug, input).copy(createdAt = now, updatedAt = now)
        return save { repo.insert(p, searchText(p)) }.let { p }
    }

    override suspend fun replace(organizationId: UUID, id: UUID, input: ProductInput): Product {
        val current = get(organizationId, id)
        if (current.status == ProductStatus.ARCHIVED && input.status != ProductStatus.ARCHIVED) requireRoom(organizationId)
        val slug = input.slug?.trim()?.ifEmpty { null }?.let(::slug) ?: current.slug
        val p = build(organizationId, id, slug, input).copy(createdAt = current.createdAt, updatedAt = clock.instant())
        return save { repo.update(p, searchText(p)) }.let { p }
    }

    override suspend fun setStatus(organizationId: UUID, id: UUID, status: ProductStatus): Product {
        val current = get(organizationId, id)
        if (current.status == ProductStatus.ARCHIVED && status != ProductStatus.ARCHIVED) requireRoom(organizationId)
        val p = current.copy(status = status, updatedAt = clock.instant())
        return save { repo.update(p, searchText(p)) }.let { p }
    }

    override suspend fun get(organizationId: UUID, id: UUID): Product = repo.find(organizationId, id) ?: throw NotFoundException("product not found")

    override suspend fun search(organizationId: UUID, search: ProductSearch): Page<Product> = page(search.page, search.limit.coerceIn(1, 200)) { limit, offset ->
        val inCategory = search.categoryId?.let { CategoryTree(categories.list(organizationId)).withDescendants(it) }
        repo.list(organizationId, ProductFilter(text(search.text), search.status, inCategory), limit, offset)
    }

    // ---- tienda ----

    override suspend fun products(organizationId: UUID, search: StoreSearch): Page<StoreProduct> {
        if (search.ids.isNotEmpty()) {
            if (search.ids.size > MAX_IDS) throw InvalidInputException("at most $MAX_IDS ids")
            val found = repo.list(organizationId, ProductFilter(status = ProductStatus.ACTIVE, ids = search.ids, onSaleOnly = true), MAX_IDS, 0).associateBy { it.id }
            return Page(withStock(organizationId, search.ids.distinct().mapNotNull { found[it] }), null)
        }
        val inCategory = search.categorySlug?.let { slug ->
            val all = categories.list(organizationId)
            all.firstOrNull { it.slug == slug }?.let { CategoryTree(all).withDescendants(it.id) } ?: throw NotFoundException("category not found")
        }
        val filter = ProductFilter(text(search.text), ProductStatus.ACTIVE, inCategory, onSaleOnly = true, sort = search.sort)
        val found = page(search.page, search.limit.coerceIn(1, 100)) { limit, offset -> repo.list(organizationId, filter, limit, offset) }
        return Page(withStock(organizationId, found.items), found.nextPage)
    }

    override suspend fun product(organizationId: UUID, slug: String): StoreProduct =
        repo.findBySlug(organizationId, slug)?.takeIf { it.onSale.isNotEmpty() }?.let { withStock(organizationId, listOf(it)).single() } ?: throw NotFoundException("product not found")

    override suspend fun categories(organizationId: UUID): List<Category> = categories.list(organizationId)

    override suspend fun sellable(organizationId: UUID, sku: String): SellableProduct? {
        val (p, v) = repo.findBySku(organizationId, sku) ?: return null
        if (v !in p.onSale) return null
        return SellableProduct(v.sku, if (v.title.isEmpty()) p.name else "${p.name} · ${v.title}", v.price.value, p.currency.code, p.slug, v.imageUrl ?: p.images.firstOrNull()?.url, p.vatPercent)
    }

    // ---- reglas ----

    private suspend fun requireRoom(organizationId: UUID) {
        val e = entitlements.forOrganization(organizationId)
        if (!e.active) throw EntitlementException("subscription is not active")
        e.productLimit?.let { max -> if (repo.countInPlan(organizationId) >= max) throw EntitlementException("product limit reached ($max)") }
    }

    private suspend fun save(write: suspend () -> Unit) = try {
        tx.inTransaction { write() }
    } catch (e: CatalogDuplicate) { throw ConflictException("${e.field} already exists") }

    private suspend fun build(org: UUID, id: UUID, slug: String, i: ProductInput): Product {
        val options = i.options.map { ProductOption(required("option name", it.name, 40), it.values.map { v -> required("option value", v, 60) }) }
        if (options.size > 3) throw InvalidInputException("a product has at most 3 options")
        if (options.map { it.name.folded() }.toSet().size != options.size) throw InvalidInputException("option names must be different")
        if (options.any { it.values.isEmpty() || it.values.toSet().size != it.values.size }) throw InvalidInputException("each option needs different values")
        if (i.variants.isEmpty() || i.variants.size > MAX_VARIANTS) throw InvalidInputException("a product has 1 to $MAX_VARIANTS variants")
        val variants = i.variants.map { variant(it, options) }
        if (variants.map { it.sku }.toSet().size != variants.size) throw InvalidInputException("variants must have different skus")
        if (variants.map { it.optionValues }.toSet().size != variants.size) throw InvalidInputException("two variants have the same options")
        if (i.images.size > 20) throw InvalidInputException("a product has at most 20 images")
        val inCategories = i.categoryIds.distinct()
        if (inCategories.size > 20 || (inCategories.isNotEmpty() && !categories.list(org).map { it.id }.containsAll(inCategories))) throw InvalidInputException("unknown category")
        val now = clock.instant()
        return Product(
            id, org, slug, required("name", i.name, 200), i.description.trim().also { if (it.length > 20_000) throw InvalidInputException("description is too long") },
            optional("brand", i.brand, 120), i.status, currency(i.currency), options, variants, i.images.map { ProductImage(imageUrl(it.url), optional("image alt", it.alt, 300)) },
            inCategories, optional("seoTitle", i.seoTitle, 200), optional("seoDescription", i.seoDescription, 500), now, now,
            i.vatPercent?.also { if (it !in setOf(0, 5, 15)) throw InvalidInputException("vatPercent must be 0, 5 or 15") },
        )
    }

    private fun variant(v: VariantInput, options: List<ProductOption>): Variant {
        val values = v.optionValues.map { it.trim() }
        if (values.size != options.size || values.zip(options).any { (value, o) -> value !in o.values }) throw InvalidInputException("variant ${v.sku} must have a value of each option")
        val price = cents(v.priceCents)
        val before = v.compareAtCents?.let(::cents)
        if (before != null && before.value <= price.value) throw InvalidInputException("compareAtCents must be higher than priceCents")
        return Variant(sku(v.sku), price, before, values, v.imageUrl?.trim()?.ifEmpty { null }?.let(::imageUrl), v.active)
    }

    /** Si el nombre ya está en uso añade un número: `cafe`, `cafe-2`… */
    private suspend fun freeSlug(org: UUID, name: String): String {
        val base = name.slugified().ifEmpty { "producto" }
        for (n in 1..50) { val s = if (n == 1) base else "$base-$n"; if (!repo.slugTaken(org, s)) return s }
        return "$base-${UUID.randomUUID().toString().take(8)}"
    }

    private suspend fun withStock(org: UUID, products: List<Product>): List<StoreProduct> {
        val stock = inventory.available(org, products.flatMap { p -> p.onSale.map { it.sku } })
        return products.map { p -> StoreProduct(p, p.onSale.associate { it.sku to (stock[it.sku] ?: 0L) }) }
    }

    private suspend fun <T> page(page: Int, limit: Int, fetch: suspend (Int, Long) -> List<T>): Page<T> {
        if (page !in 1..10_000) throw InvalidInputException("invalid page")
        val rows = fetch(limit + 1, (page - 1L) * limit)
        return Page(rows.take(limit), if (rows.size > limit) page + 1 else null)
    }

    private fun searchText(p: Product) = (listOf(p.name, p.brand.orEmpty()) + p.variants.map { it.sku }).joinToString(" ").folded()
    private fun text(q: String?) = q?.folded()?.take(100)?.ifEmpty { null }
    private fun sku(v: String): String = v.trim().uppercase().also { if (it.length > 64 || !SKU.matches(it)) throw InvalidInputException("invalid sku") }
    private fun cents(v: Long) = if (v in 0..MAX_CENTS) Cents(v) else throw InvalidInputException("invalid price")
    private fun currency(v: String) = try { Currency(v.trim().uppercase()) } catch (e: IllegalArgumentException) { throw InvalidInputException(e.message ?: "invalid currency") }

    internal companion object {
        const val MAX_VARIANTS = 100
        const val MAX_IDS = 50
        const val MAX_CENTS = 100_000_000_00L
        private val SKU = Regex("^[A-Z0-9][A-Z0-9._-]*$")

        fun slug(v: String): String = v.slugified().ifEmpty { throw InvalidInputException("invalid slug") }
        fun required(field: String, v: String, max: Int): String = v.trim().also { if (it.isEmpty() || it.length > max) throw InvalidInputException("$field must have 1 to $max characters") }
        fun optional(field: String, v: String?, max: Int): String? = v?.trim()?.ifEmpty { null }?.also { if (it.length > max) throw InvalidInputException("$field must have at most $max characters") }
        /** Solo https: las imágenes se muestran en la web del comercio. */
        fun imageUrl(v: String): String = v.trim().also {
            val uri = runCatching { URI(it) }.getOrNull()
            if (it.length > 2048 || uri?.scheme?.lowercase() != "https" || uri.host.isNullOrEmpty()) throw InvalidInputException("image urls must be https")
        }
    }
}
