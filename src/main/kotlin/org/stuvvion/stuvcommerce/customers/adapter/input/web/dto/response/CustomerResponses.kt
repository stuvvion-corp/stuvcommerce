package org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.customers.application.port.input.CustomerDetail
import org.stuvvion.stuvcommerce.customers.application.port.input.CustomerSession
import org.stuvvion.stuvcommerce.customers.domain.model.Customer
import org.stuvvion.stuvcommerce.customers.domain.model.CustomerAddress

data class CustomerResponse(val id: UUID, val email: String, val name: String, val phone: String?, val hasAccount: Boolean, val createdAt: Instant, val cartReminders: Boolean)
data class CustomerAddressResponse(
    val id: UUID, val label: String, val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String, val isDefault: Boolean,
)
/** `token` va en la cabecera `X-Customer-Token`; se muestra solo aquí. */
data class CustomerSessionResponse(val customer: CustomerResponse, val token: String, val expiresAt: Instant)
data class CustomerDetailResponse(val customer: CustomerResponse, val addresses: List<CustomerAddressResponse>)
data class CustomerPageResponse(val items: List<CustomerResponse>, val nextBefore: Instant?)

fun Customer.toResponse() = CustomerResponse(id, email, name, phone, hasAccount, createdAt, cartReminders)
fun CustomerAddress.toResponse() = CustomerAddressResponse(id, label, recipient, line1, city, postalCode, country, isDefault)
fun CustomerSession.toResponse() = CustomerSessionResponse(customer.toResponse(), token, expiresAt)
fun CustomerDetail.toResponse() = CustomerDetailResponse(customer.toResponse(), addresses.map { it.toResponse() })
