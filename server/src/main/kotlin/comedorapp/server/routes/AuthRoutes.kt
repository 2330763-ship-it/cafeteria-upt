package comedorapp.server.routes

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.LoginRateLimiter
import comedorapp.server.auth.requireAuthUser
import comedorapp.server.push.NotificacionService
import comedorapp.server.services.AuthService
import comedorapp.shared.LoginRequest
import comedorapp.shared.MensajeResponse
import comedorapp.shared.RegistrarDispositivoRequest
import comedorapp.shared.RegistroRequest
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.plugins.origin
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.authRoutes(
    authService: AuthService,
    notificaciones: NotificacionService? = null,
    loginLimiter: LoginRateLimiter = LoginRateLimiter(),
) {
    route("/auth") {
        post("/registro") {
            val req = call.receive<RegistroRequest>()
            val res = authService.register(req)
            call.respond(HttpStatusCode.Created, res)
        }
        post("/login") {
            val req = call.receive<LoginRequest>()
            val correo = req.correo.trim().lowercase()
            val ip = call.ipDelCliente()
            loginLimiter.verificarPermitido(correo, ip)
            try {
                val res = authService.login(req)
                loginLimiter.registrarExito(correo)
                call.respond(res)
            } catch (e: ApiException) {
                if (e.status == HttpStatusCode.Unauthorized) {
                    loginLimiter.registrarFallo(correo, ip)
                }
                throw e
            }
        }
    }

    authenticate("auth-jwt") {
        get("/me") {
            val user = call.requireAuthUser()
            call.respond(authService.me(user.id))
        }
        post("/dispositivos") {
            val user = call.requireAuthUser()
            val req = call.receive<RegistrarDispositivoRequest>()
            val res = authService.registrarDispositivo(user.id, req)
            call.respond(HttpStatusCode.Created, res)
        }
        delete("/dispositivos") {
            val user = call.requireAuthUser()
            val token = call.request.queryParameters["token"]
                ?: throw ApiException(HttpStatusCode.BadRequest, "token es requerido", "VALIDATION_ERROR")
            call.respond(authService.eliminarDispositivo(user.id, token))
        }
        post("/dispositivos/prueba") {
            val user = call.requireAuthUser()
            val servicio = notificaciones
                ?: return@post call.respond(
                    HttpStatusCode.ServiceUnavailable,
                    MensajeResponse("Las notificaciones push no están configuradas en el servidor"),
                )
            val enviadas = servicio.enviarPrueba(user.id)
            call.respond(
                MensajeResponse(
                    if (enviadas == 0) "No hay dispositivos registrados para este usuario"
                    else "Notificación de prueba enviada a $enviadas dispositivo(s)",
                ),
            )
        }
    }
}

/**
 * IP del cliente para el límite de intentos. Detrás de un proxy (Railway) se usa
 * la primera entrada de `X-Forwarded-For`; si no existe, la conexión directa.
 */
private fun ApplicationCall.ipDelCliente(): String {
    val reenviada = request.headers["X-Forwarded-For"]
        ?.split(',')
        ?.firstOrNull()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    return reenviada ?: request.origin.remoteHost
}
