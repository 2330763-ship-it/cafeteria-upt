// Vista Menú (marco). En la Parte C se agrega la administración de productos.
import { mostrarVacio } from '../ui.js';

export function render(contenedor) {
  mostrarVacio(
    contenedor,
    'Menú de la cafetería',
    'Aquí podrás buscar productos, cambiar disponibilidad, stock y precios, y editar el menú del día. Se habilita en la Parte C.',
  );
}
