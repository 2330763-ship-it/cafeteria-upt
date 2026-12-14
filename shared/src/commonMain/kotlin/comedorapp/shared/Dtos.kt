package comedorapp.shared

import kotlinx.serialization.Serializable

// ===================== AUTH =====================

@Serializable
data class RegistroRequest(
    val nombre: String,
    val correo: String,
    val password: String,
    val rol: Rol = Rol.ESTUDIANTE
)

@Serializable
data class LoginRequest(
    val correo: String,
    val password: String
)

@Serializable
data class AuthResponse(
    val token: String,
    val usuario: UsuarioDto
)

@Serializable
data class UsuarioDto(
    val id: Int,
    val nombre: String,
    val correo: String,
    val rol: Rol,
    val reputacionEstado: ReputacionEstado = ReputacionEstado.NORMAL,
    val restringidoHasta: String? = null
)

// ===================== CATEGORÍAS / PRODUCTOS =====================

@Serializable
data class CategoriaDto(
    val id: Int,
    val nombre: String
)

@Serializable
data class ProductoDto(
    val id: Int,
    val categoriaId: Int,
    val nombre: String,
    val descripcion: String = "",
    val precio: Double,
    val disponible: Boolean = true,
    val empaquetado: Boolean = false,
    val imagenUrl: String? = null,
    val stock: Int = 0,
    val calificacionPromedio: Double? = null,
    val tiempoPreparacion: TiempoPreparacion = TiempoPreparacion.INMEDIATO
)

@Serializable
data class ProductoRequest(
    val categoriaId: Int,
    val nombre: String,
    val descripcion: String = "",
    val precio: Double,
    val disponible: Boolean = true,
    val empaquetado: Boolean = false,
    val imagenUrl: String? = null,
    val stock: Int = 0,
    val tiempoPreparacion: TiempoPreparacion = TiempoPreparacion.INMEDIATO
)

// ===================== PROMOCIONES =====================

@Serializable
data class PromocionComponenteDto(
    val productoId: Int,
    val nombreProducto: String,
    val cantidad: Int,
    val precioUnitario: Double,
    val tiempoPreparacion: TiempoPreparacion = TiempoPreparacion.INMEDIATO,
    val empaquetado: Boolean = false,
    val disponible: Boolean = true,
    val stock: Int = 0
)

@Serializable
data class PromocionComponenteRequest(
    val productoId: Int,
    val cantidad: Int
)

@Serializable
data class PromocionDto(
    val id: Int,
    val titulo: String,
    val descripcion: String = "",
    val precioCombo: Double,
    val vigenteHasta: String? = null,
    val activa: Boolean = true,
    val componentes: List<PromocionComponenteDto> = emptyList(),
    val precioNormalTotal: Double = 0.0,
    val ahorro: Double = 0.0
)

@Serializable
data class PromocionRequest(
    val titulo: String,
    val descripcion: String = "",
    val precioCombo: Double,
    val vigenteHasta: String? = null,
    val activa: Boolean = true,
    val componentes: List<PromocionComponenteRequest> = emptyList()
)

// ===================== PEDIDOS =====================

@Serializable
data class PedidoItemRequest(
    val productoId: Int,
    val cantidad: Int
)

@Serializable
data class PedidoPromocionRequest(
    val promocionId: Int,
    val cantidad: Int
)

@Serializable
data class CrearPedidoRequest(
    val items: List<PedidoItemRequest> = emptyList(),
    val horaRecogida: String? = null,
    val promociones: List<PedidoPromocionRequest> = emptyList()
)

@Serializable
data class PedidoProductoDto(
    val productoId: Int,
    val nombreProducto: String,
    val cantidad: Int,
    val precioUnitario: Double,
    val tiempoPreparacion: TiempoPreparacion = TiempoPreparacion.INMEDIATO
)

/** Cuerpo de `POST /pedidos/{id}/llegue`: coordenadas del estudiante. */
@Serializable
data class LlegadaRequest(
    val latitud: Double,
    val longitud: Double
)

/** Llegada registrada por el servidor al validar la distancia a la cafetería. */
@Serializable
data class LlegadaDto(
    val latitud: Double,
    val longitud: Double,
    val distanciaMetros: Double,
    /** Instante UTC en ISO-8601 con sufijo `Z`. */
    val fecha: String? = null
)

@Serializable
data class PedidoPromocionDto(
    val promocionId: Int,
    val nombrePromocion: String,
    val cantidad: Int,
    val precioUnitario: Double,
    /** Componentes del combo multiplicados por la cantidad de combos del pedido. */
    val componentes: List<PedidoProductoDto> = emptyList()
)

@Serializable
data class PedidoDto(
    val id: Int,
    val usuarioId: Int,
    val nombreUsuario: String? = null,
    val estado: EstadoPedido,
    val total: Double,
    val horaRecogida: String? = null,
    val codigoQr: String? = null,
    /** Instante UTC en ISO-8601 con sufijo `Z` (ej. `2026-05-13T14:30:00Z`). */
    val creadoEn: String? = null,
    /** Instante UTC en ISO-8601 con sufijo `Z`. */
    val confirmadoEn: String? = null,
    /**
     * Fin de la ventana de confirmación calculado por el servidor con
     * CONFIRMACION_MINUTOS. Instante UTC con sufijo `Z`.
     */
    val confirmacionExpiraEn: String? = null,
    /** Límite de recogida calculado por el servidor. Instante UTC con sufijo `Z`. */
    val limiteRecogida: String? = null,
    /** Instante UTC en ISO-8601 con sufijo `Z`. */
    val entregadoEn: String? = null,
    val items: List<PedidoProductoDto> = emptyList(),
    /** Combos/promociones incluidos en el pedido. */
    val promociones: List<PedidoPromocionDto> = emptyList(),
    /** Llegada del estudiante a la cafetería (GPS validado por el servidor). */
    val llegada: LlegadaDto? = null,
    /** Mensajes de chat que el usuario que consulta aún no ha leído en este pedido. */
    val mensajesNoLeidos: Int = 0
)

@Serializable
data class CambiarEstadoRequest(
    val estado: EstadoPedido
)

@Serializable
data class ValidarQrRequest(
    val codigoQr: String
)

// ===================== RESEÑAS =====================

@Serializable
data class ResenaDto(
    val id: Int,
    val productoId: Int,
    val usuarioId: Int,
    val nombreUsuario: String? = null,
    val calificacion: Int,
    val comentario: String = "",
    val fecha: String? = null
)

@Serializable
data class CrearResenaRequest(
    val calificacion: Int,
    val comentario: String = ""
)

/** Resumen de reseñas de un producto, con contexto para el usuario autenticado. */
@Serializable
data class ResenasProductoDto(
    val productoId: Int,
    /** Promedio de calificaciones (0.0 si aún no hay reseñas). */
    val promedio: Double = 0.0,
    val total: Int = 0,
    val resenas: List<ResenaDto> = emptyList(),
    /** True si el usuario ya recibió (ENTREGADO) un pedido con este producto. */
    val puedeResenar: Boolean = false,
    /** Reseña previa del usuario en este producto (para editar). */
    val miResena: ResenaDto? = null
)

// ===================== MENSAJES (CHAT) =====================

@Serializable
data class MensajePedidoDto(
    val id: Int,
    val pedidoId: Int,
    val emisorId: Int,
    val nombreEmisor: String? = null,
    val texto: String,
    val fecha: String? = null
)

@Serializable
data class CrearMensajeRequest(
    val texto: String
)

// ===================== DISPOSITIVOS / PUSH =====================

@Serializable
data class RegistrarDispositivoRequest(
    val tokenFcm: String,
    val plataforma: String = "ANDROID"
)

// ===================== ASISTENTE IA =====================

@Serializable
data class ChatAsistenteTurno(
    /** "usuario" o "asistente" (el servidor lo traduce al rol del proveedor). */
    val rol: String,
    val contenido: String
)

@Serializable
data class ChatAsistenteRequest(
    val mensaje: String,
    /** Turnos previos; el servidor solo usa los últimos 6. */
    val historial: List<ChatAsistenteTurno> = emptyList(),
    val pedidoId: Int? = null
)

@Serializable
data class ChatAsistenteResponse(
    val respuesta: String,
    /** Productos validados contra la base de datos; nunca ids inexistentes o agotados. */
    val productosSugeridos: List<ProductoDto> = emptyList()
)

// ===================== RESUMEN DEL PANEL (EMPLEADO) =====================

/** Números del día para el panel web, calculados en America/Mexico_City. */
@Serializable
data class ResumenEmpleadoDto(
    /** Fecha local del resumen (yyyy-MM-dd). */
    val fecha: String,
    /** Conteo de pedidos creados hoy, por estado. */
    val porEstado: Map<String, Int> = emptyMap(),
    /** Suma de pedidos entregados hoy (pago en efectivo). */
    val totalEfectivo: Double = 0.0,
    /** Pedidos con entregadoEn de hoy. */
    val entregados: Int = 0,
    /** Pedidos creados hoy que quedaron sin recoger. */
    val noRecogidos: Int = 0,
    /** Promedio de minutos entre confirmación y entrega de los entregados hoy. */
    val promedioConfirmacionAEntregaMinutos: Double? = null,
    /** Instante UTC del cálculo. */
    val actualizadoEn: String? = null
)

// ===================== CONFIGURACIÓN =====================

/** Ubicación de la cafetería para mostrar la distancia antes de enviar la llegada. */
@Serializable
data class ConfigCafeteriaDto(
    val latitud: Double,
    val longitud: Double,
    val radioMetros: Double
)

// ===================== RESPUESTAS GENÉRICAS =====================

@Serializable
data class ApiError(
    val error: String,
    val codigo: String? = null
)

@Serializable
data class MensajeResponse(
    val mensaje: String
)
