package org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.request

import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class CreateProductRequest(
    @field:NotBlank @field:Size(max = 64) val sku: String,
    @field:NotBlank @field:Size(max = 200) val name: String,
    @field:Min(0) val priceCents: Long,
    @field:NotBlank @field:Size(min = 3, max = 3) val currency: String,
)

data class UpdateProductRequest(@field:Size(max = 200) val name: String?, @field:Min(0) val priceCents: Long?, val active: Boolean?)
