package comedorapp.server

import ch.qos.logback.classic.Logger as LogbackLogger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import comedorapp.server.push.FcmNoConfigurado
import comedorapp.server.push.FcmService
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test
import org.slf4j.LoggerFactory
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FcmServiceTest {

    private fun clavePem(): String {
        val par = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val cuerpo = Base64.getMimeEncoder(64, "\n".toByteArray())
            .encodeToString(par.private.encoded)
        return "-----BEGIN PRIVATE KEY-----\n$cuerpo\n-----END PRIVATE KEY-----\n"
    }

    private fun jsonCuenta(
        projectId: String = "comedorapp-test",
        pem: String = clavePem(),
    ): String = buildJsonObject {
        put("type", "service_account")
        put("project_id", projectId)
        put("client_email", "push@comedorapp-test.iam.gserviceaccount.com")
        put("private_key", pem)
    }.toString()

    private class CapturaLog {
        val logger: LogbackLogger = LoggerFactory.getLogger(FcmServiceTest::class.java) as LogbackLogger
        private val appender = ListAppender<ILoggingEvent>().apply { start() }

        init {
            logger.addAppender(appender)
        }

        fun mensajes(): List<String> = appender.list.map { it.formattedMessage }

        fun cerrar() {
            logger.detachAppender(appender)
        }
    }

    private fun conLog(bloque: (org.slf4j.Logger, CapturaLog) -> Unit) {
        val captura = CapturaLog()
        try {
            bloque(captura.logger, captura)
        } finally {
            captura.cerrar()
        }
    }

    @Test
    fun `acepta contenido JSON directo`() = conLog { logger, captura ->
        val cliente = FcmService.crear(jsonCuenta(), logger)
        assertTrue(cliente.disponible)
        assertTrue(captura.mensajes().any { it.contains("FCM configurado (formato: json, proyecto: comedorapp-test)") })
    }

    @Test
    fun `acepta JSON envuelto en comillas externas`() = conLog { logger, captura ->
        val envuelto = JsonPrimitive(jsonCuenta()).toString()
        val cliente = FcmService.crear(envuelto, logger)
        assertTrue(cliente.disponible)
        assertTrue(captura.mensajes().any { it.contains("formato: json-entre-comillas") })
    }

    @Test
    fun `acepta saltos de linea escapados dentro de private_key`() = conLog { logger, captura ->
        val pemDoblementeEscapado = clavePem().replace("\n", "\\n")
        val conEscapes = jsonCuenta(pem = pemDoblementeEscapado)
        // La variable contiene la secuencia literal \\n dentro del string JSON.
        assertTrue(conEscapes.contains("\\\\n"))

        val cliente = FcmService.crear(conEscapes, logger)
        assertTrue(cliente.disponible)
        assertTrue(captura.mensajes().any { it.contains("formato: json") })

        val estandar = jsonCuenta()
        assertTrue(estandar.contains("\\n"))
        assertTrue(FcmService.crear(estandar, logger).disponible)
    }

    @Test
    fun `acepta ruta a un archivo existente`() = conLog { logger, captura ->
        val archivo = Files.createTempFile("fcm-cuenta-", ".json").toFile()
        try {
            archivo.writeText(jsonCuenta(), StandardCharsets.UTF_8)
            val cliente = FcmService.crear(archivo.absolutePath, logger)
            assertTrue(cliente.disponible)
            assertTrue(captura.mensajes().any { it.contains("formato: archivo") })
        } finally {
            archivo.delete()
        }
    }

    @Test
    fun `acepta contenido Base64 en una sola linea`() = conLog { logger, captura ->
        val base64 = Base64.getEncoder().encodeToString(jsonCuenta().toByteArray(StandardCharsets.UTF_8))
        val cliente = FcmService.crear(base64, logger)
        assertTrue(cliente.disponible)
        assertTrue(captura.mensajes().any { it.contains("formato: base64") })
        assertTrue(captura.mensajes().none { it.contains(base64) })
    }

    @Test
    fun `valor recortado sin llave inicial explica el problema y recomienda Base64`() = conLog { logger, captura ->
        val truncado = jsonCuenta().removePrefix("{")
        assertTrue(truncado.startsWith("\"type\""))

        val cliente = FcmService.crear(truncado, logger)
        assertFalse(cliente.disponible)
        assertIs<FcmNoConfigurado>(cliente)

        val mensaje = captura.mensajes().single { it.startsWith("FCM deshabilitado") }
        assertTrue(mensaje.contains("recortado"))
        assertTrue(mensaje.contains("Base64"))
        assertFalse(mensaje.contains("PRIVATE KEY"))
    }

    @Test
    fun `valor vacio o ausente queda deshabilitado`() = conLog { logger, captura ->
        listOf(null, "", "   ").forEach { valor ->
            val cliente = FcmService.crear(valor, logger)
            assertFalse(cliente.disponible)
            assertIs<FcmNoConfigurado>(cliente)
        }
        assertTrue(captura.mensajes().all { it.contains("no está definido o está vacío") })
    }

    @Test
    fun `valida campos obligatorios sin imprimir valores de la llave`() = conLog { logger, captura ->
        val sinCampos = buildJsonObject {
            put("type", "service_account")
            put("private_key", clavePem())
        }.toString()
        val cliente = FcmService.crear(sinCampos, logger)
        assertFalse(cliente.disponible)

        val mensaje = captura.mensajes().single { it.startsWith("FCM deshabilitado") }
        assertTrue(mensaje.contains("project_id"))
        assertTrue(mensaje.contains("client_email"))
        assertTrue(captura.mensajes().none { it.contains("BEGIN PRIVATE KEY") })
    }

    @Test
    fun `registra una sola linea al configurar`() = conLog { logger, captura ->
        FcmService.crear(jsonCuenta(projectId = "proyecto-ok"), logger)
        val linea = captura.mensajes().single {
            it.startsWith("FCM configurado")
        }
        assertEquals("FCM configurado (formato: json, proyecto: proyecto-ok).", linea)
    }
}
