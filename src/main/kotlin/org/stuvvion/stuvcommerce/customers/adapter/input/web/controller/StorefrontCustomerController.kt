package org.stuvvion.stuvcommerce.customers.adapter.input.web.controller

import jakarta.validation.Valid
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request.CustomerAddressRequest
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request.PasswordResetConfirmRequest
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request.PasswordResetRequest
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request.RegisterCustomerRequest
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request.SignInRequest
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request.UpdateCustomerRequest
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.CustomerAddressResponse
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.CustomerResponse
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.CustomerSessionResponse
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.customers.application.port.input.CustomerAccount
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.CUSTOMER_TOKEN_HEADER
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

/** Cuenta del comprador. Siempre con la clave de tienda; lo propio de cada comprador exige además `X-Customer-Token`. */
@RestController
@RequestMapping("/store/v1/customers")
class StorefrontCustomerController(private val account: CustomerAccount) {

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun register(auth: Authentication, @Valid @RequestBody body: RegisterCustomerRequest): CustomerSessionResponse =
        account.register(auth.organizationId(), body.email, body.name, body.phone, body.password, body.cartReminders).toResponse()

    @PostMapping("/sessions")
    suspend fun signIn(auth: Authentication, @Valid @RequestBody body: SignInRequest): CustomerSessionResponse =
        account.signIn(auth.organizationId(), body.email, body.password).toResponse()

    /** 202 siempre, tenga o no cuenta ese correo. */
    @PostMapping("/password-resets") @ResponseStatus(HttpStatus.ACCEPTED)
    suspend fun requestReset(auth: Authentication, @Valid @RequestBody body: PasswordResetRequest) = account.requestPasswordReset(auth.organizationId(), body.email)

    @PostMapping("/password-resets/confirm")
    suspend fun reset(auth: Authentication, @Valid @RequestBody body: PasswordResetConfirmRequest): CustomerSessionResponse =
        account.resetPassword(auth.organizationId(), body.email, body.code, body.password).toResponse()

    @DeleteMapping("/sessions") @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun signOut(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?) = account.signOut(auth.organizationId(), token)

    @GetMapping("/me")
    suspend fun me(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?): CustomerResponse =
        account.profile(auth.organizationId(), token).toResponse()

    @PatchMapping("/me")
    suspend fun update(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @Valid @RequestBody body: UpdateCustomerRequest): CustomerResponse =
        account.updateProfile(auth.organizationId(), token, body.name, body.phone, body.cartReminders).toResponse()

    @GetMapping("/me/addresses")
    suspend fun addresses(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?): List<CustomerAddressResponse> =
        account.addresses(auth.organizationId(), token).map { it.toResponse() }

    @PostMapping("/me/addresses") @ResponseStatus(HttpStatus.CREATED)
    suspend fun addAddress(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @Valid @RequestBody body: CustomerAddressRequest): CustomerAddressResponse =
        account.addAddress(auth.organizationId(), token, body.toInput()).toResponse()

    @PutMapping("/me/addresses/{id}")
    suspend fun updateAddress(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @PathVariable id: UUID, @Valid @RequestBody body: CustomerAddressRequest): CustomerAddressResponse =
        account.updateAddress(auth.organizationId(), token, id, body.toInput()).toResponse()

    @DeleteMapping("/me/addresses/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun removeAddress(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @PathVariable id: UUID) =
        account.removeAddress(auth.organizationId(), token, id)
}
