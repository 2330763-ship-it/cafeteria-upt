// Vista Pedidos (marco). En la Parte B se llena el tablero en tiempo real.
import { mostrarVacio } from '../ui.js';

export function render(contenedor) {
  mostrarVacio(
    contenedor,
    'Tablero de pedidos',
    'Aquí verás los pedidos pendientes, en preparación y listos, con sus acciones y chat. Se habilita en la Parte B.',
  );
}
