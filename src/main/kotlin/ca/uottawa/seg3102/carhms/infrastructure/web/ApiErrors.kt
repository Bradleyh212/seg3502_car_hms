package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.usecases.AccessRejected
import ca.uottawa.seg3102.carhms.application.usecases.CommandRejectedException
import ca.uottawa.seg3102.carhms.application.usecases.ResourceMissing
import ca.uottawa.seg3102.carhms.application.usecases.InvalidCredentials
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

internal data class ApiError(val code: String, val message: String)

@RestControllerAdvice
internal class ApiErrors : ResponseEntityExceptionHandler() {
    @ExceptionHandler(InvalidPayload::class)
    fun invalid(exception: InvalidPayload) = error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", exception.message)

    @ExceptionHandler(InvalidCredentials::class)
    fun invalidCredentials() = error(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Courriel ou mot de passe invalide")

    @ExceptionHandler(AccessRejected::class)
    fun forbidden() = error(HttpStatus.FORBIDDEN, "FORBIDDEN", "Cette opération n’est pas autorisée")

    @ExceptionHandler(ResourceMissing::class)
    fun missing() = error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Ressource introuvable")

    @ExceptionHandler(CommandRejectedException::class)
    fun rejected(exception: CommandRejectedException) = error(HttpStatus.CONFLICT, "RULE_REJECTED", exception.message)

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: org.springframework.http.HttpHeaders,
        statusCode: org.springframework.http.HttpStatusCode,
        request: org.springframework.web.context.request.WebRequest,
    ): ResponseEntity<Any>? {
        val response = when {
            ex is HttpMessageNotReadableException -> ApiError("INVALID_REQUEST", "Corps JSON invalide")
            statusCode.value() == 404 -> ApiError("NOT_FOUND", "Ressource introuvable")
            statusCode.is4xxClientError -> ApiError("INVALID_REQUEST", "La requête est invalide")
            else -> ApiError("INTERNAL_ERROR", "Le serveur a rencontré une erreur")
        }
        return super.handleExceptionInternal(ex, response, headers, statusCode, request)
    }

    private fun error(status: HttpStatus, code: String, message: String?) =
        ResponseEntity.status(status).body(ApiError(code, message ?: "La requête est invalide"))
}
