package comedorapp.server.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import comedorapp.server.config.AppConfig
import comedorapp.shared.Rol
import java.util.Date

class JwtConfig(private val config: AppConfig) {
    private val algorithm = Algorithm.HMAC256(config.jwtSecret)

    val realm: String = config.jwtRealm

    val verifier: JWTVerifier = JWT.require(algorithm)
        .withIssuer(config.jwtIssuer)
        .withAudience(config.jwtAudience)
        .build()

    /** Genera un JWT con vigencia de 30 días. */
    fun generateToken(userId: Int, rol: Rol): String {
        val expiresAt = Date(System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000)
        return JWT.create()
            .withIssuer(config.jwtIssuer)
            .withAudience(config.jwtAudience)
            .withClaim("userId", userId)
            .withClaim("rol", rol.name)
            .withExpiresAt(expiresAt)
            .sign(algorithm)
    }
}
