package org.stuvvion.stuvcommerce.shared.adapter.input.web.security

import java.util.UUID
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.stuvvion.stuvcommerce.shared.domain.ForbiddenOperationException

/** Autenticación de la tienda pública: una clave `sck_*` ↔ una organización y, si la clave está vinculada, una tienda. */
class StoreKeyAuthentication(val organizationId: UUID, val rawKey: String?, val storeId: UUID? = null) : AbstractAuthenticationToken(emptyList()) {
    init { isAuthenticated = rawKey == null }
    override fun getCredentials(): Any? = rawKey
    override fun getPrincipal(): Any = organizationId
}

/** Organización de la petición: del JWT de Management (claim `org_id`) o de la clave de tienda. Nunca del cuerpo ni de la URL. */
fun Authentication.organizationId(): UUID = when (this) {
    is StoreKeyAuthentication -> organizationId
    is JwtAuthenticationToken -> token.getClaimAsString("org_id")?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: throw ForbiddenOperationException("token has no organization")
    else -> throw ForbiddenOperationException("unsupported authentication")
}

/** Tienda de la petición pública (de la clave validada). null para claves de organización y para el panel. */
fun Authentication.storeId(): UUID? = (this as? StoreKeyAuthentication)?.storeId

/** Cabecera con la sesión del comprador (`scs_…`), además de la clave de tienda. */
const val CUSTOMER_TOKEN_HEADER = "X-Customer-Token"

/** Las operaciones de escritura del panel exigen rol OWNER de la organización (claim `role` del token de cliente de Management). */
fun Authentication.requireOwner() {
    val role = (this as? JwtAuthenticationToken)?.token?.getClaimAsString("role")
    if (role != "OWNER") throw ForbiddenOperationException("owner role required")
}
