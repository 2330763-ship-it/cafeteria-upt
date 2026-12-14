package comedorapp.server

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.auth.LoginRateLimiter
import comedorapp.server.ai.GeminiLlmClient
import comedorapp.server.ai.LlmClient
import comedorapp.server.ai.SinConfigurarLlm
import comedorapp.server.config.AppConfig
import comedorapp.server.config.Entorno
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.jobs.launchPedidosJobs
import comedorapp.server.push.FcmService
import comedorapp.server.push.NotificacionService
import comedorapp.server.routes.asistenteRoutes
import comedorapp.server.routes.authRoutes
import comedorapp.server.routes.configurePanel
import comedorapp.server.routes.configRoutes
import comedorapp.server.routes.empleadoRoutes
import comedorapp.server.routes.menuRoutes
import comedorapp.server.routes.pedidoRoutes
import comedorapp.server.services.AsistenteService
import comedorapp.server.services.AuthService
import comedorapp.server.services.ChatService
import comedorapp.server.services.MenuService
import comedorapp.server.services.PedidoService
import comedorapp.server.services.ReputacionService
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import org.slf4j.event.Level

fun main() {
    // Puerto desde variable PORT (Railway la inyecta). Por defecto 8080.
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    val config = AppConfig.fromEnv()
    val jwtConfig = JwtConfig(config)

    configureSerialization()
    configureCors()
    configureMonitoring()
    configureStatusPages()
    configureSecurity(jwtConfig)
    configureDatabase()
    configurePanel()

    val reputacionService = ReputacionService()
    val authService = AuthService(jwtConfig)
    val menuService = MenuService()

    // FCM es opcional: si no hay credenciales, el servidor sigue funcionando sin push.
    val fcm = FcmService.fromEnv(log)
    val pushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val notificaciones = NotificacionService(
        fcm = fcm,
        scope = pushScope,
        confirmacionMinutos = config.confirmacionMinutos,
        logger = log,
    )
    val pedidoService = PedidoService(config, reputacionService, notificaciones)
    val chatService = ChatService(notificaciones)
    val asistenteService = AsistenteService(
        llm = construirLlmClient(config, log),
        menuService = menuService,
        pedidoService = pedidoService,
    )

    configureRouting(authService, menuService, pedidoService, config, notificaciones, chatService, asistenteService)
    launchPedidosJobs(pedidoService)
}

/**
 * Sin `LLM_API_KEY` el asistente queda deshabilitado (503) pero el resto del
 * servidor arranca y funciona normalmente.
 */
private fun construirLlmClient(config: AppConfig, logger: org.slf4j.Logger): LlmClient {
    val llave = config.llmApiKey
    if (llave.isNullOrBlank()) {
        logger.warn("LLM_API_KEY no configurada: /asistente/chat responderá 503 hasta definirla.")
        return SinConfigurarLlm
    }
    logger.info("Asistente IA habilitado con modelo ${config.llmModel}.")
    return GeminiLlmClient(apiKey = llave, model = config.llmModel, logger = logger)
}

fun Application.configureSerialization() {
    install(ContentNegotiation) {
        json(Json {
            prettyPrint = true
            isLenient = false
            ignoreUnknownKeys = true
            encodeDefaults = true
        })
    }
}

fun Application.configureCors() {
    install(CORS) {
        allowMethod(HttpMethod.Options)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Patch)
        allowMethod(HttpMethod.Delete)
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.AccessControlAllowOrigin)

        // La app móvil y el panel usan el mismo origen; solo se abren orígenes
        // adicionales si se configuran explícitamente (CORS_ALLOWED_ORIGINS).
        val origenes = (System.getenv("CORS_ALLOWED_ORIGINS") ?: "")
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        origenes.forEach { origen ->
            val host = origen.removePrefix("https://").removePrefix("http://").trimEnd('/')
            if (host.isNotEmpty()) allowHost(host, schemes = listOf("https", "http"))
        }
    }
}

fun Application.configureMonitoring() {
    install(CallLogging) {
        level = Level.INFO
        filter { call -> call.request.path().startsWith("/") }
    }
}

fun Application.configureStatusPages() {
    install(StatusPages) {
        exception<ApiException> { call, cause ->
            call.respond(
                cause.status,
                mapOf("error" to cause.message, "codigo" to (cause.codigo ?: "ERROR"))
            )
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Error no controlado", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                mapOf("error" to "Error interno del servidor", "codigo" to "INTERNAL_ERROR")
            )
        }
    }
}

fun Application.configureSecurity(jwtConfig: JwtConfig) {
    install(Authentication) {
        jwt("auth-jwt") {
            realm = jwtConfig.realm
            verifier(jwtConfig.verifier)
            validate { credential ->
                val userId = credential.payload.getClaim("userId").asInt()
                val rol = credential.payload.getClaim("rol").asString()
                if (userId != null && !rol.isNullOrBlank()) JWTPrincipal(credential.payload) else null
            }
            challenge { _, _ ->
                call.respond(
                    HttpStatusCode.Unauthorized,
                    mapOf("error" to "Token inválido o no proporcionado", "codigo" to "UNAUTHORIZED")
                )
            }
        }
    }
}

/** Inicializa conexión MySQL y crea esquema + datos semilla. */
fun Application.configureDatabase() {
    val config = DatabaseFactory.dbConfigFromEnv()
    val dbReset = System.getenv("DB_RESET")?.equals("true", ignoreCase = true) == true
    val produccion = Entorno.esProduccion()

    if (dbReset && produccion) {
        val mensaje = "DB_RESET=true está prohibido en producción " +
            "(APP_ENV=production o RAILWAY_ENVIRONMENT detectado). No se borró ninguna tabla."
        log.error(mensaje)
        throw IllegalStateException(mensaje)
    }

    try {
        DatabaseFactory.init(config)
        if (dbReset) {
            log.warn(
                "DB_RESET=true: MODO DESARROLLO. Se BORRARÁN todas las tablas del esquema y se recrearán (seed incluido). " +
                    "NO uses DB_RESET=true en producción."
            )
            DatabaseFactory.resetSchema()
        }
        SeedData.insertIfEmpty()
        val componentesCreados = SeedData.asegurarComponentesPromociones(log)
        if (componentesCreados > 0) {
            log.info("Promociones: se crearon $componentesCreados componentes faltantes en combos existentes.")
        }
        aplicarPasswordsDeDemo(produccion)
    } catch (e: Exception) {
        log.error(
            "No se pudo inicializar la base de datos en ${config.host}:${config.port}/${config.database}. " +
                "Verifica MySQL, credenciales y que la BD exista. Detalle: ${e.message}",
            e
        )
        throw RuntimeException(
            "Fallo al inicializar BD (${config.host}:${config.port}/${config.database}). Revisa logs y variables de entorno.",
            e,
        )
    }
    log.info("Base de datos inicializada (${config.host}:${config.port}/${config.database})")
}

/**
 * Aplica `EMPLEADO_PASSWORD` / `ESTUDIANTE_PASSWORD` a las cuentas demo.
 * Nunca registra el valor de las contraseñas.
 */
private fun Application.aplicarPasswordsDeDemo(produccion: Boolean) {
    val empleado = System.getenv("EMPLEADO_PASSWORD")
    val estudiante = System.getenv("ESTUDIANTE_PASSWORD")

    if (produccion && empleado.isNullOrBlank() && estudiante.isNullOrBlank()) {
        log.warn(
            "APP_ENV=production sin EMPLEADO_PASSWORD ni ESTUDIANTE_PASSWORD: las cuentas demo " +
                "conservan la contraseña de desarrollo. Define ambas variables antes de exponer el servicio.",
        )
    }
    if (!empleado.isNullOrBlank() && empleado.length < 6) {
        log.warn("EMPLEADO_PASSWORD ignorada: debe tener al menos 6 caracteres.")
    }
    if (!estudiante.isNullOrBlank() && estudiante.length < 6) {
        log.warn("ESTUDIANTE_PASSWORD ignorada: debe tener al menos 6 caracteres.")
    }

    val actualizadas = SeedData.actualizarPasswordsDeDemo(empleado, estudiante)
    if (actualizadas > 0) {
        log.info("Contraseñas de cuentas demo actualizadas desde variables de entorno ($actualizadas).")
    }
}

fun Application.configureRouting(
    authService: AuthService,
    menuService: MenuService,
    pedidoService: PedidoService,
    config: AppConfig = AppConfig.fromEnv(),
    notificaciones: NotificacionService? = null,
    chatService: ChatService = ChatService(),
    asistenteService: AsistenteService? = null,
    loginLimiter: LoginRateLimiter = LoginRateLimiter(),
) {
    routing {
        get("/") {
            call.respond(mapOf("app" to "ComedorApp API", "status" to "ok"))
        }
        get("/health") {
            call.respond(mapOf("status" to "healthy"))
        }

        authRoutes(authService, notificaciones, loginLimiter)
        menuRoutes(menuService)
        configRoutes(config)
        pedidoRoutes(pedidoService, chatService)
        empleadoRoutes(pedidoService)
        asistenteService?.let { asistenteRoutes(it) }
    }
}
