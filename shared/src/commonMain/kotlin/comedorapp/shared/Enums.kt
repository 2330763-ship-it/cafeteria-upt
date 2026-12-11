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
