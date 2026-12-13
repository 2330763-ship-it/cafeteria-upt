package comedorapp.server.routes

import comedorapp.server.auth.requireAuthUser
import comedorapp.server.services.AsistenteService
import comedorapp.shared.ChatAsistenteRequest
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.asistenteRoutes(asistenteService: AsistenteService) {
    authenticate("auth-jwt") {
        post("/asistente/chat") {
            val user = call.requireAuthUser()
            val req = call.receive<ChatAsistenteRequest>()
            call.respond(asistenteService.chat(user.id, req))
        }
    }
}
