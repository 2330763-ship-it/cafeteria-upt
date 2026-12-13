package comedorapp.server.auth

import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.UsuariosTable
import comedorapp.server.services.toUtcIsoString
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.Rol
import comedorapp.shared.UsuarioDto
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.response.*
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.selectAll

data class AuthUser(
    val id: Int,
    val rol: Rol,
)

class ApiException(
    val status: HttpStatusCode,
    override val message: String,
    val codigo: String? = null,
) : RuntimeException(message)

fun ApplicationCall.requireAuthUser(): AuthUser {
    val principal = principal<JWTPrincipal>() ?: throw ApiException(
        HttpStatusCode.Unauthorized, "No autenticado", "UNAUTHORIZED"
    )
    val userId = principal.payload.getClaim("userId").asInt() ?: throw ApiException(
        HttpStatusCode.Unauthorized, "Token inválido", "INVALID_TOKEN"
    )
    val rolName = principal.payload.getClaim("rol").asString() ?: throw ApiException(
        HttpStatusCode.Unauthorized, "Token inválido", "INVALID_TOKEN"
    )
    val rol = runCatching { Rol.valueOf(rolName) }.getOrElse {
        throw ApiException(HttpStatusCode.Unauthorized, "Token inválido", "INVALID_TOKEN")
    }
    return AuthUser(id = userId, rol = rol)
}

fun AuthUser.requireRole(vararg roles: Rol) {
    if (rol !in roles) throw ApiException(HttpStatusCode.Forbidden, "No tienes permisos para esta acción", "FORBIDDEN")
}

fun ResultRow.toUsuarioDto(): UsuarioDto = UsuarioDto(
    id = this[UsuariosTable.id],
    nombre = this[UsuariosTable.nombre],
    correo = this[UsuariosTable.correo],
    rol = this[UsuariosTable.rol],
    reputacionEstado = this[UsuariosTable.reputacionEstado],
    restringidoHasta = this[UsuariosTable.restringidoHasta]?.toUtcIsoString(),
)

suspend fun fetchUsuarioDto(userId: Int): UsuarioDto? = dbQuery {
    UsuariosTable.selectAll().where { UsuariosTable.id eq userId }.singleOrNull()?.toUsuarioDto()
}

suspend fun fetchUsuarioRow(userId: Int): ResultRow? = dbQuery {
    UsuariosTable.selectAll().where { UsuariosTable.id eq userId }.singleOrNull()
}
