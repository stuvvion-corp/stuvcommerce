package org.stuvvion.stuvcommerce.payments.domain.model

/** [hidden]: no se devuelve; vacío al guardar conserva el guardado. */
data class IntegrationField(val name: String, val label: String, val hidden: Boolean, val hint: String, val value: String)

/** Una pasarela que el comercio puede conectar. [callbackUrl] es la dirección de avisos que registra en la pasarela. */
data class GatewayIntegration(
    val provider: String, val name: String, val description: String, val configured: Boolean, val enabled: Boolean, val displayName: String,
    val environment: String, val callbackUrl: String, val fields: List<IntegrationField>,
)

data class IntegrationSettings(val displayName: String, val environment: String, val values: Map<String, String>, val enabled: Boolean)
