package comedorapp.server.services

import comedorapp.server.auth.ApiException
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.tables.IncumplimientosTable
import comedorapp.server.db.tables.UsuariosTable
import comedorapp.shared.ReputacionEstado
import io.ktor.http.*
import kotlinx.datetime.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq

class ReputacionService {

    /**
     * Registra un incumplimiento (pedido no recogido) y actualiza la reputación.
     * Regla:
     *  - 1er incumplimiento (ventana 30 días): ADVERTIDO
     *  - 2.º: RESTRINGIDO por 7 días
     *  - 3.º o más: SOLO_PRESENCIAL
     * Recuperación: al no haber incumplimientos en los últimos 30 días, vuelve a NORMAL.
     */
    suspend fun registrarIncumplimiento(usuarioId: Int, pedidoId: Int, ahora: LocalDateTime): ReputacionEstado = dbQuery {
        IncumplimientosTable.insert {
            it[IncumplimientosTable.usuarioId] = usuarioId
            it[IncumplimientosTable.pedidoId] = pedidoId
            it[IncumplimientosTable.fecha] = ahora
        }
        recomputarReputacionTx(usuarioId, ahora)
    }

    /**
     * Recalcula y persiste la reputación con base en incumplimientos de los últimos 30 días.
     * Se usa también para recuperación (p. ej. al crear pedido o en jobs).
     */
    suspend fun recomputarReputacion(usuarioId: Int, ahora: LocalDateTime): ReputacionEstado = dbQuery {
        recomputarReputacionTx(usuarioId, ahora)
    }

    /** Valida que el estudiante pueda crear pedidos anticipados. Lanza ApiException si no. */
    suspend fun asegurarPuedePedir(usuarioId: Int, ahora: LocalDateTime) {
        val estado = recomputarReputacion(usuarioId, ahora) // aplica recuperación si aplica
        when (estado) {
            ReputacionEstado.SOLO_PRESENCIAL -> throw ApiException(
                HttpStatusCode.Forbidden,
                "Tu cuenta está en modo SOLO_PRESENCIAL por incumplimientos. Solo puedes comprar de forma presencial.",
                "REPUTACION_SOLO_PRESENCIAL"
            )
            ReputacionEstado.RESTRINGIDO -> {
                val row = dbQuery {
                    UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()
                }
                val hasta = row?.get(UsuariosTable.restringidoHasta)
                if (hasta != null && hasta > ahora) {
                    throw ApiException(
                        HttpStatusCode.Forbidden,
                        "Tienes una restricción temporal por incumplimientos hasta $hasta. Solo puedes comprar de forma presencial hasta esa fecha.",
                        "REPUTACION_RESTRINGIDA"
                    )
                }
                // Si la restricción ya venció, recomputar la deja en ADVERTIDO/NORMAL según ventana.
            }
            ReputacionEstado.ADVERTIDO, ReputacionEstado.NORMAL -> Unit
        }
    }

    private fun recomputarReputacionTx(usuarioId: Int, ahora: LocalDateTime): ReputacionEstado {
        val hace30Dias = ahora.toInstantUtc().minus(30, DateTimeUnit.DAY, TimeZone.UTC).toLocalDateTimeUtc()
        val conteo = IncumplimientosTable.selectAll()
            .where { (IncumplimientosTable.usuarioId eq usuarioId) and (IncumplimientosTable.fecha greaterEq hace30Dias) }
            .count()

        val actual = UsuariosTable.selectAll().where { UsuariosTable.id eq usuarioId }.singleOrNull()
        val estadoActual = actual?.get(UsuariosTable.reputacionEstado)
        val restringidoActual = actual?.get(UsuariosTable.restringidoHasta)

        val (nuevoEstado, restringidoHasta) = when {
            conteo <= 0L -> ReputacionEstado.NORMAL to null
            conteo == 1L -> ReputacionEstado.ADVERTIDO to null
            conteo == 2L -> {
                val hasta = if (estadoActual == ReputacionEstado.RESTRINGIDO && restringidoActual != null) {
                    restringidoActual
                } else {
                    ahora.toInstantUtc().plus(7, DateTimeUnit.DAY, TimeZone.UTC).toLocalDateTimeUtc()
                }
                // Si la restricción de 7 días ya venció, el usuario cumplió la sanción:
                // queda advertido pero puede pedir; un nuevo incumplimiento lo llevará a SOLO_PRESENCIAL.
                if (hasta <= ahora) {
                    ReputacionEstado.ADVERTIDO to hasta
                } else {
                    ReputacionEstado.RESTRINGIDO to hasta
                }
            }
            else -> ReputacionEstado.SOLO_PRESENCIAL to null
        }

        UsuariosTable.update({ UsuariosTable.id eq usuarioId }) {
            it[reputacionEstado] = nuevoEstado
            it[UsuariosTable.restringidoHasta] = restringidoHasta
        }
        return nuevoEstado
    }
}

/** Helpers de conversión UTC (el proyecto almacena tiempos en UTC). */
fun LocalDateTime.toInstantUtc(): Instant = this.toInstant(TimeZone.UTC)
fun Instant.toLocalDateTimeUtc(): LocalDateTime = this.toLocalDateTime(TimeZone.UTC)
fun ahoraUtc(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.UTC)
