package comedorapp.server.jobs

import comedorapp.server.services.PedidoService
import io.ktor.server.application.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("PedidosJobs")

/**
 * Lanza jobs periódicos:
 * - Cancela pedidos PENDIENTE_CONFIRMACION que no se confirmaron en el tiempo límite.
 * - Avisa al estudiante cuando faltan pocos minutos para el límite de recogida.
 * - Marca pedidos LISTO como NO_RECOGIDO cuando se venció el límite de recogida.
 */
fun Application.launchPedidosJobs(pedidoService: PedidoService, intervaloSegundos: Long = 30) {
    launch {
        log.info("Jobs de pedidos iniciados (intervalo=${intervaloSegundos}s)")
        while (isActive) {
            try {
                val cancelados = pedidoService.cancelarPendientesExpirados()
                val recordatorios = pedidoService.enviarRecordatoriosRecogida()
                val noRecogidos = pedidoService.marcarNoRecogidosExpirados()
                if (cancelados > 0 || recordatorios > 0 || noRecogidos > 0) {
                    log.info(
                        "Jobs pedidos: cancelados_por_expiracion=$cancelados, " +
                            "recordatorios_recogida=$recordatorios, no_recogidos=$noRecogidos",
                    )
                }
            } catch (e: Exception) {
                log.error("Error en job de pedidos: ${e.message}", e)
            }
            delay(intervaloSegundos * 1000)
        }
    }
}
