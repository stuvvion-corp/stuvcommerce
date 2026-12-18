package org.stuvvion.stuvcommerce.storefront.adapter.input.web.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.util.UUID

/** `storeId` opcional: si se envía, la clave solo da acceso a esa tienda. */
data class CreateStoreKeyRequest(@field:NotBlank @field:Size(max = 80) val label: String, val storeId: UUID? = null)
