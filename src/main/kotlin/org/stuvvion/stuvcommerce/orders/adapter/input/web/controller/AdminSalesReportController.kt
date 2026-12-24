package org.stuvvion.stuvcommerce.orders.adapter.input.web.controller

import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.orders.application.port.input.QueryOrders
import org.stuvvion.stuvcommerce.orders.domain.model.SalesReport
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

/** Informe de ventas del comercio. */
@RestController
@RequestMapping("/api/v1/admin/reports")
class AdminSalesReportController(private val orders: QueryOrders) {
    @GetMapping("/sales")
    suspend fun sales(auth: Authentication, @RequestParam(defaultValue = "30") days: Int, @RequestParam(defaultValue = "America/Guayaquil") zone: String): SalesReport =
        orders.salesReport(auth.organizationId(), days, zone)
}
