package uz.norineats.core.security

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import uz.norineats.core.config.AppConfig
import java.time.Instant
import java.util.Date
import java.util.UUID

class JwtService(private val config: AppConfig) {
    private val algorithm = Algorithm.HMAC256(config.jwtSecret)
    val verifier: JWTVerifier = JWT.require(algorithm)
        .withIssuer(config.jwtIssuer)
        .build()

    fun userToken(userId: UUID, role: String): String = token(userId, "user", mapOf("role" to role))

    fun adminToken(adminId: UUID): String = token(adminId, "admin", emptyMap())

    private fun token(subject: UUID, kind: String, claims: Map<String, String>): String {
        val now = Instant.now()
        var builder = JWT.create()
            .withIssuer(config.jwtIssuer)
            .withSubject(subject.toString())
            .withClaim("kind", kind)
            .withIssuedAt(Date.from(now))
            .withExpiresAt(Date.from(now.plusSeconds(60 * 60 * 24 * 14)))

        claims.forEach { (key, value) -> builder = builder.withClaim(key, value) }
        return builder.sign(algorithm)
    }
}

