package comedorapp.server.services

import comedorapp.server.auth.ApiException
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.MensajesLeidosTable
import comedorapp.server.db.tables.MensajesPedidoTable
import comedorapp.server.db.tables.PedidosTable
import comedorapp.server.db.tables.UsuariosTable
import comedorapp.server.push.PedidoNotificaciones
import comedorapp.server.push.SinNotificaciones
import comedorapp.shared.EstadoPedido
import comedorapp.shared.MensajePedidoDto
import comedorapp.shared.Rol
import io.ktor.http.*
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.util.concurrent.ConcurrentHashMap

/**
 * Chat por pedido entre el estudiante dueño y los empleados.
 *
 * Reglas de negocio:
 * - Solo el dueño del pedido o un empleado pueden leer/escribir.
 * - Se puede escribir mientras el pedido esté activo (pendiente, en preparación o listo).
 * - Texto de 1 a 300 caracteres, sin HTML ni caracteres de control.
 * - Máximo 1 mensaje por segundo por usuario.
 * - Leer el chat marca los mensajes como leídos para calcular el contador de no leídos.
 */
class ChatService(
    private val notificaciones: PedidoNotificaciones = SinNotificaciones,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    /** Último envío por usuario; el reloj es inyectable para pruebas deterministas. */
    private val ultimoEnvio = ConcurrentHashMap<Int, Instant>()

    suspend fun listar(usuarioId: Int, rol: Rol, pedidoId: Int, desde: Int? = null): List<MensajePedidoDto> =
        dbQuery {
            val pedido = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
            validarAcceso(usuarioId, rol, pedido)

            val filtroDesde = desde?.takeIf { it > 0 }
            val mensajes = MensajesPedidoTable.selectAll()
                .where {
                    if (filtroDesde != null) {
                        (MensajesPedidoTable.pedidoId eq pedidoId) and (MensajesPedidoTable.id greater filtroDesde)
                    } else {
                        MensajesPedidoTable.pedidoId eq pedidoId
                    }
                }
                .orderBy(MensajesPedidoTable.id, SortOrder.ASC)
                .toList()

            val emisores = UsuariosTable.selectAll().associate {
                it[UsuariosTable.id] to (it[UsuariosTable.nombre] to it[UsuariosTable.rol])
            }

            // Leer el chat limpia el contador de no leídos del usuario que consulta.
            val ultimoId = MensajesPedidoTable.selectAll()
                .where { MensajesPedidoTable.pedidoId eq pedidoId }
                .maxOfOrNull { it[MensajesPedidoTable.id] } ?: 0
            marcarLeidoEnTx(pedidoId, usuarioId, ultimoId)

            mensajes.map { row ->
                val emisorId = row[MensajesPedidoTable.emisorId]
                val (nombre, rolEmisor) = emisores[emisorId] ?: (null to Rol.ESTUDIANTE)
                MensajePedidoDto(
                    id = row[MensajesPedidoTable.id],
                    pedidoId = pedidoId,
                    emisorId = emisorId,
                    nombreEmisor = if (rolEmisor == Rol.EMPLEADO) "Cafetería" else nombre,
                    texto = row[MensajesPedidoTable.texto],
                    fecha = row[MensajesPedidoTable.fecha].toUtcIsoString(),
                )
            }
        }

    suspend fun enviar(usuarioId: Int, rol: Rol, pedidoId: Int, texto: String): MensajePedidoDto {
        val limpio = validarTexto(texto)
        val ahora = clock()
        val anterior = ultimoEnvio[usuarioId]
        if (anterior != null && ahora.toEpochMilliseconds() - anterior.toEpochMilliseconds() < 1_000) {
            throw ApiException(
                HttpStatusCode.TooManyRequests,
                "Espera un segundo antes de enviar otro mensaje.",
                "RATE_LIMITED",
            )
        }

        val datos = dbQuery {
            val pedido = PedidosTable.selectAll().where { PedidosTable.id eq pedidoId }.singleOrNull()
                ?: throw ApiException(HttpStatusCode.NotFound, "Pedido no encontrado", "ORDER_NOT_FOUND")
            validarAcceso(usuarioId, rol, pedido)

            val estado = pedido[PedidosTable.estado]
            if (!estado.permiteChat()) {
                throw ApiException(HttpStatusCode.Conflict, "El chat de este pedido está cerrado.", "CHAT_CLOSED")
            }

            val nombre = if (rol == Rol.EMPLEADO) {
                "Cafetería"
            } else {
                UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }
                    .singleOrNull()?.get(UsuariosTable.nombre)
            }

            val mensajeId = MensajesPedidoTable.insert {
                it[MensajesPedidoTable.pedidoId] = pedidoId
                it[emisorId] = usuarioId
                it[MensajesPedidoTable.texto] = limpio
                it[fecha] = ahora.toLocalDateTimeUtc()
            } get MensajesPedidoTable.id

            DatosMensaje(
                mensaje = MensajePedidoDto(
                    id = mensajeId,
                    pedidoId = pedidoId,
                    emisorId = usuarioId,
                    nombreEmisor = nombre,
                    texto = limpio,
                    fecha = ahora.toString(),
                ),
                propietarioId = pedido[PedidosTable.usuarioId],
                estado = estado,
            )
        }

        ultimoEnvio[usuarioId] = ahora
        // Quien escribe tiene el chat abierto: su propio mensaje queda leído.
        dbQuery { marcarLeidoEnTx(pedidoId, usuarioId, datos.mensaje.id) }
        notificaciones.mensajeChat(
            pedidoId = pedidoId,
            usuarioIdPropietario = datos.propietarioId,
            estado = datos.estado,
            texto = limpio,
            remitenteEsEmpleado = rol == Rol.EMPLEADO,
        )
        return datos.mensaje
    }

    private data class DatosMensaje(
        val mensaje: MensajePedidoDto,
        val propietarioId: Int,
        val estado: EstadoPedido,
    )

    private fun validarAcceso(usuarioId: Int, rol: Rol, pedido: ResultRow) {
        if (rol != Rol.EMPLEADO && pedido[PedidosTable.usuarioId] != usuarioId) {
            throw ApiException(HttpStatusCode.Forbidden, "No puedes acceder a este chat", "FORBIDDEN")
        }
    }

    private fun validarTexto(texto: String): String {
        val limpio = texto.trim()
        if (limpio.isEmpty()) {
            throw ApiException(HttpStatusCode.BadRequest, "El mensaje no puede estar vacío", "EMPTY_MESSAGE")
        }
        if (limpio.length > 300) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "El mensaje no puede superar los 300 caracteres",
                "MESSAGE_TOO_LONG",
            )
        }
        if (limpio.any { it == '<' || it == '>' } || limpio.any { esControlInvalido(it) }) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "El mensaje contiene caracteres no permitidos",
                "INVALID_MESSAGE",
            )
        }
        return limpio
    }

    private fun esControlInvalido(c: Char): Boolean {
        val codigo = c.code
        val esControl = codigo in 0..31 || codigo in 127..159
        return esControl && c != '\n' && c != '\t'
    }

    private fun EstadoPedido.permiteChat(): Boolean =
        this == EstadoPedido.PENDIENTE_CONFIRMACION ||
            this == EstadoPedido.EN_PREPARACION ||
            this == EstadoPedido.LISTO

    private fun marcarLeidoEnTx(pedidoId: Int, usuarioId: Int, ultimoMensajeId: Int) {
        val actual = MensajesLeidosTable.selectAll()
            .where { (MensajesLeidosTable.pedidoId eq pedidoId) and (MensajesLeidosTable.usuarioId eq usuarioId) }
            .singleOrNull()
        if (actual == null) {
            if (ultimoMensajeId <= 0) return
            runCatching {
                MensajesLeidosTable.insert {
                    it[MensajesLeidosTable.pedidoId] = pedidoId
                    it[MensajesLeidosTable.usuarioId] = usuarioId
                    it[MensajesLeidosTable.ultimoMensajeId] = ultimoMensajeId
                }
            }
        } else if (actual[MensajesLeidosTable.ultimoMensajeId] < ultimoMensajeId) {
            MensajesLeidosTable.update({
                (MensajesLeidosTable.pedidoId eq pedidoId) and (MensajesLeidosTable.usuarioId eq usuarioId)
            }) {
                it[MensajesLeidosTable.ultimoMensajeId] = ultimoMensajeId
            }
        }
    }
}

/** Cálculo del contador de mensajes no leídos; reutilizado por [PedidoService]. */
object ChatUnread {
    /**
     * Cuenta los mensajes de la otra parte posteriores al último leído.
     * Debe invocarse dentro de una transacción Exposed.
     */
    fun contarEnTx(pedidoId: Int, viewerId: Int, viewerEsEmpleado: Boolean): Int {
        if (viewerId <= 0) return 0
        val ultimoLeido = MensajesLeidosTable.selectAll()
            .where { (MensajesLeidosTable.pedidoId eq pedidoId) and (MensajesLeidosTable.usuarioId eq viewerId) }
            .singleOrNull()?.get(MensajesLeidosTable.ultimoMensajeId) ?: 0

        val rolEmisor = if (viewerEsEmpleado) Rol.ESTUDIANTE else Rol.EMPLEADO
        return (MensajesPedidoTable innerJoin UsuariosTable)
            .selectAll()
            .where {
                (MensajesPedidoTable.pedidoId eq pedidoId) and
                    (MensajesPedidoTable.id greater ultimoLeido) and
                    (UsuariosTable.rol eq rolEmisor)
            }
            .count()
            .toInt()
    }
}
