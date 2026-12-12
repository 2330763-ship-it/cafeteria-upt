package comedorapp.server

import comedorapp.server.db.DatabaseFactory
import comedorapp.server.db.SeedData
import comedorapp.server.db.tables.*
import comedorapp.shared.Rol
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SchemaSeedTest {

    private fun testDb(name: String): Database {
        // H2 en memoria en modo compatible con MySQL para pruebas básicas.
        return Database.connect(
            url = "jdbc:h2:mem:$name;MODE=MYSQL;DB_CLOSE_DELAY=-1;",
            driver = "org.h2.Driver",
            user = "sa",
            password = ""
        )
    }

    @Test
    fun `crea esquema y carga seed correctamente`() {
        val db = testDb("comedor_test_schema")
        DatabaseFactory.initWithDatabase(db)
        SeedData.insertIfEmpty()

        transaction {
            val usuarios = UsuariosTable.selectAll().count()
            val empleados = UsuariosTable.selectAll().where { UsuariosTable.rol eq Rol.EMPLEADO }.count()
            val alumnos = UsuariosTable.selectAll().where { UsuariosTable.rol eq Rol.ESTUDIANTE }.count()
            val categorias = CategoriasTable.selectAll().count()
            val productos = ProductosTable.selectAll().count()
            val promociones = PromocionesTable.selectAll().count()
            val pedidos = PedidosTable.selectAll().count()
            val resenas = ResenasTable.selectAll().count()
            val mensajes = MensajesPedidoTable.selectAll().count()

            assertEquals(7, usuarios, "Debe haber 2 empleados + 5 estudiantes")
            assertEquals(2, empleados)
            assertEquals(5, alumnos)
            assertEquals(10, categorias)
            assertEquals(69, productos)
            assertEquals(2, promociones)
            assertTrue(pedidos >= 3, "Debe haber pedidos de ejemplo")
            assertTrue(resenas >= 4, "Debe haber reseñas de ejemplo")
            assertTrue(mensajes >= 2, "Debe haber mensajes de ejemplo")
        }
    }

    @Test
    fun `seed es idempotente`() {
        val db = testDb("comedor_test_idempotent")
        DatabaseFactory.initWithDatabase(db)
        SeedData.insertIfEmpty()
        SeedData.insertIfEmpty() // segunda vez no debe duplicar

        transaction {
            assertEquals(7, UsuariosTable.selectAll().count())
            assertEquals(69, ProductosTable.selectAll().count())
        }
    }
}
