package comedorapp.server.push

import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.DispositivosTable
import comedorapp.server.db.tables.NotificacionesEnviadasTable
import comedorapp.server.db.tables.UsuariosTable
import comedorapp.shared.EstadoPedido
import comedorapp.shared.PedidoDto
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.Rol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.innerJoin
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/** Tipos de notificación usados en `notificaciones_enviadas` y en el payload `tipo`. */
object TipoNotificacion {
    const val PEDIDO_CREADO = "PEDIDO_CREADO"
    const val PEDIDO_CONFIRMADO = "PEDIDO_CONFIRMADO"
    const val PEDIDO_LISTO = "PEDIDO_LISTO"
    const val RECORDATORIO_RECOGIDA = "RECORDATORIO_RECOGIDA"
    const val PEDIDO_NO_RECOGIDO = "PEDIDO_NO_RECOGIDO"
    const val PEDIDO_CANCELADO = "PEDIDO_CANCELADO"
    const val ESTUDIANTE_LLEGO = "ESTUDIANTE_LLEGO"
    const val MENSAJE_CHAT = "MENSAJE_CHAT"
    const val PRUEBA = "PRUEBA"
}

/**
 * Punto único por el que pasan las notificaciones de pedidos.
 * Las implementaciones reales envían en segundo plano; [SinNotificaciones] se usa
 * en pruebas y como valor por defecto para no acoplar la lógica de pedidos.
 */
interface PedidoNotificaciones {
    fun pedidoCreado(pedido: PedidoDto)
    fun pedidoConfirmado(pedido: PedidoDto)
    fun pedidoListo(pedido: PedidoDto)
    fun recordatorioRecogida(pedido: PedidoDto)
    fun pedidoNoRecogido(pedido: PedidoDto, estadoReputacion: ReputacionEstado)
    fun canceladoSinConfirmar(pedido: PedidoDto, estadoReputacion: ReputacionEstado)
    fun estudianteLlego(pedido: PedidoDto)

    /**
     * Aviso de un mensaje nuevo en el chat del pedido. Se envía a la otra parte
     * (estudiante -> empleados, empleado -> dueño del pedido). Nunca debe lanzar.
     */
    fun mensajeChat(
        pedidoId: Int,
        usuarioIdPropietario: Int,
        estado: EstadoPedido,
        texto: String,
        remitenteEsEmpleado: Boolean,
    )
}

object SinNotificaciones : PedidoNotificaciones {
    override fun pedidoCreado(pedido: PedidoDto) = Unit
    override fun pedidoConfirmado(pedido: PedidoDto) = Unit
    override fun pedidoListo(pedido: PedidoDto) = Unit
    override fun recordatorioRecogida(pedido: PedidoDto) = Unit
    override fun pedidoNoRecogido(pedido: PedidoDto, estadoReputacion: ReputacionEstado) = Unit
    override fun canceladoSinConfirmar(pedido: PedidoDto, estadoReputacion: ReputacionEstado) = Unit
    override fun estudianteLlego(pedido: PedidoDto) = Unit
    override fun mensajeChat(
        pedidoId: Int,
        usuarioIdPropietario: Int,
        estado: EstadoPedido,
        texto: String,
        remitenteEsEmpleado: Boolean,
    ) = Unit
}

class NotificacionService(
    private val fcm: FcmClient,
    private val scope: CoroutineScope,
    private val confirmacionMinutos: Int,
    private val logger: Logger = LoggerFactory.getLogger(NotificacionService::class.java),
) : PedidoNotificaciones {

    // ===================== API para pedidos/jobs (no bloqueante) =====================

    override fun pedidoCreado(pedido: PedidoDto) = lanzar { enviarPedidoCreado(pedido) }
    override fun pedidoConfirmado(pedido: PedidoDto) = lanzar { enviarPedidoConfirmado(pedido) }
    override fun pedidoListo(pedido: PedidoDto) = lanzar { enviarPedidoListo(pedido) }
    override fun recordatorioRecogida(pedido: PedidoDto) = lanzar { enviarRecordatorioRecogida(pedido) }

    override fun pedidoNoRecogido(pedido: PedidoDto, estadoReputacion: ReputacionEstado) =
        lanzar { enviarPedidoNoRecogido(pedido, estadoReputacion) }

    override fun canceladoSinConfirmar(pedido: PedidoDto, estadoReputacion: ReputacionEstado) =
        lanzar { enviarCanceladoSinConfirmar(pedido, estadoReputacion) }

    override fun estudianteLlego(pedido: PedidoDto) = lanzar { enviarEstudianteLlego(pedido) }

    override fun mensajeChat(
        pedidoId: Int,
        usuarioIdPropietario: Int,
        estado: EstadoPedido,
        texto: String,
        remitenteEsEmpleado: Boolean,
    ) = lanzar { enviarMensajeChat(pedidoId, usuarioIdPropietario, estado, texto, remitenteEsEmpleado) }

    // ===================== Envíos (suspend para pruebas deterministas) =====================

    suspend fun enviarPedidoCreado(pedido: PedidoDto) {
        if (!puedeEnviar(TipoNotificacion.PEDIDO_CREADO)) return
        if (!marcarSiNueva(pedido.id, TipoNotificacion.PEDIDO_CREADO)) return
        enviarAUsuario(
            usuarioId = pedido.usuarioId,
            titulo = "¿Vas por él?",
            cuerpo = "Tienes $confirmacionMinutos minutos para confirmar tu pedido #${pedido.id}. Confirma en la app.",
            datos = datosPedido(pedido, TipoNotificacion.PEDIDO_CREADO),
        )
    }

    suspend fun enviarPedidoConfirmado(pedido: PedidoDto) {
        if (!puedeEnviar(TipoNotificacion.PEDIDO_CONFIRMADO)) return
        if (!marcarSiNueva(pedido.id, TipoNotificacion.PEDIDO_CONFIRMADO)) return
        val nombre = pedido.nombreUsuario?.takeIf { it.isNotBlank() } ?: "un estudiante"
        enviarATokens(
            tokens = tokensDeEmpleados(),
            titulo = "Nuevo pedido #${pedido.id}",
            cuerpo = "Pedido de $nombre. Prepáralo en cuanto puedas.",
            datos = datosPedido(pedido, TipoNotificacion.PEDIDO_CONFIRMADO),
        )
    }

    suspend fun enviarPedidoListo(pedido: PedidoDto) {
        if (!puedeEnviar(TipoNotificacion.PEDIDO_LISTO)) return
        if (!marcarSiNueva(pedido.id, TipoNotificacion.PEDIDO_LISTO)) return
        enviarAUsuario(
            usuarioId = pedido.usuarioId,
            titulo = "Tu pedido está listo",
            cuerpo = "Pedido #${pedido.id}: pasa a recogerlo y muestra tu código QR.",
            datos = datosPedido(pedido, TipoNotificacion.PEDIDO_LISTO),
        )
    }

    suspend fun enviarRecordatorioRecogida(pedido: PedidoDto) {
        if (!puedeEnviar(TipoNotificacion.RECORDATORIO_RECOGIDA)) return
        if (!marcarSiNueva(pedido.id, TipoNotificacion.RECORDATORIO_RECOGIDA)) return
        enviarAUsuario(
            usuarioId = pedido.usuarioId,
            titulo = "Te quedan 5 min para recoger",
            cuerpo = "Pedido #${pedido.id}: si no lo recoges a tiempo, se marcará como no recogido y afectará tu reputación.",
            datos = datosPedido(pedido, TipoNotificacion.RECORDATORIO_RECOGIDA),
        )
    }

    suspend fun enviarPedidoNoRecogido(pedido: PedidoDto, estadoReputacion: ReputacionEstado) {
        if (!puedeEnviar(TipoNotificacion.PEDIDO_NO_RECOGIDO)) return
        if (!marcarSiNueva(pedido.id, TipoNotificacion.PEDIDO_NO_RECOGIDO)) return
        enviarAUsuario(
            usuarioId = pedido.usuarioId,
            titulo = "Pedido no recogido",
            cuerpo = "Pedido #${pedido.id} no fue recogido. Tu reputación quedó en ${etiquetaReputacion(estadoReputacion)}.",
            datos = datosPedido(pedido, TipoNotificacion.PEDIDO_NO_RECOGIDO) +
                ("reputacion" to estadoReputacion.name),
        )
    }

    suspend fun enviarCanceladoSinConfirmar(pedido: PedidoDto, estadoReputacion: ReputacionEstado) {
        if (!puedeEnviar(TipoNotificacion.PEDIDO_CANCELADO)) return
        if (!marcarSiNueva(pedido.id, TipoNotificacion.PEDIDO_CANCELADO)) return
        enviarAUsuario(
            usuarioId = pedido.usuarioId,
            titulo = "Pedido cancelado",
            cuerpo = "Pedido #${pedido.id} cancelado por no confirmar en $confirmacionMinutos minutos. " +
                "Tu reputación quedó en ${etiquetaReputacion(estadoReputacion)}.",
            datos = datosPedido(pedido, TipoNotificacion.PEDIDO_CANCELADO) +
                ("reputacion" to estadoReputacion.name),
        )
    }

    /** Avisa a los empleados que el estudiante ya está en la cafetería. */
    suspend fun enviarEstudianteLlego(pedido: PedidoDto) {
        if (!puedeEnviar(TipoNotificacion.ESTUDIANTE_LLEGO)) return
        if (!marcarSiNueva(pedido.id, TipoNotificacion.ESTUDIANTE_LLEGO)) return
        val nombre = pedido.nombreUsuario?.takeIf { it.isNotBlank() } ?: "Un estudiante"
        enviarATokens(
            tokens = tokensDeEmpleados(),
            titulo = "Estudiante en la cafetería",
            cuerpo = "$nombre ya llegó por el pedido #${pedido.id}",
            datos = datosPedido(pedido, TipoNotificacion.ESTUDIANTE_LLEGO),
        )
    }

    /**
     * Notifica un mensaje nuevo del chat a la otra parte.
     * No usa deduplicación: cada mensaje es un aviso independiente.
     */
    suspend fun enviarMensajeChat(
        pedidoId: Int,
        usuarioIdPropietario: Int,
        estado: EstadoPedido,
        texto: String,
        remitenteEsEmpleado: Boolean,
    ) {
        if (!puedeEnviar(TipoNotificacion.MENSAJE_CHAT)) return
        val resumen = texto.trim().let { if (it.length > 80) it.take(80) + "…" else it }
        val datos = mapOf(
            "tipo" to TipoNotificacion.MENSAJE_CHAT,
            "pedidoId" to pedidoId.toString(),
            "estado" to estado.name,
        )
        if (remitenteEsEmpleado) {
            enviarAUsuario(
                usuarioId = usuarioIdPropietario,
                titulo = "Mensaje de la cafetería",
                cuerpo = "Pedido #$pedidoId: $resumen",
                datos = datos,
            )
        } else {
            enviarATokens(
                tokens = tokensDeEmpleados(),
                titulo = "Nuevo mensaje de un estudiante",
                cuerpo = "Pedido #$pedidoId: $resumen",
                datos = datos,
            )
        }
    }

    /** Notificación de depuración al propio usuario. Devuelve cuántos dispositivos había. */
    suspend fun enviarPrueba(usuarioId: Int): Int {
        val tokens = tokensDeUsuario(usuarioId)
        if (tokens.isEmpty()) {
            logger.info("Notificación de prueba: el usuario $usuarioId no tiene dispositivos registrados.")
            return 0
        }
        enviarATokens(
            tokens = tokens,
            titulo = "Notificación de prueba",
            cuerpo = "¡Las notificaciones de ComedorApp están funcionando!",
            datos = mapOf(
                "tipo" to TipoNotificacion.PRUEBA,
                "pedidoId" to "",
                "estado" to "",
            ),
        )
        return tokens.size
    }

    // ===================== Internos =====================

    private fun lanzar(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                logger.warn("No se pudo enviar la notificación push: ${e.message}")
            }
        }
    }

    private fun puedeEnviar(tipo: String): Boolean {
        if (fcm.disponible) return true
        logger.debug("FCM no configurado: se omite la notificación $tipo.")
        return false
    }

    private suspend fun enviarAUsuario(
        usuarioId: Int,
        titulo: String,
        cuerpo: String,
        datos: Map<String, String>,
    ) {
        val tokens = tokensDeUsuario(usuarioId)
        if (tokens.isEmpty()) {
            logger.info("Sin dispositivos registrados para el usuario $usuarioId ('$titulo').")
            return
        }
        enviarATokens(tokens, titulo, cuerpo, datos)
    }

    private suspend fun enviarATokens(
        tokens: Collection<String>,
        titulo: String,
        cuerpo: String,
        datos: Map<String, String>,
    ) {
        tokens.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { token ->
            when (val resultado = fcm.enviar(token, titulo, cuerpo, datos)) {
                ResultadoEnvioFcm.Enviado ->
                    logger.info("Notificación '${datos["tipo"]}' enviada (${datos["pedidoId"] ?: "sin pedido"}).")
                ResultadoEnvioFcm.TokenInvalido -> eliminarToken(token)
                is ResultadoEnvioFcm.Error ->
                    logger.warn("FCM no pudo entregar '${datos["tipo"]}': ${resultado.mensaje}")
            }
        }
    }

    private suspend fun tokensDeUsuario(usuarioId: Int): List<String> = dbQuery {
        DispositivosTable.selectAll()
            .where { DispositivosTable.usuarioId eq usuarioId }
            .map { it[DispositivosTable.tokenFcm] }
    }

    private suspend fun tokensDeEmpleados(): List<String> = dbQuery {
        (DispositivosTable innerJoin UsuariosTable)
            .selectAll()
            .where { UsuariosTable.rol eq Rol.EMPLEADO }
            .map { it[DispositivosTable.tokenFcm] }
    }

    private suspend fun eliminarToken(token: String) {
        val eliminados = dbQuery {
            DispositivosTable.deleteWhere { DispositivosTable.tokenFcm eq token }
        }
        logger.warn("Token FCM inválido eliminado de dispositivos (filas=$eliminados).")
    }

    private suspend fun marcarSiNueva(pedidoId: Int, tipo: String): Boolean = dbQuery {
        val existe = NotificacionesEnviadasTable.selectAll()
            .where {
                (NotificacionesEnviadasTable.pedidoId eq pedidoId) and
                    (NotificacionesEnviadasTable.tipo eq tipo)
            }
            .any()
        if (existe) return@dbQuery false

        runCatching {
            NotificacionesEnviadasTable.insert {
                it[NotificacionesEnviadasTable.pedidoId] = pedidoId
                it[NotificacionesEnviadasTable.tipo] = tipo
            }
        }.isSuccess
    }

    private fun datosPedido(pedido: PedidoDto, tipo: String): Map<String, String> = mapOf(
        "tipo" to tipo,
        "pedidoId" to pedido.id.toString(),
        "estado" to pedido.estado.name,
    )

    private fun etiquetaReputacion(estado: ReputacionEstado): String = when (estado) {
        ReputacionEstado.NORMAL -> "normal"
        ReputacionEstado.ADVERTIDO -> "advertido"
        ReputacionEstado.RESTRINGIDO -> "restringido temporalmente"
        ReputacionEstado.SOLO_PRESENCIAL -> "solo presencial"
    }
}
