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

                // Acepta ?estado=LISTO, ?estado=LISTO&estado=ENTREGADO y ?estado=LISTO,ENTREGADO.
                val crudos = call.request.queryParameters.getAll("estado").orEmpty()
                    .flatMap { it.split(',') }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val estados = if (crudos.isEmpty()) {
                    null
                } else {
                    crudos.map { raw ->
                        runCatching { EstadoPedido.valueOf(raw) }.getOrNull()
                            ?: return@get call.respond(
                                HttpStatusCode.BadRequest,
                                mapOf("error" to "Estado inválido: $raw"),
                            )
                    }.distinct()
                }
                call.respond(pedidoService.listarPedidosPorEstados(estados, user.id))
            }

            get("/resumen") {
                val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
                call.respond(pedidoService.resumenDelDia())
            }

            get("/{id}") {
                val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
                val id = call.parameters["id"]?.toIntOrNull()
                    ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
                call.respond(pedidoService.obtenerPedido(user.id, Rol.EMPLEADO, id))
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
