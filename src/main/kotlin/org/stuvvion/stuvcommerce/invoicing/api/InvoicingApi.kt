package org.stuvvion.stuvcommerce.invoicing.api

import org.stuvvion.stuvcommerce.shared.domain.Tender
import java.util.UUID

/** Con qué datos quiere su factura el comprador. Sin ellos se emite a consumidor final (solo hasta USD 50). */
data class BuyerTaxData(val idType: TaxIdType, val idNumber: String, val name: String, val address: String? = null)

/** Códigos del SRI. */
enum class TaxIdType(val sriCode: String) { RUC("04"), CEDULA("05"), PASSPORT("06"), FOREIGN_ID("08") }

data class InvoiceItem(val code: String, val description: String, val quantity: Int, val unitCents: Long, val vatPercent: Int? = null)

/** Pedido pagado. Los precios ya incluyen IVA. */
data class PaidOrder(
    val orderId: UUID, val ref: UUID, val email: String, val currency: String, val items: List<InvoiceItem>,
    val discountCents: Long, val shippingCents: Long, val totalCents: Long,
    /** Cómo se cobró en el mostrador; null = pasarela en línea. */
    val tender: Tender? = null,
)

/** Qué pedirle al comprador: [offered] si la tienda factura, [dataRequired] si no puede ser consumidor final. */
data class InvoiceOffer(val offered: Boolean, val dataRequired: Boolean)

/** Factura electrónica de los pedidos. Las llamadas de escritura van en la transacción que cambia la compra o el pedido. */
interface InvoicingApi {
    suspend fun offer(organizationId: UUID, currency: String, totalCents: Long): InvoiceOffer
    /** Antes de cobrar: exige los datos cuando hacen falta y los guarda con la compra. */
    suspend fun checkout(organizationId: UUID, ref: UUID, currency: String, totalCents: Long, buyer: BuyerTaxData?)
    suspend fun orderPaid(organizationId: UUID, order: PaidOrder)
    suspend fun orderRefunded(organizationId: UUID, orderId: UUID)
}
