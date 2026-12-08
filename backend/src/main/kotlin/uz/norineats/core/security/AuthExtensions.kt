package uz.norineats.core.security

import com.auth0.jwt.JWTVerifier
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.authentication
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.Authentication
import io.ktor.server.application.install
import uz.norineats.core.errors.unauthorized
import java.util.UUID

fun Application.configureJwtAuth(verifier: JWTVerifier) {
    install(Authentication) {
        jwt("user-jwt") {
            this.verifier(verifier)
            validate { credential ->
                if (credential.payload.getClaim("kind").asString() == "user") JWTPrincipal(credential.payload) else null
            }
        }
        jwt("admin-jwt") {
            this.verifier(verifier)
            validate { credential ->
                if (credential.payload.getClaim("kind").asString() == "admin") JWTPrincipal(credential.payload) else null
            }
        }
    }
}

fun ApplicationCall.userId(): UUID {
    val subject = authentication.principal<JWTPrincipal>()?.payload?.subject ?: unauthorized()
    return UUID.fromString(subject)
}

fun ApplicationCall.adminId(): UUID {
    val subject = authentication.principal<JWTPrincipal>()?.payload?.subject ?: unauthorized()
    return UUID.fromString(subject)
}

