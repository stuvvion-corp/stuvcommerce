package org.stuvvion.stuvcommerce.carts.application.service

import java.time.Clock
import java.time.Duration
import org.stuvvion.stuvcommerce.notifications.api.NoticeLine
import org.stuvvion.stuvcommerce.notifications.api.NotificationsApi
import java.util.UUID
import org.stuvvion.stuvcommerce.carts.api.CartLineSnapshot
import org.stuvvion.stuvcommerce.carts.api.CartSnapshot
import org.stuvvion.stuvcommerce.carts.api.CartsApi
import org.stuvvion.stuvcommerce.carts.application.port.input.ManageCart
import org.stuvvion.stuvcommerce.carts.application.port.input.Shopper
import org.stuvvion.stuvcommerce.carts.application.port.output.CartRepository
import org.stuvvion.stuvcommerce.carts.domain.model.Cart
import org.stuvvion.stuvcommerce.carts.domain.model.CartItem
import org.stuvvion.stuvcommerce.carts.domain.model.CartLineIssue
import org.stuvvion.stuvcommerce.carts.domain.model.CartStatus
import org.stuvvion.stuvcommerce.carts.domain.model.PricedCart
import org.stuvvion.stuvcommerce.carts.domain.model.PricedCartLine
import org.stuvvion.stuvcommerce.catalog.api.CatalogApi
import org.stuvvion.stuvcommerce.customers.api.CustomerRef
import org.stuvvion.stuvcommerce.customers.api.CustomersApi
import org.stuvvion.stuvcommerce.inventory.api.InventoryApi
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.UnauthenticatedException
import org.stuvvion.stuvcommerce.stores.api.StoreDirectory

/**
 * El id del carrito (UUID aleatorio) es la llave de un carrito anónimo; no contiene datos personales. En cuanto es de un comprador, exige su sesión.
 * Los precios y la disponibilidad se calculan en cada lectura: el navegador nunca los envía.
 */
class CartService(
    private val repo: CartRepository,
    private val catalog: CatalogApi,
    private val inventory: InventoryApi,
    private val customers: CustomersApi,
    private val stores: StoreDirectory,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val notifications: NotificationsApi,
) : ManageCart, CartsApi {

    /** Avisa de los carritos con comprador sin cambios desde hace un día. Cada carrito, una vez. Devuelve cuántos avisos quedaron en cola. */
    suspend fun remindAbandoned(limit: Int): Int {
        val now = clock.instant()
        var sent = 0
        for (org in notifications.cartReminderOrganizations()) tx.inTransaction {
            for (cart in repo.claimIdle(org, now - REMINDER_LIMIT, now - REMINDER_AFTER, now, limit)) {
                val contact = customers.reminderContact(org, cart.customerId!!) ?: continue
                val lines = price(cart).lines.filter { it.issue == null }.map { NoticeLine(it.product!!.name, it.quantity, it.unitCents * it.quantity) }
                if (lines.isEmpty()) continue
                notifications.cartReminder(org, cart.id, contact.email, lines, cart.currency)
                sent++
            }
        }
        return sent
    }

    override suspend fun open(shopper: Shopper, currency: String?): PricedCart {
        val customer = customers.authenticate(shopper.organizationId, shopper.customerToken)
        val code = currency(shopper, currency)
        existing(shopper, customer, code)?.let { return price(it) }
        val cart = Cart(UUID.randomUUID(), shopper.organizationId, shopper.storeId, customer?.id, code, CartStatus.OPEN, null, emptyList(), clock.instant())
        if (repo.insert(cart, clock.instant())) return price(cart)
        return price(existing(shopper, customer, code) ?: throw ConflictException("cart changed; retry")) // otra pestaña lo creó a la vez
    }

    override suspend fun get(shopper: Shopper, cartId: UUID): PricedCart {
        val customer = customers.authenticate(shopper.organizationId, shopper.customerToken)
        return price(visible(repo.find(shopper.organizationId, cartId), customer?.id))
    }

    override suspend fun setQuantity(shopper: Shopper, cartId: UUID, sku: String, quantity: Int): PricedCart {
        if (quantity !in 0..MAX_QUANTITY) throw InvalidInputException("quantity must be between 0 and $MAX_QUANTITY")
        val code = sku.trim().uppercase()
        val customer = customers.authenticate(shopper.organizationId, shopper.customerToken)
        tx.inTransaction {
            val cart = editable(visible(repo.lock(shopper.organizationId, cartId), customer?.id))
            if (quantity == 0) repo.removeItem(cartId, code)
            else {
                val product = catalog.sellable(shopper.organizationId, code) ?: throw NotFoundException("product not available")
                if (product.currency != cart.currency) throw InvalidInputException("product currency differs from the cart")
                if (cart.items.none { it.sku == code } && cart.items.size >= MAX_LINES) throw InvalidInputException("a cart holds at most $MAX_LINES products")
                repo.putItem(cartId, code, quantity, clock.instant())
            }
            repo.touch(shopper.organizationId, cartId, clock.instant())
        }
        return price(repo.find(shopper.organizationId, cartId)!!)
    }

    override suspend fun claim(shopper: Shopper, cartId: UUID): PricedCart {
        val org = shopper.organizationId
        val customer = customers.authenticate(org, shopper.customerToken) ?: throw UnauthenticatedException("sign in required")
        val target = tx.inTransaction {
            val cart = editable(visible(repo.lock(org, cartId), customer.id))
            if (cart.customerId != null) return@inTransaction cart.id
            val own = repo.findOpen(org, customer.id, cart.storeId, cart.currency)?.let { repo.lock(org, it.id) }?.takeIf { it.status == CartStatus.OPEN }
            if (own == null) { repo.assign(org, cart.id, customer.id, clock.instant()); return@inTransaction cart.id }
            merge(own, cart).forEach { repo.putItem(own.id, it.sku, it.quantity, clock.instant()) }
            repo.markMerged(org, cart.id, clock.instant())
            repo.touch(org, own.id, clock.instant())
            own.id
        }
        return price(repo.find(org, target)!!)
    }

    override suspend fun beginCheckout(organizationId: UUID, cartId: UUID, customerId: UUID?, checkoutId: UUID): CartSnapshot = tx.inTransaction {
        val cart = visible(repo.lock(organizationId, cartId), customerId)
        when {
            cart.status == CartStatus.OPEN -> repo.markCheckout(organizationId, cartId, checkoutId, clock.instant())
            cart.status == CartStatus.CHECKOUT && cart.checkoutId == checkoutId -> Unit // reintento del mismo checkout
            cart.status == CartStatus.CHECKOUT -> throw ConflictException("this cart already has a payment in progress")
            else -> throw ConflictException("this cart is closed")
        }
        purchasable(cart)
    }

    override suspend fun snapshot(organizationId: UUID, cartId: UUID, customerId: UUID?): CartSnapshot = purchasable(visible(repo.find(organizationId, cartId), customerId))

    private suspend fun purchasable(cart: Cart): CartSnapshot {
        val priced = price(cart)
        if (priced.lines.isEmpty()) throw InvalidInputException("the cart is empty")
        priced.lines.firstOrNull { it.issue != null }?.let { throw ConflictException("${it.issue!!.name.lowercase()}: ${it.sku}") }
        return CartSnapshot(cart.currency, priced.lines.map { CartLineSnapshot(it.sku, it.quantity, it.product!!.name, it.unitCents, it.product.vatPercent) })
    }

    /** Si el comprador abrió otro carrito mientras tanto, solo puede quedar uno abierto: el recuperado se une a ese. */
    override suspend fun reopen(organizationId: UUID, checkoutId: UUID) = tx.inTransaction {
        val cart = repo.findByCheckout(organizationId, checkoutId)?.takeIf { it.status == CartStatus.CHECKOUT } ?: return@inTransaction
        val other = cart.customerId?.let { repo.findOpen(organizationId, it, cart.storeId, cart.currency) }
        if (other == null) { repo.reopen(organizationId, checkoutId, clock.instant()); return@inTransaction }
        merge(other, cart).forEach { repo.putItem(other.id, it.sku, it.quantity, clock.instant()) }
        repo.markMerged(organizationId, cart.id, clock.instant())
    }

    override suspend fun convert(organizationId: UUID, checkoutId: UUID) = repo.convert(organizationId, checkoutId, clock.instant())

    private suspend fun existing(shopper: Shopper, customer: CustomerRef?, currency: String): Cart? =
        customer?.let { repo.findOpen(shopper.organizationId, it.id, shopper.storeId, currency) }

    /** Un carrito ajeno responde igual que uno inexistente. */
    private fun visible(cart: Cart?, customerId: UUID?): Cart {
        if (cart == null || cart.status == CartStatus.MERGED || (cart.customerId != null && cart.customerId != customerId)) throw NotFoundException("cart not found")
        return cart
    }

    private fun editable(cart: Cart): Cart = when (cart.status) {
        CartStatus.OPEN -> cart
        CartStatus.CHECKOUT -> throw ConflictException("this cart already has a payment in progress")
        else -> throw ConflictException("this cart is closed")
    }

    /** Suma cantidades con el tope por línea; al llegar al máximo de productos distintos, los sobrantes del carrito absorbido se descartan. */
    private fun merge(into: Cart, from: Cart): List<CartItem> {
        val current = into.items.associate { it.sku to it.quantity }
        val free = MAX_LINES - current.size
        val (repeated, fresh) = from.items.partition { it.sku in current }
        return repeated.map { CartItem(it.sku, minOf(MAX_QUANTITY, current.getValue(it.sku) + it.quantity)) } + fresh.take(free)
    }

    private suspend fun price(cart: Cart): PricedCart {
        val stock = if (cart.items.isEmpty()) emptyMap() else inventory.available(cart.organizationId, cart.items.map { it.sku })
        return PricedCart(cart, cart.items.map { item ->
            val p = catalog.sellable(cart.organizationId, item.sku)
            when {
                p == null -> PricedCartLine(item.sku, null, item.quantity, 0, CartLineIssue.UNAVAILABLE)
                p.currency != cart.currency -> PricedCartLine(item.sku, p, item.quantity, 0, CartLineIssue.CURRENCY_MISMATCH)
                // Con una compra en curso, el propio carrito ya tiene su stock apartado: no se marca como agotado.
                cart.status == CartStatus.OPEN && (stock[item.sku] ?: 0) < item.quantity -> PricedCartLine(item.sku, p, item.quantity, p.unitCents, CartLineIssue.INSUFFICIENT_STOCK)
                else -> PricedCartLine(item.sku, p, item.quantity, p.unitCents, null)
            }
        })
    }

    private suspend fun currency(shopper: Shopper, requested: String?): String {
        val code = requested?.trim()?.uppercase()?.ifEmpty { null }
            ?: shopper.storeId?.let { stores.find(shopper.organizationId, it)?.defaultCurrency }
            ?: throw InvalidInputException("currency is required")
        if (code.length != 3 || !code.all { it in 'A'..'Z' }) throw InvalidInputException("invalid currency")
        return code
    }

    private companion object {
        const val MAX_LINES = 50; const val MAX_QUANTITY = 1000
        val REMINDER_AFTER: Duration = Duration.ofHours(24)
        val REMINDER_LIMIT: Duration = Duration.ofDays(7)
    }
}
