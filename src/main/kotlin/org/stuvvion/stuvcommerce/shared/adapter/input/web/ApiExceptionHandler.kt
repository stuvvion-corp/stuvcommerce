package org.stuvvion.stuvcommerce.shared.adapter.input.web

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.bind.support.WebExchangeBindException
import org.springframework.web.server.ServerWebInputException
import org.stuvvion.stuvcommerce.shared.adapter.input.web.dto.ErrorResponse
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.ForbiddenOperationException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.UnauthenticatedException

/** Traduce errores de negocio a HTTP. Los errores inesperados devuelven un mensaje genérico (nada interno se filtra) y se registran solo por tipo. */
@RestControllerAdvice
class ApiExceptionHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    private fun r(s: HttpStatus, code: String, msg: String) = ResponseEntity.status(s).body(ErrorResponse(code, msg))

    @ExceptionHandler(NotFoundException::class) fun nf(e: NotFoundException) = r(HttpStatus.NOT_FOUND, "not_found", e.message ?: "not found")
    @ExceptionHandler(ConflictException::class) fun cf(e: ConflictException) = r(HttpStatus.CONFLICT, "conflict", e.message ?: "conflict")
    @ExceptionHandler(InvalidInputException::class) fun bad(e: InvalidInputException) = r(HttpStatus.BAD_REQUEST, "invalid_input", e.message ?: "invalid input")
    @ExceptionHandler(UnauthenticatedException::class) fun un(e: UnauthenticatedException) = r(HttpStatus.UNAUTHORIZED, "unauthenticated", e.message ?: "sign in required")
    @ExceptionHandler(ForbiddenOperationException::class) fun fo(e: ForbiddenOperationException) = r(HttpStatus.FORBIDDEN, "forbidden", e.message ?: "forbidden")
    @ExceptionHandler(EntitlementException::class) fun en(e: EntitlementException) = r(HttpStatus.PAYMENT_REQUIRED, "subscription_required", e.message ?: "subscription does not allow this")
    @ExceptionHandler(WebExchangeBindException::class) fun bind(e: WebExchangeBindException) =
        r(HttpStatus.BAD_REQUEST, "invalid_input", e.fieldErrors.joinToString("; ") { "${it.field}: ${it.defaultMessage}" })
    @ExceptionHandler(ServerWebInputException::class) fun input(e: ServerWebInputException) = r(HttpStatus.BAD_REQUEST, "invalid_input", "malformed request")
    @ExceptionHandler(Exception::class) fun other(e: Exception): ResponseEntity<ErrorResponse> {
        log.error("unhandled {}", e.javaClass.name)
        return r(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "unexpected error")
    }
}
