package org.stuvvion.stuvcommerce.shared.adapter.input.web

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.bind.support.WebExchangeBindException
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.ServerWebInputException
import org.stuvvion.stuvcommerce.shared.adapter.input.web.dto.ErrorResponse
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.UnavailableException
import org.stuvvion.stuvcommerce.shared.domain.ForbiddenOperationException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.UnauthenticatedException

/** Código del error de la respuesta, para el registro de peticiones. */
const val ERROR_CODE_ATTRIBUTE = "stuvcommerce.errorCode"

/** Identificador de la petición que se devuelve al cliente: con él se busca en el registro. */
const val REQUEST_ID_HEADER = "X-Request-Id"

/** Traduce errores de negocio a HTTP. Los errores inesperados devuelven un mensaje genérico (nada interno se filtra) y se registran solo por tipo. */
@RestControllerAdvice
class ApiExceptionHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    private fun r(ex: ServerWebExchange, s: HttpStatusCode, code: String, msg: String): ResponseEntity<ErrorResponse> {
        ex.attributes[ERROR_CODE_ATTRIBUTE] = code
        return ResponseEntity.status(s).body(ErrorResponse(code, msg))
    }

    @ExceptionHandler(NotFoundException::class) fun nf(e: NotFoundException, ex: ServerWebExchange) = r(ex, HttpStatus.NOT_FOUND, "not_found", e.message ?: "not found")
    @ExceptionHandler(ConflictException::class) fun cf(e: ConflictException, ex: ServerWebExchange) = r(ex, HttpStatus.CONFLICT, "conflict", e.message ?: "conflict")
    @ExceptionHandler(InvalidInputException::class) fun bad(e: InvalidInputException, ex: ServerWebExchange) = r(ex, HttpStatus.BAD_REQUEST, "invalid_input", e.message ?: "invalid input")
    @ExceptionHandler(UnauthenticatedException::class) fun un(e: UnauthenticatedException, ex: ServerWebExchange) = r(ex, HttpStatus.UNAUTHORIZED, "unauthenticated", e.message ?: "sign in required")
    @ExceptionHandler(ForbiddenOperationException::class) fun fo(e: ForbiddenOperationException, ex: ServerWebExchange) = r(ex, HttpStatus.FORBIDDEN, "forbidden", e.message ?: "forbidden")
    @ExceptionHandler(EntitlementException::class) fun en(e: EntitlementException, ex: ServerWebExchange) = r(ex, HttpStatus.PAYMENT_REQUIRED, "subscription_required", e.message ?: "subscription does not allow this")
    @ExceptionHandler(UnavailableException::class) fun off(e: UnavailableException, ex: ServerWebExchange) = r(ex, HttpStatus.SERVICE_UNAVAILABLE, "unavailable", e.message ?: "unavailable")
    @ExceptionHandler(WebExchangeBindException::class) fun bind(e: WebExchangeBindException, ex: ServerWebExchange) =
        r(ex, HttpStatus.BAD_REQUEST, "invalid_input", e.fieldErrors.joinToString("; ") { "${it.field}: ${it.defaultMessage}" })
    @ExceptionHandler(ServerWebInputException::class) fun input(e: ServerWebInputException, ex: ServerWebExchange) = r(ex, HttpStatus.BAD_REQUEST, "invalid_input", "malformed request")
    /** Ruta o método que no existen: son un error de quien llama, no un 500. */
    @ExceptionHandler(ResponseStatusException::class) fun http(e: ResponseStatusException, ex: ServerWebExchange) =
        r(ex, e.statusCode, HttpStatus.resolve(e.statusCode.value())?.name?.lowercase() ?: "http_error", e.reason ?: "request failed")
    @ExceptionHandler(Exception::class) fun other(e: Exception, ex: ServerWebExchange): ResponseEntity<ErrorResponse> {
        log.error("unhandled {}", e.javaClass.name)
        return r(ex, HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "unexpected error")
    }
}
