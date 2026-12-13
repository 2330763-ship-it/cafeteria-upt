package comedorapp.server.config

/** Configuración de negocio/seguridad leída desde variables de entorno. */
data class AppConfig(
    val jwtSecret: String,
    val jwtIssuer: String,
    val jwtAudience: String,
    val jwtRealm: String,
    val confirmacionMinutos: Int,
    val limiteRecogidaMinutos: Int,
    /** Latitud de la cafetería usada para validar "Ya llegué". */
    val cafeteriaLat: Double = 20.0833,
    /** Longitud de la cafetería usada para validar "Ya llegué". */
    val cafeteriaLng: Double = -98.3667,
    /** Radio permitido en metros alrededor de la cafetería. */
    val cafeteriaRadiusMeters: Double = 150.0,
    /** Proveedor del asistente (hoy GEMINI). */
    val llmProvider: String = "GEMINI",
    /** Llave del proveedor LLM; si falta, el asistente responde 503 sin afectar al resto. */
    val llmApiKey: String? = null,
    /** Modelo del proveedor LLM (por ejemplo gemini-3.8-flash). */
    val llmModel: String = "gemini-3.8-flash",
) {
    companion object {
        fun fromEnv(): AppConfig = AppConfig(
            jwtSecret = System.getenv("JWT_SECRET") ?: "dev-secret-change-me",
            jwtIssuer = System.getenv("JWT_ISSUER") ?: "comedorapp",
            jwtAudience = System.getenv("JWT_AUDIENCE") ?: "comedorapp-app",
            jwtRealm = System.getenv("JWT_REALM") ?: "comedorapp",
            confirmacionMinutos = System.getenv("CONFIRMACION_MINUTOS")?.toIntOrNull() ?: 5,
            limiteRecogidaMinutos = System.getenv("LIMITE_RECOGIDA_MINUTOS")?.toIntOrNull() ?: 30,
            cafeteriaLat = System.getenv("CAFETERIA_LAT")?.toDoubleOrNull() ?: 20.0833,
            cafeteriaLng = System.getenv("CAFETERIA_LNG")?.toDoubleOrNull() ?: -98.3667,
            cafeteriaRadiusMeters = System.getenv("CAFETERIA_RADIUS_METERS")?.toDoubleOrNull() ?: 150.0,
            llmProvider = System.getenv("LLM_PROVIDER")?.ifBlank { null } ?: "GEMINI",
            llmApiKey = System.getenv("LLM_API_KEY")?.ifBlank { null },
            llmModel = System.getenv("LLM_MODEL")?.ifBlank { null } ?: "gemini-3.8-flash",
        )
    }
}
