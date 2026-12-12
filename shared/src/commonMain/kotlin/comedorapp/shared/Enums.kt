package comedorapp.shared

import kotlinx.serialization.Serializable

/** Roles de usuario en el sistema. */
@Serializable
enum class Rol {
    ESTUDIANTE,
    EMPLEADO
}

/** Estados del ciclo de vida de un pedido. */
@Serializable
enum class EstadoPedido {
    PENDIENTE_CONFIRMACION,
    EN_PREPARACION,
    LISTO,
    ENTREGADO,
    NO_RECOGIDO,
    CANCELADO
}

/** Estado de reputación del estudiante por incumplimientos. */
@Serializable
enum class ReputacionEstado {
    NORMAL,
    ADVERTIDO,
    RESTRINGIDO,
    SOLO_PRESENCIAL
}

/** Tiempo estimado de preparación de un producto. */
@Serializable
enum class TiempoPreparacion(val minutosMin: Int, val minutosMax: Int) {
    INMEDIATO(0, 0),
    DE_5_A_15(5, 15),
    DE_10_A_25(10, 25);

    fun etiqueta(): String = when (this) {
        INMEDIATO -> "Inmediato"
        DE_5_A_15 -> "5-15 min"
        DE_10_A_25 -> "10-25 min"
    }
}
