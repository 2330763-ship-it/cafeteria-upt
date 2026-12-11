package comedorapp.server.db

import comedorapp.server.db.tables.*
import comedorapp.shared.EstadoPedido
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.Rol
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.mindrot.jbcrypt.BCrypt
import java.math.BigDecimal

/**
 * Inserta datos de ejemplo si la base está vacía.
 * Usuarios de prueba (documentados en README):
 * - empleado@upt.edu.mx / Empleado123!
 * - admin@upt.edu.mx    / Empleado123!
 * - alumno1@upt.edu.mx  / Alumno123! (y alumno2..alumno5)
 */
object SeedData {

    fun insertIfEmpty() {
        transaction {
            if (UsuariosTable.selectAll().count() > 0) return@transaction

            val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
            val hashEmpleado = BCrypt.hashpw("Empleado123!", BCrypt.gensalt())
            val hashAlumno = BCrypt.hashpw("Alumno123!", BCrypt.gensalt())

            // --- Empleados (2) ---
            val empleado1 = UsuariosTable.insert {
                it[nombre] = "María López"
                it[correo] = "empleado@upt.edu.mx"
                it[passwordHash] = hashEmpleado
                it[rol] = Rol.EMPLEADO
                it[reputacionEstado] = ReputacionEstado.NORMAL
                it[creadoEn] = now
            } get UsuariosTable.id

            UsuariosTable.insert {
                it[nombre] = "Carlos Ramírez"
                it[correo] = "admin@upt.edu.mx"
                it[passwordHash] = hashEmpleado
                it[rol] = Rol.EMPLEADO
                it[reputacionEstado] = ReputacionEstado.NORMAL
                it[creadoEn] = now
            }

            // --- Estudiantes (5) ---
            val alumnos = listOf(
                "Ana García" to "alumno1@upt.edu.mx",
                "Luis Hernández" to "alumno2@upt.edu.mx",
                "Sofía Martínez" to "alumno3@upt.edu.mx",
                "Diego Torres" to "alumno4@upt.edu.mx",
                "Valeria Ruiz" to "alumno5@upt.edu.mx"
            ).map { (nombre, correo) ->
                UsuariosTable.insert {
                    it[UsuariosTable.nombre] = nombre
                    it[UsuariosTable.correo] = correo
                    it[passwordHash] = hashAlumno
                    it[rol] = Rol.ESTUDIANTE
                    it[reputacionEstado] = ReputacionEstado.NORMAL
                    it[creadoEn] = now
                } get UsuariosTable.id
            }

            // --- Categorías (6) ---
            val catNombres = listOf("Desayunos", "Comidas", "Bebidas", "Snacks", "Postres", "Ensaladas")
            val catIds = catNombres.map { nombre ->
                CategoriasTable.insert { it[CategoriasTable.nombre] = nombre } get CategoriasTable.id
            }
            val desayunos = catIds[0]
            val comidas = catIds[1]
            val bebidas = catIds[2]
            val snacks = catIds[3]
            val postres = catIds[4]
            val ensaladas = catIds[5]

            // --- Productos (25) ---
            data class P(
                val cat: Int, val nombre: String, val desc: String, val precio: Double,
                val empaquetado: Boolean = false, val stock: Int = 20
            )
            val productos = listOf(
                P(desayunos, "Molletes", "2 molletes con frijoles, queso y pico de gallo", 35.0),
                P(desayunos, "Chilaquiles verdes", "Chilaquiles con crema, queso y cebolla", 45.0),
                P(desayunos, "Huevos al gusto", "Huevos revueltos o estrellados con frijoles", 40.0),
                P(desayunos, "Hot cakes", "3 hot cakes con miel y fruta", 38.0),
                P(comidas, "Torta de milanesa", "Torta con milanesa, aguacate, jitomate y jalapeño", 50.0, empaquetado = true),
                P(comidas, "Burrito de pollo", "Burrito grande de pollo con arroz y frijoles", 48.0, empaquetado = true),
                P(comidas, "Enchiladas rojas", "3 enchiladas rojas con pollo y crema", 55.0),
                P(comidas, "Hamburguesa sencilla", "Hamburguesa con queso, lechuga y jitomate", 52.0),
                P(comidas, "Quesadillas (3 pzas)", "Quesadillas de queso con salsa", 30.0),
                P(bebidas, "Agua de horchata", "Vaso 500 ml", 18.0),
                P(bebidas, "Agua de jamaica", "Vaso 500 ml", 18.0),
                P(bebidas, "Café americano", "Café caliente 350 ml", 20.0),
                P(bebidas, "Licuado de plátano", "Licuado con leche 500 ml", 28.0),
                P(bebidas, "Botella de agua", "Agua natural 600 ml", 15.0, empaquetado = true),
                P(snacks, "Papas a la francesa", "Porción individual", 32.0),
                P(snacks, "Nachos con queso", "Nachos con queso amarillo", 35.0),
                P(snacks, "Sandwich de jamón", "Sandwich frío con jamón y queso", 28.0, empaquetado = true),
                P(snacks, "Galletas de avena", "Paquete con 4 galletas", 18.0, empaquetado = true),
                P(postres, "Gelatina", "Gelatina de sabor", 15.0, empaquetado = true),
                P(postres, "Pay de limón", "Rebanada de pay de limón", 25.0),
                P(postres, "Fruta de temporada", "Vaso con fruta picada", 22.0, empaquetado = true),
                P(ensaladas, "Ensalada César", "Lechuga, pollo, crutones y aderezo", 45.0),
                P(ensaladas, "Ensalada mixta", "Lechuga, jitomate, pepino y zanahoria", 35.0),
                P(ensaladas, "Ensalada de atún", "Atún, lechuga, elote y mayonesa", 42.0),
                P(comidas, "Tacos dorados (4 pzas)", "Tacos dorados de papa con crema y lechuga", 38.0)
            )

            val productoIds = productos.map { p ->
                ProductosTable.insert {
                    it[categoriaId] = p.cat
                    it[nombre] = p.nombre
                    it[descripcion] = p.desc
                    it[precio] = BigDecimal.valueOf(p.precio)
                    it[disponible] = true
                    it[empaquetado] = p.empaquetado
                    it[imagenUrl] = null
                    it[stock] = p.stock
                } get ProductosTable.id
            }

            // --- Promociones (3) ---
            val vigente = Clock.System.now().plus(30, DateTimeUnit.DAY, TimeZone.UTC)
                .toLocalDateTime(TimeZone.UTC)
            PromocionesTable.insert {
                it[titulo] = "Combo Desayuno"
                it[descripcion] = "Molletes + Café americano a precio especial"
                it[precioCombo] = BigDecimal.valueOf(48.0)
                it[vigenteHasta] = vigente
                it[activa] = true
            }
            PromocionesTable.insert {
                it[titulo] = "Combo Estudiante"
                it[descripcion] = "Torta de milanesa + Agua de horchata"
                it[precioCombo] = BigDecimal.valueOf(60.0)
                it[vigenteHasta] = vigente
                it[activa] = true
            }
            PromocionesTable.insert {
                it[titulo] = "Snack Feliz"
                it[descripcion] = "Nachos con queso + Agua de jamaica"
                it[precioCombo] = BigDecimal.valueOf(45.0)
                it[vigenteHasta] = vigente
                it[activa] = true
            }

            // --- Pedidos de ejemplo (3) ---
            fun crearPedido(
                alumnoId: Int,
                estado: EstadoPedido,
                items: List<Pair<Int, Int>>, // (index producto, cantidad)
                minutosAtras: Int
            ): Int {
                val creado = Clock.System.now().plus(-minutosAtras, DateTimeUnit.MINUTE, TimeZone.UTC)
                    .toLocalDateTime(TimeZone.UTC)
                val limite = Clock.System.now().plus((30 - minutosAtras).coerceAtLeast(5), DateTimeUnit.MINUTE, TimeZone.UTC)
                    .toLocalDateTime(TimeZone.UTC)
                var total = BigDecimal.ZERO
                items.forEach { (idx, cant) ->
                    total = total + BigDecimal.valueOf(productos[idx].precio).multiply(BigDecimal.valueOf(cant.toLong()))
                }
                val pedidoId = PedidosTable.insert {
                    it[usuarioId] = alumnoId
                    it[PedidosTable.estado] = estado
                    it[PedidosTable.total] = total
                    it[codigoQr] = "QR-SEED-${System.nanoTime()}-${alumnoId}"
                    it[creadoEn] = creado
                    it[confirmadoEn] = if (estado != EstadoPedido.PENDIENTE_CONFIRMACION) creado else null
                    it[limiteRecogida] = if (estado == EstadoPedido.LISTO) limite else null
                } get PedidosTable.id

                items.forEach { (idx, cant) ->
                    PedidoProductosTable.insert {
                        it[PedidoProductosTable.pedidoId] = pedidoId
                        it[PedidoProductosTable.productoId] = productoIds[idx]
                        it[cantidad] = cant
                        it[precio] = BigDecimal.valueOf(productos[idx].precio)
                    }
                }
                return pedidoId
            }

            val pedidoListo = crearPedido(alumnos[0], EstadoPedido.LISTO, listOf(0 to 1, 11 to 1), 15)
            val pedidoPrep = crearPedido(alumnos[1], EstadoPedido.EN_PREPARACION, listOf(4 to 1, 9 to 2), 10)
            crearPedido(alumnos[2], EstadoPedido.ENTREGADO, listOf(6 to 1), 60)

            // --- Reseñas (algunas) ---
            val resenas = listOf(
                Triple(alumnos[0], productoIds[0], 5 to "Muy buenos molletes, bien servidos."),
                Triple(alumnos[1], productoIds[4], 4 to "La torta está rica, pero tardó un poco."),
                Triple(alumnos[2], productoIds[11], 5 to "Café perfecto para la mañana."),
                Triple(alumnos[3], productoIds[15], 3 to "Las papas estaban un poco frías.")
            )
            resenas.forEach { (alumnoId, prodId, califComent) ->
                ResenasTable.insert {
                    it[productoId] = prodId
                    it[usuarioId] = alumnoId
                    it[calificacion] = califComent.first
                    it[comentario] = califComent.second
                    it[fecha] = now
                }
            }

            // --- Mensaje de ejemplo en pedido ---
            MensajesPedidoTable.insert {
                it[pedidoId] = pedidoPrep
                it[emisorId] = alumnos[1]
                it[texto] = "Hola, ¿mi pedido tardará mucho?"
                it[fecha] = now
            }
            MensajesPedidoTable.insert {
                it[pedidoId] = pedidoPrep
                it[emisorId] = empleado1
                it[texto] = "En 5 minutos está listo."
                it[fecha] = now
            }
        }
    }
}
