package comedorapp.server.routes

import comedorapp.server.auth.requireAuthUser
import comedorapp.server.auth.requireRole
import comedorapp.server.services.PedidoService
import comedorapp.shared.CambiarEstadoRequest
import comedorapp.shared.EstadoPedido
import comedorapp.shared.Rol
import comedorapp.shared.ValidarQrRequest
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.empleadoRoutes(pedidoService: PedidoService) {
    authenticate("auth-jwt") {
        route("/empleado/pedidos") {
            get {
                val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
                val estadoParam = call.request.queryParameters["estado"]
                val estado = estadoParam?.let {
                    runCatching { EstadoPedido.valueOf(it) }.getOrNull()
                        ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Estado inválido: $it"))
                }
                call.respond(pedidoService.listarPedidosPorEstado(estado, user.id))
            }

            patch("/{id}/estado") {
                val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
                val id = call.parameters["id"]?.toIntOrNull()
                    ?: return@patch call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
                val req = call.receive<CambiarEstadoRequest>()
                call.respond(pedidoService.cambiarEstado(user.id, id, req.estado))
            }

            post("/validar-qr") {
                val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
                val req = call.receive<ValidarQrRequest>()
                call.respond(pedidoService.validarQr(req.codigoQr, user.id))
            }
        }
    }
}
