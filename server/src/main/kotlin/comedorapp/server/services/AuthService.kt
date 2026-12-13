package comedorapp.server.services

import comedorapp.server.auth.ApiException
import comedorapp.server.auth.JwtConfig
import comedorapp.server.auth.PasswordService
import comedorapp.server.auth.toUsuarioDto
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.DispositivosTable
import comedorapp.server.db.tables.UsuariosTable
import comedorapp.shared.*
import io.ktor.http.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq

class AuthService(private val jwt: JwtConfig) {

    suspend fun register(req: RegistroRequest): AuthResponse {
        val correo = req.correo.trim().lowercase()
        val nombre = req.nombre.trim()
        validateEmail(correo)
        if (nombre.isBlank()) throw ApiException(HttpStatusCode.BadRequest, "El nombre es requerido", "VALIDATION_ERROR")
        if (req.password.length < 6) throw ApiException(HttpStatusCode.BadRequest, "La contraseña debe tener al menos 6 caracteres", "VALIDATION_ERROR")

        // Registro público siempre crea ESTUDIANTE (los empleados se crean por seed/admin).
        val rol = Rol.ESTUDIANTE

        val created: UsuarioDto = dbQuery {
            val exists = UsuariosTable.selectAll().where { UsuariosTable.correo eq correo }.count() > 0
            if (exists) throw ApiException(HttpStatusCode.Conflict, "El correo ya está registrado", "EMAIL_EXISTS")

            val id = UsuariosTable.insert {
                it[UsuariosTable.nombre] = nombre
                it[UsuariosTable.correo] = correo
                it[passwordHash] = PasswordService.hash(req.password)
                it[UsuariosTable.rol] = rol
                it[reputacionEstado] = ReputacionEstado.NORMAL
            } get UsuariosTable.id

            UsuariosTable.selectAll().where { UsuariosTable.id eq id }.single().toUsuarioDto()
        }

        val token = jwt.generateToken(created.id, created.rol)
        return AuthResponse(token = token, usuario = created)
    }

    suspend fun login(req: LoginRequest): AuthResponse {
        val correo = req.correo.trim().lowercase()
        val row = dbQuery {
            UsuariosTable.selectAll().where { UsuariosTable.correo eq correo }.singleOrNull()
        } ?: throw ApiException(HttpStatusCode.Unauthorized, "Credenciales inválidas", "INVALID_CREDENTIALS")

        val hash = row[UsuariosTable.passwordHash]
        if (!PasswordService.verify(req.password, hash)) {
            throw ApiException(HttpStatusCode.Unauthorized, "Credenciales inválidas", "INVALID_CREDENTIALS")
        }

        val user = row.toUsuarioDto()
        val token = jwt.generateToken(user.id, user.rol)
        return AuthResponse(token = token, usuario = user)
    }

    suspend fun me(userId: Int): UsuarioDto = dbQuery {
        UsuariosTable.selectAll().where { UsuariosTable.id eq userId }.singleOrNull()?.toUsuarioDto()
    } ?: throw ApiException(HttpStatusCode.NotFound, "Usuario no encontrado", "USER_NOT_FOUND")

    suspend fun registrarDispositivo(userId: Int, req: RegistrarDispositivoRequest): MensajeResponse {
        val token = req.tokenFcm.trim()
        if (token.isBlank()) throw ApiException(HttpStatusCode.BadRequest, "tokenFcm es requerido", "VALIDATION_ERROR")
        val plataforma = req.plataforma.trim().ifBlank { "ANDROID" }.take(30)

        dbQuery {
            // Un token FCM pertenece a un único usuario: si otro usuario había
            // iniciado sesión en el mismo dispositivo, se reasigna al actual.
            DispositivosTable.deleteWhere {
                (DispositivosTable.tokenFcm eq token) and (DispositivosTable.usuarioId neq userId)
            }
            // Evitar duplicados del mismo token para el mismo usuario.
            val existing = DispositivosTable.selectAll()
                .where { (DispositivosTable.usuarioId eq userId) and (DispositivosTable.tokenFcm eq token) }
                .singleOrNull()
            if (existing == null) {
                DispositivosTable.insert {
                    it[usuarioId] = userId
                    it[tokenFcm] = token
                    it[DispositivosTable.plataforma] = plataforma
                }
            } else if (existing[DispositivosTable.plataforma] != plataforma) {
                DispositivosTable.update({
                    (DispositivosTable.usuarioId eq userId) and (DispositivosTable.tokenFcm eq token)
                }) {
                    it[DispositivosTable.plataforma] = plataforma
                }
            }
        }
        return MensajeResponse("Dispositivo registrado")
    }

    suspend fun eliminarDispositivo(userId: Int, tokenFcm: String): MensajeResponse {
        val token = tokenFcm.trim()
        if (token.isBlank()) throw ApiException(HttpStatusCode.BadRequest, "token es requerido", "VALIDATION_ERROR")
        dbQuery {
            DispositivosTable.deleteWhere {
                (DispositivosTable.usuarioId eq userId) and (DispositivosTable.tokenFcm eq token)
            }
        }
        return MensajeResponse("Dispositivo eliminado")
    }

    private fun validateEmail(correo: String) {
        val ok = correo.isNotBlank() && correo.contains("@") && correo.contains(".")
        if (!ok) throw ApiException(HttpStatusCode.BadRequest, "Correo inválido", "VALIDATION_ERROR")
    }
}
