package comedorapp.server.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import comedorapp.server.db.tables.*
import kotlinx.coroutines.Dispatchers
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.sql.transactions.transaction

/** Configuración de conexión a MySQL leída desde variables de entorno. */
data class DbConfig(
    val host: String,
    val port: Int,
    val database: String,
    val user: String,
    val password: String,
    val driver: String = "com.mysql.cj.jdbc.Driver",
    val jdbcUrl: String = "jdbc:mysql://$host:$port/$database?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci"
)

object DatabaseFactory {

    @Volatile
    private var database: Database? = null

    /** Lee la configuración desde variables de entorno (Railway o local). */
    fun dbConfigFromEnv(): DbConfig {
        return DbConfig(
            host = System.getenv("MYSQLHOST") ?: "localhost",
            port = System.getenv("MYSQLPORT")?.toIntOrNull() ?: 3306,
            database = System.getenv("MYSQLDATABASE") ?: "comedorapp",
            user = System.getenv("MYSQLUSER") ?: "root",
            password = System.getenv("MYSQLPASSWORD") ?: ""
        )
    }

    /** Inicializa HikariCP + Exposed y crea tablas. */
    fun init(config: DbConfig): Database {
        val hikari = hikari(config)
        val db = Database.connect(hikari)
        database = db
        createSchema()
        return db
    }

    /** Inicializa contra una base de datos ya provista (útil para pruebas con H2). */
    fun initWithDatabase(db: Database) {
        // Se usa la base recibida explícitamente para no depender de la "última
        // base conectada" que Exposed usa como predeterminada entre pruebas.
        database = db
        transaction(db) { crearEsquema() }
    }

    private fun hikari(config: DbConfig): HikariDataSource {
        val hikariConfig = HikariConfig().apply {
            driverClassName = config.driver
            jdbcUrl = config.jdbcUrl
            username = config.user
            password = config.password
            maximumPoolSize = 10
            isAutoCommit = false
            transactionIsolation = "TRANSACTION_REPEATABLE_READ"
            validate()
        }
        return HikariDataSource(hikariConfig)
    }

    /** Crea todas las tablas si no existen. */
    fun createSchema() {
        transaction { crearEsquema() }
    }

    private fun crearEsquema() {
        SchemaUtils.create(
            UsuariosTable,
            DispositivosTable,
            CategoriasTable,
            ProductosTable,
            PromocionesTable,
            PromocionProductosTable,
            PedidosTable,
            PedidoProductosTable,
            PedidoPromocionesTable,
            NotificacionesEnviadasTable,
            LlegadasTable,
            IncumplimientosTable,
            ResenasTable,
            MensajesPedidoTable,
            MensajesLeidosTable
        )
    }

    /**
     * Solo para desarrollo: elimina todas las tablas del esquema y las vuelve a crear.
     * Respeta el orden para evitar errores de llaves foráneas.
     */
    fun resetSchema() {
        transaction {
            // Orden de borrado: primero tablas dependientes (hijas), luego padres.
            SchemaUtils.drop(
                MensajesLeidosTable,
                MensajesPedidoTable,
                ResenasTable,
                IncumplimientosTable,
                LlegadasTable,
                NotificacionesEnviadasTable,
                PedidoPromocionesTable,
                PedidoProductosTable,
                PromocionProductosTable,
                PedidosTable,
                DispositivosTable,
                PromocionesTable,
                ProductosTable,
                CategoriasTable,
                UsuariosTable
            )
            SchemaUtils.create(
                UsuariosTable,
                DispositivosTable,
                CategoriasTable,
                ProductosTable,
                PromocionesTable,
                PedidosTable,
                PedidoProductosTable,
                NotificacionesEnviadasTable,
                LlegadasTable,
                IncumplimientosTable,
                ResenasTable,
                MensajesPedidoTable,
                MensajesLeidosTable,
                PedidoPromocionesTable,
                PromocionProductosTable
            )
        }
    }

    /** Helper para ejecutar consultas DB en contexto IO. */
    suspend fun <T> dbQuery(block: suspend () -> T): T =
        newSuspendedTransaction(Dispatchers.IO, database) { block() }
}
