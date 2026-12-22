package org.stuvvion.stuvcommerce.payments.domain.model

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

enum class NuveiEnvironment { TEST, LIVE }

/** Cuenta del comercio en Nuvei (Paymentez). `appKeyCipher` está cifrada; `clientAppKey` es pública por diseño (la usa el SDK en el navegador). */
data class NuveiAccount(
    val organizationId: UUID, val environment: NuveiEnvironment, val appCode: String, val appKeyCipher: String,
    val clientAppCode: String, val clientAppKey: String, val vatPercent: BigDecimal, val enabled: Boolean, val updatedAt: Instant,
)
