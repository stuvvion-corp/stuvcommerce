package org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size
import org.stuvvion.stuvcommerce.invoicing.api.BuyerTaxData
import org.stuvvion.stuvcommerce.invoicing.api.TaxIdType

/**
 * Compra de un carrito. `customerEmail` es obligatorio sin sesión (con sesión se ignora). Dirección: `address`, o `savedAddressId` con sesión.
 * `expectedTotalCents` es el total que se mostró (`totalCents` de la cotización): si cambió, responde 409 `price_changed` y no se cobra.
 */
data class CartCheckoutRequest(
    @field:Email @field:Size(max = 254) val customerEmail: String? = null,
    @field:Valid val address: AddressRequest? = null,
    val savedAddressId: java.util.UUID? = null,
    @field:Size(max = 200) val paymentToken: String = "",   // solo se omite si el total es 0
    /** Pago con redirección: a dónde vuelve el comprador (https). Sustituye a `paymentToken`. */
    @field:Size(max = 200) val returnUrl: String = "",
    @field:Min(0) val expectedTotalCents: Long,
    val shippingRateId: java.util.UUID? = null,
    @field:Size(max = 40) val discountCode: String? = null,
    @field:Valid val billing: BillingRequest? = null,
    @field:Size(max = 40) val giftCardCode: String? = null,
    /** Con sesión de un cliente de empresa: comprar a crédito, sin `paymentToken`. */
    val onAccount: Boolean = false,
)

/** Datos para la factura. Sin ellos se factura a consumidor final, que solo vale hasta USD 50. */
data class BillingRequest(
    val idType: TaxIdType,
    @field:NotBlank @field:Size(max = 20) val idNumber: String,
    @field:NotBlank @field:Size(max = 300) val name: String,
    @field:Size(max = 300) val address: String? = null,
) {
    fun toDomain() = BuyerTaxData(idType, idNumber, name, address)
}

data class CheckoutLineRequest(@field:NotBlank @field:Size(max = 64) val sku: String, @field:Min(1) @field:Max(1000) val quantity: Int)

data class AddressRequest(
    @field:NotBlank @field:Size(max = 200) val recipient: String,
    @field:NotBlank @field:Size(max = 200) val line1: String,
    @field:NotBlank @field:Size(max = 200) val city: String,
    @field:NotBlank @field:Size(max = 200) val postalCode: String,
    @field:NotBlank @field:Size(min = 2, max = 2) val country: String,
)

/** `paymentToken` es un token opaco de la pasarela (generado en el navegador); aquí NUNCA llegan datos de tarjeta. */
data class CheckoutRequest(
    @field:NotBlank @field:Email @field:Size(max = 254) val customerEmail: String,
    @field:NotBlank @field:Size(min = 3, max = 3) val currency: String,
    @field:NotEmpty @field:Size(max = 50) @field:Valid val lines: List<CheckoutLineRequest>,
    @field:Valid val address: AddressRequest,
    @field:Size(max = 200) val paymentToken: String = "",   // solo se omite si el total es 0
    /** Pago con redirección: a dónde vuelve el comprador (https). Sustituye a `paymentToken`. */
    @field:Size(max = 200) val returnUrl: String = "",
    val shippingRateId: java.util.UUID? = null,
    @field:Size(max = 40) val discountCode: String? = null,
    @field:Valid val billing: BillingRequest? = null,
    @field:Size(max = 40) val giftCardCode: String? = null,
)

/** Todo es opcional: sin `country` no se calculan envíos. `customerEmail` permite comprobar los códigos de un solo uso por cliente. */
data class QuoteRequest(
    @field:Size(min = 2, max = 2) val country: String? = null, @field:Size(max = 200) val city: String? = null, val shippingRateId: java.util.UUID? = null,
    @field:Size(max = 40) val discountCode: String? = null, @field:Size(max = 254) val customerEmail: String? = null, @field:Size(max = 40) val giftCardCode: String? = null,
)
