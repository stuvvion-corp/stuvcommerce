package org.stuvvion.stuvcommerce.stores.adapter.input.web.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class CreateStoreRequest(
    @field:NotBlank @field:Size(max = 40) val code: String,
    @field:NotBlank @field:Size(max = 120) val name: String,
    @field:NotBlank @field:Size(min = 3, max = 3) val defaultCurrency: String,
    @field:NotBlank @field:Size(max = 10) val defaultLocale: String,
    @field:NotBlank @field:Size(max = 64) val timezone: String,
)

/** Todos opcionales: solo se cambia lo enviado. El código no se puede cambiar. */
data class UpdateStoreRequest(
    @field:Size(max = 120) val name: String?,
    @field:Size(min = 3, max = 3) val defaultCurrency: String?,
    @field:Size(max = 10) val defaultLocale: String?,
    @field:Size(max = 64) val timezone: String?,
    val active: Boolean?,
    /** Sustituye la lista: `{"EUR": 0.92}` = 0,92 EUR por cada unidad de la moneda de la tienda. */
    val displayRates: Map<String, java.math.BigDecimal>? = null,
)
