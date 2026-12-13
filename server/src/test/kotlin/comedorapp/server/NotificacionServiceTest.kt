package comedorapp.server

import comedorapp.server.config.AppConfig
import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.DatabaseFactory.dbQuery
import comedorapp.server.db.SeedData
import comedorapp.server.db.tables.DispositivosTable
import comedorapp.server.db.tables.NotificacionesEnviadasTable
import comedorapp.server.db.tables.UsuariosTable
import comedorapp.server.push.FcmClient
import comedorapp.server.push.FcmNoConfigurado
import comedorapp.server.push.FcmService
import comedorapp.server.push.NotificacionService
import comedorapp.server.push.ResultadoEnvioFcm
import comedorapp.server.push.SinNotificaciones
import comedorapp.server.push.TipoNotificacion
import comedorapp.server.services.PedidoService
import comedorapp.server.services.ReputacionService
import comedorapp.shared.CrearPedidoRequest
import comedorapp.shared.PedidoDto
import comedorapp.shared.PedidoItemRequest
import comedorapp.shared.ReputacionEstado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.slf4j.LoggerFactory
import java.util.UUID
import kotlin.test.*

class NotificacionServiceTest {

    private data class Envio(
        val token: String,
        val titulo: String,
        val cuerpo: String,
        val datos: Map<String, String>,
    )

    private class FakeFcm(
        private val resultado: (String) -> ResultadoEnvioFcm = { ResultadoEnvioFcm.Enviado },
    ) : FcmClient {
        override val disponible: Boolean = true
        val envios = mutableListOf<Envio>()

        override suspend fun enviar(
            token: String,
            titulo: String,
            cuerpo: String,
            datos: Map<String, String>,
        ): ResultadoEnvioFcm {
            envios += Envio(token, titulo, cuerpo, datos)
            return resultado(token)
        }
    }

    private data class Contexto(
        val alumnoId: Int,
        val empleadoId: Int,
        val pedidos: PedidoService,
        val servicio: NotificacionService,
        val fake: FakeFcm,
    )

    private fun config() = AppConfig(
        jwtSecret = "test-secret-very-long-for-jwt-1234567890",
        jwtIssuer = "comedorapp-test",
        jwtAudience = "comedorapp-app",
        jwtRealm = "comedorapp",
        confirmacionMinutos = 5,
        limiteRecogidaMinutos = 30,
    )

    private fun setupDb() {
        val name = "test_${UUID.randomUUID().toString().replace("-", "")}"
        val db = Database.connect(
            url = "jdbc:h2:mem:$name;MODE=MYSQL;DB_CLOSE_DELAY=-1;",
            driver = "org.h2.Driver",
            user = "sa",
            password = "",
        )
        DatabaseFactory.initWithDatabase(db)
        SeedData.insertIfEmpty()
    }

    private fun contextoCon(fcm: FcmClient): Contexto {
        setupDb()
        return runBlocking {
            val alumnoId = usuarioId("alumno1@upt.edu.mx")
            val empleadoId = usuarioId("empleado@upt.edu.mx")
            registrarToken(alumnoId, TOKEN_ALUMNO)
            registrarToken(empleadoId, TOKEN_EMPLEADO)

            val pedidos = PedidoService(config(), ReputacionService(), SinNotificaciones)
            val servicio = NotificacionService(
                fcm = fcm,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                confirmacionMinutos = 5,
            )
            val fake = fcm as? FakeFcm ?: FakeFcm()
            Contexto(alumnoId, empleadoId, pedidos, servicio, fake)
        }
    }

    private fun contexto(): Contexto = contextoCon(FakeFcm())

    private fun usuarioId(correo: String): Int = runBlocking {
        dbQuery {
            UsuariosTable.selectAll().where { UsuariosTable.correo eq correo }.single()[UsuariosTable.id]
        }
    }

    private fun registrarToken(usuarioId: Int, token: String) = runBlocking {
        dbQuery {
            DispositivosTable.insert {
                it[DispositivosTable.usuarioId] = usuarioId
                it[DispositivosTable.tokenFcm] = token
                it[DispositivosTable.plataforma] = "ANDROID"
            }
        }
    }

    private suspend fun crearPedido(ctx: Contexto): PedidoDto = ctx.pedidos.crearPedido(
        ctx.alumnoId,
        CrearPedidoRequest(items = listOf(PedidoItemRequest(productoId = 1, cantidad = 1))),
    )

    @Test
    fun `pedido creado notifica solo al estudiante y no se duplica`() = runBlocking {
        val ctx = contexto()
        val pedido = crearPedido(ctx)

        ctx.servicio.enviarPedidoCreado(pedido)
        ctx.servicio.enviarPedidoCreado(pedido)

        assertEquals(1, ctx.fake.envios.size)
        val envio = ctx.fake.envios.single()
        assertEquals(TOKEN_ALUMNO, envio.token)
        assertEquals("¿Vas por él?", envio.titulo)
        assertTrue(envio.cuerpo.contains("#${pedido.id}"))
        assertEquals(TipoNotificacion.PEDIDO_CREADO, envio.datos["tipo"])
        assertEquals(pedido.id.toString(), envio.datos["pedidoId"])
        assertEquals(pedido.estado.name, envio.datos["estado"])
    }

    @Test
    fun `pedido confirmado notifica a los empleados`() = runBlocking {
        val ctx = contexto()
        val pedido = crearPedido(ctx)

        ctx.servicio.enviarPedidoConfirmado(pedido)

        val envio = ctx.fake.envios.single()
        assertEquals(TOKEN_EMPLEADO, envio.token)
        assertEquals("Nuevo pedido #${pedido.id}", envio.titulo)
        assertTrue(envio.cuerpo.contains("Ana García"))
        assertEquals(TipoNotificacion.PEDIDO_CONFIRMADO, envio.datos["tipo"])
    }

    @Test
    fun `estudiante llego avisa a los empleados una sola vez`() = runBlocking {
        val ctx = contexto()
        val pedido = crearPedido(ctx)

        ctx.servicio.enviarEstudianteLlego(pedido)
        ctx.servicio.enviarEstudianteLlego(pedido)

        val envio = ctx.fake.envios.single()
        assertEquals(TOKEN_EMPLEADO, envio.token)
        assertEquals("Estudiante en la cafetería", envio.titulo)
        assertTrue(envio.cuerpo.contains("Ana García"))
        assertTrue(envio.cuerpo.contains("ya llegó por el pedido #${pedido.id}"))
        assertEquals(TipoNotificacion.ESTUDIANTE_LLEGO, envio.datos["tipo"])
        assertEquals(pedido.id.toString(), envio.datos["pedidoId"])
    }

    @Test
    fun `pedido listo y recordatorio avisan al estudiante`() = runBlocking {
        val ctx = contexto()
        val pedido = crearPedido(ctx)

        ctx.servicio.enviarPedidoListo(pedido)
        ctx.servicio.enviarRecordatorioRecogida(pedido)

        assertEquals(2, ctx.fake.envios.size)
        assertEquals("Tu pedido está listo", ctx.fake.envios[0].titulo)
        assertTrue(ctx.fake.envios[0].cuerpo.contains("QR"))
        assertEquals("Te quedan 5 min para recoger", ctx.fake.envios[1].titulo)
        assertTrue(ctx.fake.envios[1].cuerpo.contains("reputación"))
        assertTrue(ctx.fake.envios.all { it.token == TOKEN_ALUMNO })
    }

    @Test
    fun `no recogido y cancelado informan el efecto en la reputacion`() = runBlocking {
        val ctx = contexto()
        val pedidoNoRecogido = crearPedido(ctx)
        val pedidoCancelado = crearPedido(ctx)

        ctx.servicio.enviarPedidoNoRecogido(pedidoNoRecogido, ReputacionEstado.ADVERTIDO)
        ctx.servicio.enviarCanceladoSinConfirmar(pedidoCancelado, ReputacionEstado.RESTRINGIDO)

        val noRecogido = ctx.fake.envios.single { it.datos["tipo"] == TipoNotificacion.PEDIDO_NO_RECOGIDO }
        assertEquals("Pedido no recogido", noRecogido.titulo)
        assertTrue(noRecogido.cuerpo.contains("advertido"))
        assertEquals("ADVERTIDO", noRecogido.datos["reputacion"])

        val cancelado = ctx.fake.envios.single { it.datos["tipo"] == TipoNotificacion.PEDIDO_CANCELADO }
        assertEquals("Pedido cancelado", cancelado.titulo)
        assertTrue(cancelado.cuerpo.contains("5 minutos"))
        assertTrue(cancelado.cuerpo.contains("restringido"))
        assertEquals("RESTRINGIDO", cancelado.datos["reputacion"])
    }

    @Test
    fun `token invalido se elimina de dispositivos`() = runBlocking {
        val fake = FakeFcm { token ->
            if (token == TOKEN_ALUMNO) ResultadoEnvioFcm.TokenInvalido else ResultadoEnvioFcm.Enviado
        }
        val ctx = contextoCon(fake)
        val pedido = crearPedido(ctx)

        ctx.servicio.enviarPedidoCreado(pedido)

        val restantes = dbQuery {
            DispositivosTable.selectAll().where { DispositivosTable.tokenFcm eq TOKEN_ALUMNO }.count()
        }
        assertEquals(0, restantes)
    }

    @Test
    fun `cada tipo se registra una sola vez por pedido`() = runBlocking {
        val ctx = contexto()
        val pedido = crearPedido(ctx)

        ctx.servicio.enviarPedidoCreado(pedido)
        ctx.servicio.enviarPedidoCreado(pedido)
        ctx.servicio.enviarPedidoListo(pedido)
        ctx.servicio.enviarPedidoListo(pedido)

        val registros = dbQuery {
            NotificacionesEnviadasTable.selectAll()
                .where { NotificacionesEnviadasTable.pedidoId eq pedido.id }
                .count()
        }
        assertEquals(2, registros)
        assertEquals(2, ctx.fake.envios.size)
    }

    @Test
    fun `sin credenciales fcm queda deshabilitado y no lanza`() = runBlocking {
        val logger = LoggerFactory.getLogger(NotificacionServiceTest::class.java)
        val sinCredenciales = FcmService.crear(null, logger)
        assertFalse(sinCredenciales.disponible)
        assertIs<FcmNoConfigurado>(sinCredenciales)

        val ctx = contextoCon(sinCredenciales)
        val pedido = crearPedido(ctx)

        // No debe lanzar ni intentar enviar.
        ctx.servicio.enviarPedidoCreado(pedido)
        ctx.servicio.enviarPedidoConfirmado(pedido)
        ctx.servicio.enviarPrueba(ctx.alumnoId)
        assertTrue(ctx.fake.envios.isEmpty())
    }

    @Test
    fun `credencial invalida no detiene el arranque`() {
        val logger = LoggerFactory.getLogger(NotificacionServiceTest::class.java)
        val invalida = FcmService.crear("""{"project_id":"","client_email":"","private_key":""}""", logger)
        assertFalse(invalida.disponible)
    }

    @Test
    fun `prueba informa cuantos dispositivos recibieron`() = runBlocking {
        val ctx = contexto()
        val enviadas = ctx.servicio.enviarPrueba(ctx.alumnoId)
        assertEquals(1, enviadas)
        val envio = ctx.fake.envios.single()
        assertEquals(TOKEN_ALUMNO, envio.token)
        assertEquals(TipoNotificacion.PRUEBA, envio.datos["tipo"])
    }

    private companion object {
        const val TOKEN_ALUMNO = "token-alumno"
        const val TOKEN_EMPLEADO = "token-empleado"
    }
}
