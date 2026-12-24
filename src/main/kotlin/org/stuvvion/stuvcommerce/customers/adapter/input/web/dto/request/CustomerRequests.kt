package org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.stuvvion.stuvcommerce.customers.application.port.input.AddressInput

data class RegisterCustomerRequest(
    @field:NotBlank @field:Email @field:Size(max = 254) val email: String,
    @field:NotBlank @field:Size(max = 200) val name: String,
    @field:Size(max = 26) val phone: String? = null,
    @field:NotBlank @field:Size(min = 10, max = 72) val password: String,
    /** Permiso para avisarle si deja productos en el carrito. */
    val cartReminders: Boolean = false,
)

data class SignInRequest(@field:NotBlank @field:Size(max = 254) val email: String, @field:NotBlank @field:Size(max = 72) val password: String)

data class PasswordResetRequest(@field:NotBlank @field:Size(max = 254) val email: String)

data class PasswordResetConfirmRequest(
    @field:NotBlank @field:Size(max = 254) val email: String,
    @field:NotBlank @field:Size(max = 16) val code: String,
    @field:NotBlank @field:Size(min = 10, max = 72) val password: String,
)

/** Campo ausente = no cambia. `phone` vacío = quitarlo. */
data class UpdateCustomerRequest(@field:Size(min = 1, max = 200) val name: String? = null, @field:Size(max = 26) val phone: String? = null, val cartReminders: Boolean? = null)

data class CustomerAddressRequest(
    @field:Size(max = 60) val label: String? = null,
    @field:NotBlank @field:Size(max = 200) val recipient: String,
    @field:NotBlank @field:Size(max = 200) val line1: String,
    @field:NotBlank @field:Size(max = 200) val city: String,
    @field:NotBlank @field:Size(max = 200) val postalCode: String,
    @field:NotBlank @field:Size(min = 2, max = 2) val country: String,
    val isDefault: Boolean? = null,
) {
    fun toInput() = AddressInput(label.orEmpty(), recipient, line1, city, postalCode, country, isDefault == true)
}
