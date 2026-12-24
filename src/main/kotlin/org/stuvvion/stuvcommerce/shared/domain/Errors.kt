package org.stuvvion.stuvcommerce.shared.domain

/** Errores de negocio. El adaptador web los traduce a HTTP (nunca se filtran trazas ni detalles internos). */
sealed class CommerceException(message: String) : RuntimeException(message)

class NotFoundException(message: String) : CommerceException(message)
class ConflictException(message: String) : CommerceException(message)
class InvalidInputException(message: String) : CommerceException(message)
/** La función no está configurada en este servidor. */
class UnavailableException(message: String) : CommerceException(message)
/** Falta la sesión del comprador o no es válida. */
class UnauthenticatedException(message: String) : CommerceException(message)
class ForbiddenOperationException(message: String) : CommerceException(message)
/** La suscripción de la organización no cubre la operación (sin plan, vencida o cuota agotada). */
class EntitlementException(message: String) : CommerceException(message)
