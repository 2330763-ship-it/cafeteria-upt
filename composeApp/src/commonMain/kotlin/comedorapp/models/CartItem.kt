package comedorapp.models

import comedorapp.shared.ProductoDto
import comedorapp.shared.PromocionDto
import comedorapp.shared.TiempoPreparacion

/** Línea del carrito: un producto individual o un combo/promoción. */
data class CartItem(
    val producto: ProductoDto? = null,
    val cantidad: Int,
    val promocion: PromocionDto? = null,
) {
    val esPromocion: Boolean get() = promocion != null
    val clave: String get() = if (promocion != null) "promo-${promocion.id}" else "prod-${producto!!.id}"
    val nombre: String get() = promocion?.titulo ?: producto?.nombre.orEmpty()
    val precioUnitario: Double get() = promocion?.precioCombo ?: producto?.precio ?: 0.0
    val subtotal: Double get() = precioUnitario * cantidad
    val tiempoPreparacion: TiempoPreparacion?
        get() = if (promocion != null) {
            promocion.componentes.map { it.tiempoPreparacion }.maxTiempo()
        } else {
            producto?.tiempoPreparacion
        }
}
