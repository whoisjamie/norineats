package uz.norineats.core.errors

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

class ApiException(
    val status: HttpStatusCode,
    val code: String,
    override val message: String,
    val details: Map<String, String> = emptyMap(),
) : RuntimeException(message)

@Serializable
data class ApiErrorResponse(val error: ApiErrorBody)

@Serializable
data class ApiErrorBody(
    val code: String,
    val message: String,
    val details: Map<String, String> = emptyMap(),
)

@Serializable
data class DataResponse<T>(val data: T)

fun Application.configureStatusPages() {
    val logger = LoggerFactory.getLogger("ApiErrors")
    install(StatusPages) {
        exception<ApiException> { call, cause ->
            val logMessage = "API error method=${call.request.httpMethod.value} path=${call.request.path()} status=${cause.status.value} code=${cause.code} message=${cause.message}"
            if (cause.status.value >= 500) {
                logger.error(logMessage, cause)
            } else {
                logger.warn(logMessage)
            }
            call.respond(
                cause.status,
                ApiErrorResponse(ApiErrorBody(cause.code, cause.message, cause.details)),
            )
        }
        exception<Throwable> { call, cause ->
            logger.error("Unhandled API error method=${call.request.httpMethod.value} path=${call.request.path()}", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ApiErrorResponse(ApiErrorBody("INTERNAL_ERROR", "Unexpected server error.")),
            )
        }
    }
}

fun badRequest(message: String, details: Map<String, String> = emptyMap()): Nothing =
    throw ApiException(HttpStatusCode.BadRequest, "BAD_REQUEST", message, details)

fun unauthorized(message: String = "Authentication is required."): Nothing =
    throw ApiException(HttpStatusCode.Unauthorized, "UNAUTHORIZED", message)

fun forbidden(message: String = "You do not have access to this resource."): Nothing =
    throw ApiException(HttpStatusCode.Forbidden, "FORBIDDEN", message)

fun notFound(message: String = "Resource not found."): Nothing =
    throw ApiException(HttpStatusCode.NotFound, "NOT_FOUND", message)

fun conflict(message: String): Nothing =
    throw ApiException(HttpStatusCode.Conflict, "CONFLICT", message)

fun validationError(message: String, details: Map<String, String> = emptyMap()): Nothing =
    throw ApiException(HttpStatusCode.UnprocessableEntity, "VALIDATION_ERROR", message, details)
