package comedorapp.server.routes

import comedorapp.server.auth.requireAuthUser
import comedorapp.server.services.AuthService
import comedorapp.shared.LoginRequest
import comedorapp.shared.RegistrarDispositivoRequest
import comedorapp.shared.RegistroRequest
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.authRoutes(authService: AuthService) {
    route("/auth") {
        post("/registro") {
            val req = call.receive<RegistroRequest>()
            val res = authService.register(req)
            call.respond(HttpStatusCode.Created, res)
        }
        post("/login") {
            val req = call.receive<LoginRequest>()
            val res = authService.login(req)
            call.respond(res)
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
    }
}
