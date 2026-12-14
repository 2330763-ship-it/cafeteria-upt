package comedorapp.server.db.tables

import comedorapp.shared.EstadoPedido
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.Rol
import comedorapp.shared.TiempoPreparacion
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.CurrentDateTime
import org.jetbrains.exposed.sql.kotlin.datetime.datetime

/** Usuarios: estudiantes y empleados. */
object UsuariosTable : Table("usuarios") {
    val id = integer("id").autoIncrement()
    val nombre = varchar("nombre", 120)
    val correo = varchar("correo", 160).uniqueIndex()
    val passwordHash = varchar("password_hash", 255)
    val rol = enumerationByName("rol", 20, Rol::class).default(Rol.ESTUDIANTE)
    val reputacionEstado = enumerationByName("reputacion_estado", 30, ReputacionEstado::class)
        .default(ReputacionEstado.NORMAL)
    val restringidoHasta = datetime("restringido_hasta").nullable()
    val creadoEn = datetime("creado_en").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)
}

/** Tokens FCM por dispositivo (un usuario puede tener varios). */
object DispositivosTable : Table("dispositivos") {
    val id = integer("id").autoIncrement()
    val usuarioId = reference("usuario_id", UsuariosTable.id, onDelete = ReferenceOption.CASCADE)
    val tokenFcm = varchar("token_fcm", 512)
    val plataforma = varchar("plataforma", 30).default("ANDROID")

    override val primaryKey = PrimaryKey(id)
}

/** Categorías del menú. */
object CategoriasTable : Table("categorias") {
    val id = integer("id").autoIncrement()
    val nombre = varchar("nombre", 100)

    override val primaryKey = PrimaryKey(id)
}

/** Productos del menú. */
object ProductosTable : Table("productos") {
    val id = integer("id").autoIncrement()
    val categoriaId = reference("categoria_id", CategoriasTable.id, onDelete = ReferenceOption.RESTRICT)
    val nombre = varchar("nombre", 150)
    val descripcion = varchar("descripcion", 500).default("")
    val precio = decimal("precio", 10, 2)
    val disponible = bool("disponible").default(true)
    val empaquetado = bool("empaquetado").default(false)
    val imagenUrl = varchar("imagen_url", 500).nullable()
    val stock = integer("stock").default(0)
    val tiempoPreparacion = enumerationByName("tiempo_preparacion", 20, TiempoPreparacion::class)
        .default(TiempoPreparacion.INMEDIATO)

    override val primaryKey = PrimaryKey(id)
}

/** Promociones/combos. */
object PromocionesTable : Table("promociones") {
    val id = integer("id").autoIncrement()
    val titulo = varchar("titulo", 150)
    val descripcion = varchar("descripcion", 500).default("")
    val precioCombo = decimal("precio_combo", 10, 2)
    val vigenteHasta = datetime("vigente_hasta").nullable()
    val activa = bool("activa").default(true)

    override val primaryKey = PrimaryKey(id)
}

/** Productos que componen una promoción/combo. */
object PromocionProductosTable : Table("promocion_productos") {
    val promocionId = reference("promocion_id", PromocionesTable.id, onDelete = ReferenceOption.CASCADE)
    val productoId = reference("producto_id", ProductosTable.id, onDelete = ReferenceOption.RESTRICT)
    val cantidad = integer("cantidad")

    override val primaryKey = PrimaryKey(promocionId, productoId)
}

/** Pedidos. */
object PedidosTable : Table("pedidos") {
    val id = integer("id").autoIncrement()
    val usuarioId = reference("usuario_id", UsuariosTable.id, onDelete = ReferenceOption.RESTRICT)
    val estado = enumerationByName("estado", 30, EstadoPedido::class)
        .default(EstadoPedido.PENDIENTE_CONFIRMACION)
    val total = decimal("total", 10, 2)
    val horaRecogida = datetime("hora_recogida").nullable()
    val codigoQr = varchar("codigo_qr", 100).uniqueIndex()
    val creadoEn = datetime("creado_en").defaultExpression(CurrentDateTime)
    val confirmadoEn = datetime("confirmado_en").nullable()
    val limiteRecogida = datetime("limite_recogida").nullable()
    val entregadoEn = datetime("entregado_en").nullable()

    override val primaryKey = PrimaryKey(id)
}

/** Productos incluidos en un pedido (con precio histórico). */
object PedidoProductosTable : Table("pedido_productos") {
    val pedidoId = reference("pedido_id", PedidosTable.id, onDelete = ReferenceOption.CASCADE)
    val productoId = reference("producto_id", ProductosTable.id, onDelete = ReferenceOption.RESTRICT)
    val cantidad = integer("cantidad")
    val precio = decimal("precio", 10, 2)

    override val primaryKey = PrimaryKey(pedidoId, productoId)
}

/** Combos/promociones incluidos en un pedido con su precio histórico. */
object PedidoPromocionesTable : Table("pedido_promociones") {
    val pedidoId = reference("pedido_id", PedidosTable.id, onDelete = ReferenceOption.CASCADE)
    val promocionId = reference("promocion_id", PromocionesTable.id, onDelete = ReferenceOption.RESTRICT)
    val cantidad = integer("cantidad")
    val precio = decimal("precio", 10, 2)

    override val primaryKey = PrimaryKey(pedidoId, promocionId)
}

/**
 * Llegadas del estudiante a la cafetería (botón "Ya llegué").
 * Un pedido solo puede tener una llegada; el servidor valida la distancia.
 */
object LlegadasTable : Table("llegadas") {
    val id = integer("id").autoIncrement()
    val pedidoId = reference("pedido_id", PedidosTable.id, onDelete = ReferenceOption.CASCADE).uniqueIndex()
    val latitud = double("latitud")
    val longitud = double("longitud")
    /** Distancia calculada por el servidor en metros. */
    val distancia = double("distancia")
    val fecha = datetime("fecha").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)
}

/** Registro de incumplimientos (no recogió el pedido). */
object IncumplimientosTable : Table("incumplimientos") {
    val id = integer("id").autoIncrement()
    val usuarioId = reference("usuario_id", UsuariosTable.id, onDelete = ReferenceOption.CASCADE)
    val pedidoId = reference("pedido_id", PedidosTable.id, onDelete = ReferenceOption.CASCADE)
    val fecha = datetime("fecha").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)
}

/**
 * Registro de notificaciones push ya enviadas por pedido y tipo.
 * Evita duplicados en los jobs (recordatorio, expiraciones, etc.).
 */
object NotificacionesEnviadasTable : Table("notificaciones_enviadas") {
    val id = integer("id").autoIncrement()
    val pedidoId = reference("pedido_id", PedidosTable.id, onDelete = ReferenceOption.CASCADE).nullable()
    val tipo = varchar("tipo", 50)
    val enviadoEn = datetime("enviado_en").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)

    init {
        uniqueIndex("ux_notificaciones_pedido_tipo", pedidoId, tipo)
    }
}

/** Reseñas de productos. */
object ResenasTable : Table("resenas") {
    val id = integer("id").autoIncrement()
    val productoId = reference("producto_id", ProductosTable.id, onDelete = ReferenceOption.CASCADE)
    val usuarioId = reference("usuario_id", UsuariosTable.id, onDelete = ReferenceOption.CASCADE)
    val calificacion = integer("calificacion") // 1-5
    val comentario = varchar("comentario", 1000).default("")
    val fecha = datetime("fecha").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)
}

/** Mensajes de chat por pedido (estudiante <-> empleado). */
object MensajesPedidoTable : Table("mensajes_pedido") {
    val id = integer("id").autoIncrement()
    val pedidoId = reference("pedido_id", PedidosTable.id, onDelete = ReferenceOption.CASCADE)
    val emisorId = reference("emisor_id", UsuariosTable.id, onDelete = ReferenceOption.CASCADE)
    val texto = text("texto")
    val fecha = datetime("fecha").defaultExpression(CurrentDateTime)

    override val primaryKey = PrimaryKey(id)
}

/**
 * Último mensaje leído por un usuario en un pedido.
 * Permite calcular cuántos mensajes no ha leído sin modificar `mensajes_pedido`.
 */
object MensajesLeidosTable : Table("mensajes_leidos") {
    val pedidoId = reference("pedido_id", PedidosTable.id, onDelete = ReferenceOption.CASCADE)
    val usuarioId = reference("usuario_id", UsuariosTable.id, onDelete = ReferenceOption.CASCADE)
    val ultimoMensajeId = integer("ultimo_mensaje_id").default(0)

    override val primaryKey = PrimaryKey(pedidoId, usuarioId)
}
