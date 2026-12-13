package comedorapp.server.routes

import comedorapp.server.auth.requireAuthUser
import comedorapp.server.auth.requireRole
import comedorapp.server.services.MenuService
import comedorapp.shared.CrearResenaRequest
import comedorapp.shared.ProductoRequest
import comedorapp.shared.PromocionRequest
import comedorapp.shared.Rol
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.menuRoutes(menuService: MenuService) {
    get("/categorias") {
        call.respond(menuService.listarCategorias())
    }

    get("/productos") {
        val categoriaId = call.request.queryParameters["categoria"]?.toIntOrNull()
        call.respond(menuService.listarProductos(categoriaId))
    }

    get("/productos/{id}") {
        val id = call.parameters["id"]?.toIntOrNull()
            ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
        call.respond(menuService.obtenerProducto(id))
    }

    get("/promociones") {
        call.respond(menuService.listarPromociones())
    }

    authenticate("auth-jwt") {
        get("/productos/{id}/resenas") {
            val user = call.requireAuthUser()
            val id = call.parameters["id"]?.toIntOrNull()
                ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
            call.respond(menuService.listarResenas(id, user.id))
        }

        post("/productos/{id}/resenas") {
            val user = call.requireAuthUser()
            val id = call.parameters["id"]?.toIntOrNull()
                ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
            val req = call.receive<CrearResenaRequest>()
            call.respond(HttpStatusCode.Created, menuService.crearResena(user.id, id, req))
        }

        // CRUD de empleado
        post("/categorias") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val body = call.receive<Map<String, String>>()
            val nombre = body["nombre"] ?: ""
            call.respond(HttpStatusCode.Created, menuService.crearCategoria(nombre))
        }

        post("/productos") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val req = call.receive<ProductoRequest>()
            call.respond(HttpStatusCode.Created, menuService.crearProducto(req))
        }

        put("/productos/{id}") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val id = call.parameters["id"]?.toIntOrNull()
                ?: return@put call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
            val req = call.receive<ProductoRequest>()
            call.respond(menuService.actualizarProducto(id, req))
        }

        delete("/productos/{id}") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val id = call.parameters["id"]?.toIntOrNull()
                ?: return@delete call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
            call.respond(menuService.eliminarProducto(id))
        }

        patch("/productos/{id}/disponibilidad") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val id = call.parameters["id"]?.toIntOrNull()
                ?: return@patch call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
            val body = call.receive<Map<String, Boolean>>()
            val disponible = body["disponible"] ?: return@patch call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Campo 'disponible' requerido"))
            call.respond(menuService.actualizarDisponibilidad(id, disponible))
        }

        patch("/productos/{id}/stock") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val id = call.parameters["id"]?.toIntOrNull()
                ?: return@patch call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
            val body = call.receive<Map<String, Int>>()
            val stock = body["stock"] ?: return@patch call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Campo 'stock' requerido"))
            call.respond(menuService.actualizarStock(id, stock))
        }

        post("/promociones") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val req = call.receive<PromocionRequest>()
            call.respond(HttpStatusCode.Created, menuService.crearPromocion(req))
        }

        put("/promociones/{id}") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val id = call.parameters["id"]?.toIntOrNull()
                ?: return@put call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
            val req = call.receive<PromocionRequest>()
            call.respond(menuService.actualizarPromocion(id, req))
        }

        delete("/promociones/{id}") {
            val user = call.requireAuthUser(); user.requireRole(Rol.EMPLEADO)
            val id = call.parameters["id"]?.toIntOrNull()
                ?: return@delete call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ID inválido"))
            call.respond(menuService.eliminarPromocion(id))
        }
    }
}
