// Vista Resumen (marco). En la Parte C se muestran los números del día.
import { mostrarVacio } from '../ui.js';

export function render(contenedor) {
  mostrarVacio(
    contenedor,
    'Resumen del día',
    'Aquí verás pedidos por estado, efectivo entregado, no recogidos y el tiempo promedio de entrega. Se habilita en la Parte C.',
  );
}
