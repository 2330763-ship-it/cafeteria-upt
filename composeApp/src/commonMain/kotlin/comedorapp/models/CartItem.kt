package comedorapp.models

import comedorapp.shared.ProductoDto

/** Un producto agregado al carrito con su cantidad. */
data class CartItem(
    val producto: ProductoDto,
    val cantidad: Int,
) {
    val subtotal: Double get() = producto.precio * cantidad
}
