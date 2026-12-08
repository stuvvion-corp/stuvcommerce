package org.stuvvion.stuvcommerce.inventory.adapter.input.web.dto.request

import jakarta.validation.constraints.Min

data class SetStockRequest(@field:Min(0) val onHand: Long)
