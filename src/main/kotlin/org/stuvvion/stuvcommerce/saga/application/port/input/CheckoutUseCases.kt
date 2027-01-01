package org.stuvvion.stuvcommerce.saga.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardIssue
import org.stuvvion.stuvcommerce.invoicing.api.BuyerTaxData
import org.stuvvion.stuvcommerce.promotions.api.DiscountIssue
import org.stuvvion.stuvcommerce.saga.application.port.output.StepLogEntry
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.shipping.api.ShippingOption
import org.stuvvion.stuvcommerce.shared.domain.Tender

data class CheckoutCommand(
    val organizationId: UUID, val idempotencyKey: String, val customerEmail: String, val currency: String,
    val lines: List<LineRequest>, val address: SagaAddress, val paymentToken: String,
    val shippingRateId: UUID? = null, val discountCode: String? = null, val billing: BuyerTaxData? = null, val giftCardCode: String? = null,
)
data class LineRequest(val sku: String, val quantity: Int)

/** Compra de un carrito: las líneas, la moneda y los precios los pone el servidor. */
data class CartCheckoutCommand(
    val organizationId: UUID, val idempotencyKey: String, val cartId: UUID, val customerToken: String?,
    /** Obligatorio para invitados; con sesión se usa el del comprador. */
    val customerEmail: String?,
    val address: SagaAddress?, val savedAddressId: UUID?, val paymentToken: String,
    /** Total que vio el comprador: si ya no coincide, no se cobra. */
    val expectedTotalCents: Long,
    val shippingRateId: UUID? = null, val discountCode: String? = null, val billing: BuyerTaxData? = null, val giftCardCode: String? = null,
    /** Cliente de empresa: paga más tarde, a crédito. */
    val onAccount: Boolean = false,
)

/** Lo que costaría un carrito con ese destino, envío y código. No reserva ni gasta nada. */
data class QuoteCommand(
    val organizationId: UUID, val cartId: UUID, val customerToken: String?, val customerEmail: String?, val country: String?, val city: String?, val shippingRateId: UUID?, val discountCode: String?, val giftCardCode: String? = null,
)
data class CheckoutQuote(
    val currency: String, val subtotalCents: Long, val discountCents: Long, val discountCode: String?, val discountIssue: DiscountIssue?,
    /** Hay que elegir una forma de envío para pagar. */
    val shippingRequired: Boolean, val shippingOptions: List<ShippingOption>, val shipping: ShippingOption?, val totalCents: Long,
    /** La tienda emite factura; [billingRequired]: con este total hay que pedir la identificación. */
    val invoiceOffered: Boolean = false, val billingRequired: Boolean = false,
    /** Parte de [totalCents] que paga la tarjeta regalo; [amountDueCents] es lo que queda para el otro medio de pago. */
    val giftCardCents: Long = 0, val giftCardIssue: GiftCardIssue? = null, val amountDueCents: Long = totalCents,
    /** Cliente de empresa: su descuento (si se aplicó) y, si compra a crédito, cuánto cupo le queda y a cuántos días. */
    val tradeDiscountPercent: Int = 0, val creditAvailableCents: Long? = null, val creditDays: Int = 0,
)

data class CheckoutView(val id: UUID, val status: String, val failureReason: String?, val orderId: UUID?, val totalCents: Long?, val currency: String?, /** Dónde paga el comprador; null si no hay que salir de la tienda. */ val paymentUrl: String? = null)

/** Venta en el mostrador. El cliente es opcional; con [email] la factura le llega por correo. */
data class PosSaleCommand(
    val organizationId: UUID, val idempotencyKey: String, val lines: List<LineRequest>, val tender: Tender, val expectedTotalCents: Long,
    val email: String? = null, val billing: BuyerTaxData? = null, val discountCode: String? = null, val giftCardCode: String? = null,
)
data class PosQuoteCommand(val organizationId: UUID, val lines: List<LineRequest>, val email: String? = null, val discountCode: String? = null, val giftCardCode: String? = null)

interface SellAtCounter {
    suspend fun quote(cmd: PosQuoteCommand): CheckoutQuote
    suspend fun sell(cmd: PosSaleCommand): CheckoutView
}

interface StartCheckout {
    suspend fun start(cmd: CheckoutCommand): CheckoutView
    suspend fun startFromCart(cmd: CartCheckoutCommand): CheckoutView
}
interface QueryCheckout {
    suspend fun quote(cmd: QuoteCommand): CheckoutQuote
    suspend fun get(organizationId: UUID, id: UUID): CheckoutView
}

interface ManageSagas {
    suspend fun stuck(organizationId: UUID, limit: Int): List<CheckoutView>
    suspend fun history(organizationId: UUID, id: UUID): List<StepLogEntry>
    suspend fun resume(organizationId: UUID, id: UUID): CheckoutView
}
