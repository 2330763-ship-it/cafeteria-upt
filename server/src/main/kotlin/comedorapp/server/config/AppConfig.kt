package comedorapp.server.config

/** Configuración de negocio/seguridad leída desde variables de entorno. */
data class AppConfig(
    val jwtSecret: String,
    val jwtIssuer: String,
    val jwtAudience: String,
    val jwtRealm: String,
    val confirmacionMinutos: Int,
    val limiteRecogidaMinutos: Int,
) {
    companion object {
        fun fromEnv(): AppConfig = AppConfig(
            jwtSecret = System.getenv("JWT_SECRET") ?: "dev-secret-change-me",
            jwtIssuer = System.getenv("JWT_ISSUER") ?: "comedorapp",
            jwtAudience = System.getenv("JWT_AUDIENCE") ?: "comedorapp-app",
            jwtRealm = System.getenv("JWT_REALM") ?: "comedorapp",
            confirmacionMinutos = System.getenv("CONFIRMACION_MINUTOS")?.toIntOrNull() ?: 5,
            limiteRecogidaMinutos = System.getenv("LIMITE_RECOGIDA_MINUTOS")?.toIntOrNull() ?: 30,
        )
    }
}
