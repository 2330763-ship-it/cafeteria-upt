package comedorapp.server.auth

import io.ktor.http.HttpStatusCode
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Límite de intentos fallidos de inicio de sesión.
 *
 * Se aplican ventanas de 60 segundos por correo y por IP: al superar el máximo
 * de fallos se responde `429 LOGIN_RATE_LIMIT` sin revelar si la cuenta existe.
 * No se registra la contraseña ni se distingue entre usuario inexistente y
 * contraseña incorrecta.
 */
class LoginRateLimiter(
    private val maxFallos: Int = 5,
    private val ventanaSegundos: Long = 60,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    private data class Ventana(var fallos: Int = 0, var inicio: Instant)

    private val ventanas = ConcurrentHashMap<String, Ventana>()

    /** Debe llamarse antes de intentar autenticar. */
    fun verificarPermitido(correo: String, ip: String) {
        val ahora = clock()
        synchronized(ventanas) {
            purgar(ahora)
            if (excedido(claveCorreo(correo), ahora) || excedido(claveIp(ip), ahora)) {
                throw ApiException(
                    HttpStatusCode.TooManyRequests,
                    "Demasiados intentos de inicio de sesión. Espera un minuto e inténtalo de nuevo.",
                    "LOGIN_RATE_LIMIT",
                )
            }
        }
    }

    /** Se llama solo cuando las credenciales fueron incorrectas. */
    fun registrarFallo(correo: String, ip: String) {
        val ahora = clock()
        synchronized(ventanas) {
            registrar(claveCorreo(correo), ahora)
            registrar(claveIp(ip), ahora)
        }
    }

    /** Un login correcto limpia el contador del correo (no el de la IP). */
    fun registrarExito(correo: String) {
        synchronized(ventanas) {
            ventanas.remove(claveCorreo(correo))
        }
    }

    private fun registrar(clave: String, ahora: Instant) {
        val actual = ventanas[clave]
        if (actual == null || vencida(actual, ahora)) {
            ventanas[clave] = Ventana(fallos = 1, inicio = ahora)
        } else {
            actual.fallos += 1
        }
    }

    private fun excedido(clave: String, ahora: Instant): Boolean {
        val ventana = ventanas[clave] ?: return false
        if (vencida(ventana, ahora)) {
            ventanas.remove(clave)
            return false
        }
        return ventana.fallos >= maxFallos
    }

    private fun purgar(ahora: Instant) {
        ventanas.entries.removeIf { vencida(it.value, ahora) }
    }

    private fun vencida(ventana: Ventana, ahora: Instant): Boolean =
        ahora.toEpochMilliseconds() - ventana.inicio.toEpochMilliseconds() >= ventanaSegundos * 1_000

    private fun claveCorreo(correo: String) = "correo:${correo.trim().lowercase()}"
    private fun claveIp(ip: String) = "ip:${ip.trim()}"
}
