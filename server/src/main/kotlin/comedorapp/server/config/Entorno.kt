package comedorapp.server.config

/**
 * Reglas de entorno para evitar accidentes en producción.
 *
 * Se considera producción si `APP_ENV=production` o si existe `RAILWAY_ENVIRONMENT`
 * (Railway la inyecta automáticamente en los servicios desplegados).
 */
object Entorno {

    fun esProduccion(
        appEnv: String? = System.getenv("APP_ENV"),
        railwayEnvironment: String? = System.getenv("RAILWAY_ENVIRONMENT"),
    ): Boolean =
        appEnv?.trim()?.equals("production", ignoreCase = true) == true ||
            !railwayEnvironment.isNullOrBlank()

    /**
     * `DB_RESET=true` solo se permite fuera de producción. En producción se
     * rechaza para que nadie borre la base desplegada por accidente.
     */
    fun dbResetPermitido(
        dbReset: Boolean,
        appEnv: String? = System.getenv("APP_ENV"),
        railwayEnvironment: String? = System.getenv("RAILWAY_ENVIRONMENT"),
    ): Boolean = !dbReset || !esProduccion(appEnv, railwayEnvironment)
}
