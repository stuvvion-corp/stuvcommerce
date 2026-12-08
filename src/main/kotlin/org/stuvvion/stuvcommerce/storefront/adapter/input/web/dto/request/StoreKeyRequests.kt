package org.stuvvion.stuvcommerce.storefront.adapter.input.web.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class CreateStoreKeyRequest(@field:NotBlank @field:Size(max = 80) val label: String)
