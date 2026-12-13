// Vista Promociones (marco). En la Parte C se agrega el CRUD de promociones.
import { mostrarVacio } from '../ui.js';

export function render(contenedor) {
  mostrarVacio(
    contenedor,
    'Promociones y combos',
    'Aquí podrás crear, editar, activar y eliminar promociones. Se habilita en la Parte C.',
  );
}
