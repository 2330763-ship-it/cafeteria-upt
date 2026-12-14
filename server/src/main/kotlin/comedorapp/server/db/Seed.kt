package comedorapp.server.db

import comedorapp.server.auth.PasswordService
import comedorapp.server.db.tables.*
import comedorapp.shared.EstadoPedido
import comedorapp.shared.ReputacionEstado
import comedorapp.shared.Rol
import comedorapp.shared.TiempoPreparacion
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.mindrot.jbcrypt.BCrypt
import org.slf4j.Logger
import java.math.BigDecimal

/**
 * Inserta datos de ejemplo si la base está vacía.
 * Los correos de las cuentas demo están documentados en README; las contraseñas
 * se configuran con `EMPLEADO_PASSWORD` y `ESTUDIANTE_PASSWORD` (ver docs).
 */
object SeedData {

    /** Correos de las cuentas demo; el seed no imprime ni documenta contraseñas. */
    private val correosEmpleados = listOf("empleado@upt.edu.mx", "admin@upt.edu.mx")
    private val correosEstudiantes = (1..5).map { "alumno$it@upt.edu.mx" }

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

            // --- Categorías (10) ---
            val catNombres = listOf(
                "Ensaladas y Fruta",
                "Sándwiches",
                "Tortas",
                "Pasta",
                "Varios",
                "Cocina Mexicana",
                "Plato Fuerte",
                "Tienda",
                "Bebidas",
                "Extras"
            )
            val catIds = catNombres.map { nombre ->
                CategoriasTable.insert { it[CategoriasTable.nombre] = nombre } get CategoriasTable.id
            }
            val ensaladas = catIds[0]
            val sandwiches = catIds[1]
            val tortas = catIds[2]
            val pasta = catIds[3]
            val varios = catIds[4]
            val cocinaMex = catIds[5]
            val platoFuerte = catIds[6]
            val tienda = catIds[7]
            val bebidas = catIds[8]
            val extras = catIds[9]

            // --- Productos (70) ---
            data class P(
                val cat: Int,
                val nombre: String,
                val desc: String,
                val precio: Double,
                val tiempo: TiempoPreparacion,
                val empaquetado: Boolean = false,
                val stock: Int = 50
            )

            val productos = listOf(
                // Ensaladas y Fruta
                P(ensaladas, "Vaso de fruta", "", 25.0, TiempoPreparacion.INMEDIATO),
                P(ensaladas, "Vaso de verdura", "", 20.0, TiempoPreparacion.INMEDIATO),
                P(ensaladas, "Ensalada de la casa", "", 40.0, TiempoPreparacion.INMEDIATO),
                P(ensaladas, "Ensalada de pollo", "", 45.0, TiempoPreparacion.INMEDIATO),
                P(ensaladas, "Ensalada de atún", "", 45.0, TiempoPreparacion.INMEDIATO),
                P(ensaladas, "Aguacate relleno de atún", "", 60.0, TiempoPreparacion.DE_5_A_15),
                // Sándwiches
                P(sandwiches, "Sándwich de jamón", "", 30.0, TiempoPreparacion.INMEDIATO),
                P(sandwiches, "Sándwich de pollo", "", 35.0, TiempoPreparacion.INMEDIATO),
                // Tortas
                P(tortas, "Torta de jamón", "", 30.0, TiempoPreparacion.INMEDIATO),
                P(tortas, "Torta de pollo", "", 35.0, TiempoPreparacion.INMEDIATO),
                P(tortas, "Torta de salchicha", "", 35.0, TiempoPreparacion.DE_5_A_15),
                P(tortas, "Torta de milanesa de pollo", "", 50.0, TiempoPreparacion.DE_5_A_15),
                P(tortas, "Torta del día", "El contenido depende del menú del día", 35.0, TiempoPreparacion.INMEDIATO),
                // Pasta
                P(pasta, "Bowl de pasta", "200 g de pasta con salsa blanca o roja y 60 g de proteína a elegir: carne molida, pollo o jamón", 60.0, TiempoPreparacion.DE_5_A_15),
                // Varios
                P(varios, "Huevos al gusto (1 ingrediente)", "", 45.0, TiempoPreparacion.DE_10_A_25),
                P(varios, "Huevos al gusto (2 ingredientes)", "", 50.0, TiempoPreparacion.DE_10_A_25),
                P(varios, "Burrito del día", "", 40.0, TiempoPreparacion.DE_10_A_25),
                P(varios, "Burrito de milanesa", "", 45.0, TiempoPreparacion.DE_10_A_25),
                P(varios, "Hot dog (1 pieza)", "", 25.0, TiempoPreparacion.DE_10_A_25),
                P(varios, "Hot dog (3 piezas)", "", 60.0, TiempoPreparacion.DE_10_A_25),
                P(varios, "Hamburguesa", "", 55.0, TiempoPreparacion.DE_10_A_25),
                // Cocina Mexicana
                P(cocinaMex, "Tacos dorados", "De pollo, servidos en vaso con salsa, queso, crema y lechuga", 40.0, TiempoPreparacion.DE_5_A_15),
                P(cocinaMex, "Enchiladas", "", 40.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Tulancingueñas", "", 40.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Tulancingueñas fritas", "", 40.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Morelianas", "Jamón, chorizo o pollo", 40.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Enmoladas", "", 40.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Sopes", "Pollo o chorizo", 35.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Sope de milanesa", "60 g", 45.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Molletes", "", 30.0, TiempoPreparacion.DE_5_A_15),
                P(cocinaMex, "Quesadillas", "", 30.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Quesadillas de masa preparadas", "3 piezas", 55.0, TiempoPreparacion.DE_5_A_15),
                P(cocinaMex, "Guajolote sencillo", "", 30.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Guajolote de pollo o chorizo", "", 35.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Sincronizada", "", 30.0, TiempoPreparacion.DE_10_A_25),
                P(cocinaMex, "Sincronizada de bistec", "", 45.0, TiempoPreparacion.DE_10_A_25),
                // Plato Fuerte
                P(platoFuerte, "Chilaquiles", "Con pollo, milanesa o asada, crema, queso, lechuga y cebolla", 45.0, TiempoPreparacion.DE_5_A_15),
                P(platoFuerte, "Enchiladas suizas", "Rellenas de pollo", 55.0, TiempoPreparacion.DE_10_A_25),
                P(platoFuerte, "Milanesa con chilaquiles o dobladas", "", 55.0, TiempoPreparacion.DE_10_A_25),
                P(platoFuerte, "Milanesa con dobladas suizas", "", 60.0, TiempoPreparacion.DE_10_A_25),
                P(platoFuerte, "Carne asada con chilaquiles o dobladas", "", 55.0, TiempoPreparacion.DE_10_A_25),
                P(platoFuerte, "Carne asada con dobladas suizas", "", 60.0, TiempoPreparacion.DE_10_A_25),
                // Tienda
                P(tienda, "Pan dulce", "", 10.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(tienda, "Pastes", "", 25.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(tienda, "Palomitas", "", 15.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(tienda, "Papas preparadas", "", 25.0, TiempoPreparacion.INMEDIATO),
                P(tienda, "Chicharrones preparados", "", 20.0, TiempoPreparacion.INMEDIATO),
                P(tienda, "Sopa Maruchan", "", 25.0, TiempoPreparacion.DE_5_A_15),
                P(tienda, "Helado", "", 30.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(tienda, "Paleta", "", 30.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(tienda, "Ensalada de manzana", "", 25.0, TiempoPreparacion.INMEDIATO),
                P(tienda, "Tapioca", "", 25.0, TiempoPreparacion.INMEDIATO),
                P(tienda, "Arroz con leche", "", 20.0, TiempoPreparacion.INMEDIATO),
                P(tienda, "Gelatina", "", 20.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(tienda, "Flan", "", 20.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(tienda, "Yogurt", "", 15.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                // Bebidas
                P(bebidas, "Yogurt bebible", "", 20.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(bebidas, "Licuado", "Plátano, chocolate o fresa", 30.0, TiempoPreparacion.DE_5_A_15),
                P(bebidas, "Botella de agua 500 ml", "", 10.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(bebidas, "Botella de agua 1 L", "", 15.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(bebidas, "Botella de agua 1.5 L", "", 20.0, TiempoPreparacion.INMEDIATO, empaquetado = true),
                P(bebidas, "Agua de sabor 1/2 L", "", 20.0, TiempoPreparacion.INMEDIATO),
                P(bebidas, "Jugo de naranja 1/2 L", "", 40.0, TiempoPreparacion.INMEDIATO),
                P(bebidas, "Jugo verde 1/2 L", "", 40.0, TiempoPreparacion.DE_5_A_15),
                P(bebidas, "Café americano (chico)", "", 15.0, TiempoPreparacion.INMEDIATO),
                P(bebidas, "Café americano (grande)", "", 20.0, TiempoPreparacion.INMEDIATO),
                P(bebidas, "Café de especialidad (chico)", "Capuchino, moka o vainilla", 20.0, TiempoPreparacion.INMEDIATO),
                P(bebidas, "Café de especialidad (grande)", "Capuchino, moka o vainilla", 25.0, TiempoPreparacion.INMEDIATO),
                // Extras
                P(extras, "Ingrediente extra", "Se agrega a cualquier platillo", 10.0, TiempoPreparacion.INMEDIATO),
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
                    it[tiempoPreparacion] = p.tiempo
                } get ProductosTable.id
            }

            // --- Promociones (2) ---
            val vigente = Clock.System.now().plus(30, DateTimeUnit.DAY, TimeZone.UTC)
                .toLocalDateTime(TimeZone.UTC)
            PromocionesTable.insert {
                it[titulo] = "Combo torta de jamón + agua 500 ml"
                it[descripcion] = "Torta de jamón con botella de agua 500 ml a precio especial"
                it[precioCombo] = BigDecimal.valueOf(35.0)
                it[vigenteHasta] = vigente
                it[activa] = true
            }
            PromocionesTable.insert {
                it[titulo] = "Combo hot dog x3 + agua de sabor"
                it[descripcion] = "Hot dog (3 piezas) con agua de sabor 1/2 L"
                it[precioCombo] = BigDecimal.valueOf(75.0)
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

            // Índices de referencia en la lista productos:
            // 0 = Vaso de fruta, 8 = Torta de jamón, 58 = Botella de agua 500 ml, 19 = Hot dog (3 piezas)
            val pedidoListo = crearPedido(alumnos[0], EstadoPedido.LISTO, listOf(8 to 1, 58 to 1), 15)
            val pedidoPrep = crearPedido(alumnos[1], EstadoPedido.EN_PREPARACION, listOf(0 to 1, 62 to 2), 10)
            crearPedido(alumnos[2], EstadoPedido.ENTREGADO, listOf(21 to 1), 60) // Tacos dorados

            // --- Reseñas (algunas) ---
            val resenas = listOf(
                Triple(alumnos[0], productoIds[8], 5 to "Muy buena torta, bien servida."),
                Triple(alumnos[1], productoIds[21], 4 to "Los tacos dorados están ricos."),
                Triple(alumnos[2], productoIds[64], 5 to "El café americano está perfecto para la mañana."),
                Triple(alumnos[3], productoIds[45], 3 to "Las palomitas estaban un poco frías.")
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

            backfillComponentesPromocionesEnTx(logger = null)
        }
    }

    /**
     * Paso idempotente al arrancar: si una promoción conocida no tiene
     * componentes, los crea buscando los productos por nombre. Si un producto
     * no existe, registra un aviso y continúa.
     */
    fun asegurarComponentesPromociones(logger: Logger? = null): Int = transaction {
        backfillComponentesPromocionesEnTx(logger)
    }

    private fun backfillComponentesPromocionesEnTx(logger: Logger?): Int {
        val demos = mapOf(
            "Combo torta de jamón + agua 500 ml" to listOf(
                "Torta de jamón" to 1,
                "Botella de agua 500 ml" to 1,
            ),
            "Combo hot dog x3 + agua de sabor" to listOf(
                "Hot dog (3 piezas)" to 1,
                "Agua de sabor 1/2 L" to 1,
            ),
        )
        var insertados = 0
        val promociones = PromocionesTable.selectAll().toList()
        for (promo in promociones) {
            val promoId = promo[PromocionesTable.id]
            val titulo = promo[PromocionesTable.titulo]
            val componentes = demos[titulo] ?: continue
            val yaTiene = PromocionProductosTable.selectAll()
                .where { PromocionProductosTable.promocionId eq promoId }
                .count() > 0
            if (yaTiene) continue

            for ((nombre, cantidad) in componentes) {
                val producto = ProductosTable.selectAll()
                    .where { ProductosTable.nombre eq nombre }
                    .singleOrNull()
                if (producto == null) {
                    logger?.warn(
                        "Promoción '$titulo': no se encontró el producto '$nombre'; se omite ese componente.",
                    )
                    continue
                }
                PromocionProductosTable.insert {
                    it[PromocionProductosTable.promocionId] = promoId
                    it[productoId] = producto[ProductosTable.id]
                    it[PromocionProductosTable.cantidad] = cantidad
                }
                insertados += 1
            }
        }
        return insertados
    }

    /**
     * Actualiza, de forma idempotente, el hash de las cuentas demo si se definieron
     * `EMPLEADO_PASSWORD` / `ESTUDIANTE_PASSWORD`. No imprime ni devuelve las
     * contraseñas; solo la cantidad de cuentas modificadas.
     */
    fun actualizarPasswordsDeDemo(
        empleadoPassword: String?,
        estudiantePassword: String?,
    ): Int = transaction {
        actualizarPasswords(correosEmpleados, empleadoPassword) +
            actualizarPasswords(correosEstudiantes, estudiantePassword)
    }

    private fun actualizarPasswords(correos: List<String>, password: String?): Int {
        if (password.isNullOrBlank() || password.length < 6) return 0
        var actualizadas = 0
        correos.forEach { correo ->
            val fila = UsuariosTable.selectAll()
                .where { UsuariosTable.correo eq correo }
                .singleOrNull() ?: return@forEach
            val hashActual = fila[UsuariosTable.passwordHash]
            if (PasswordService.verify(password, hashActual)) return@forEach
            UsuariosTable.update({ UsuariosTable.id eq fila[UsuariosTable.id] }) {
                it[UsuariosTable.passwordHash] = PasswordService.hash(password)
            }
            actualizadas += 1
        }
        return actualizadas
    }
}