package comedorapp.server.routes

import comedorapp.server.auth.requireAuthUser
import comedorapp.server.services.PedidoService
import comedorapp.shared.CrearPedidoRequest
import comedorapp.shared.LlegadaRequest
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.pedidoRoutes(pedidoService: PedidoService) {
    authenticate("auth-jwt") {
        route("/pedidos") {
            post {
                val user = call.requireAuthUser()
                val req = call.receive<CrearPedidoRequest>()
                val pedido = pedidoService.crearPedido(user.id, req)
                call.respond(HttpStatusCode.Created, pedido)
            }

            get {
                val user = call.requireAuthUser()
                call.respond(pedidoService.listarMisPedidos(user.id))
            }

            get("/{id}") {
                val user = call.requireAuthUser()
                val id = call.parameters["id"]?.toIntOrNull()
                    ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
                call.respond(pedidoService.obtenerPedido(user.id, user.rol, id))
            }

            post("/{id}/confirmar") {
                val user = call.requireAuthUser()
                val id = call.parameters["id"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
                call.respond(pedidoService.confirmarPedido(user.id, id))
            }

            post("/{id}/cancelar") {
                val user = call.requireAuthUser()
                val id = call.parameters["id"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
                call.respond(pedidoService.cancelarPedido(user.id, id))
            }

            post("/{id}/llegue") {
                val user = call.requireAuthUser()
                val id = call.parameters["id"]?.toIntOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
                val req = call.receive<LlegadaRequest>()
                call.respond(pedidoService.marcarLlegue(user.id, id, req))
            }
        }
    }
}
