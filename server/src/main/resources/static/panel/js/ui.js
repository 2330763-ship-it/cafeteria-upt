// Utilidades de UI: creación segura de nodos, avisos y formatos.
// Regla del panel: NUNCA insertar datos de usuarios como HTML crudo.

/** Crea un elemento con atributos e hijos (texto o nodos). */
export function h(tag, attrs = {}, ...children) {
  const el = document.createElement(tag);
  for (const [clave, valor] of Object.entries(attrs || {})) {
    if (valor === null || valor === undefined || valor === false) continue;
    if (clave === 'class') el.className = valor;
    else if (clave === 'dataset') Object.assign(el.dataset, valor);
    else if (clave === 'style' && typeof valor === 'object') Object.assign(el.style, valor);
    else if (clave.startsWith('on') && typeof valor === 'function') {
      el.addEventListener(clave.slice(2).toLowerCase(), valor);
    } else if (valor === true) el.setAttribute(clave, '');
    else el.setAttribute(clave, String(valor));
  }
  agregarHijos(el, children);
  return el;
}

function agregarHijos(el, children) {
  for (const hijo of children) {
    if (hijo === null || hijo === undefined || hijo === false) continue;
    if (Array.isArray(hijo)) agregarHijos(el, hijo);
    else if (hijo instanceof Node) el.appendChild(hijo);
    else el.appendChild(document.createTextNode(String(hijo)));
  }
}

export function vaciar(el) {
  while (el.firstChild) el.removeChild(el.firstChild);
}

/** Aviso flotante (toast). tipo: info | ok | error. */
export function toast(mensaje, tipo = 'info') {
  const contenedor = document.getElementById('toasts');
  if (!contenedor) return;
  const aviso = h('div', { class: `toast toast--${tipo}`, role: 'status' }, mensaje);
  contenedor.appendChild(aviso);
  window.setTimeout(() => {
    aviso.classList.add('toast--saliendo');
    window.setTimeout(() => aviso.remove(), 250);
  }, 4200);
}

export function mostrarCarga(contenedor, mensaje = 'Cargando…') {
  vaciar(contenedor);
  contenedor.appendChild(
    h('div', { class: 'estado' },
      h('span', { class: 'spinner', 'aria-hidden': 'true' }),
      h('p', {}, mensaje),
    ),
  );
}

export function mostrarError(contenedor, mensaje, onReintentar) {
  vaciar(contenedor);
  contenedor.appendChild(
    h('div', { class: 'estado estado--error' },
      h('h2', {}, 'No se pudo cargar'),
      h('p', {}, mensaje),
      onReintentar
        ? h('button', { class: 'btn', type: 'button', onclick: onReintentar }, 'Reintentar')
        : null,
    ),
  );
}

export function mostrarVacio(contenedor, titulo, mensaje) {
  vaciar(contenedor);
  contenedor.appendChild(
    h('div', { class: 'estado' },
      h('h2', {}, titulo),
      h('p', {}, mensaje),
    ),
  );
}

export const ETIQUETAS_ESTADO = {
  PENDIENTE_CONFIRMACION: 'Pendiente de confirmar',
  EN_PREPARACION: 'En preparación',
  LISTO: 'Listo para recoger',
  ENTREGADO: 'Entregado',
  NO_RECOGIDO: 'No recogido',
  CANCELADO: 'Cancelado',
};

export const CLASES_ESTADO = {
  PENDIENTE_CONFIRMACION: 'estado-pendiente',
  EN_PREPARACION: 'estado-preparacion',
  LISTO: 'estado-listo',
  ENTREGADO: 'estado-entregado',
  NO_RECOGIDO: 'estado-no-recogido',
  CANCELADO: 'estado-cancelado',
};

export function etiquetaEstado(estado) {
  return ETIQUETAS_ESTADO[estado] || estado || '—';
}

export function insigniaEstado(estado) {
  return h('span', { class: `badge ${CLASES_ESTADO[estado] || ''}` }, etiquetaEstado(estado));
}

/** Etiqueta de tiempo de preparación con los colores de la app móvil. */
export function insigniaTiempo(tiempo) {
  const datos = {
    INMEDIATO: { texto: 'Inmediato', clase: 'tiempo-inmediato' },
    DE_5_A_15: { texto: '5-15 min', clase: 'tiempo-medio' },
    DE_10_A_25: { texto: '10-25 min', clase: 'tiempo-largo' },
  }[tiempo] || { texto: 'Tiempo no definido', clase: '' };
  return h('span', { class: `badge ${datos.clase}` }, datos.texto);
}

export function moneda(valor) {
  const numero = Number(valor) || 0;
  return `$${numero.toFixed(2)}`;
}

export function fechaHora(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('es-MX', {
    day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit',
  });
}

export function hora(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleTimeString('es-MX', { hour: '2-digit', minute: '2-digit' });
}

export function minutosRestantes(iso) {
  if (!iso) return null;
  const fin = new Date(iso).getTime();
  if (Number.isNaN(fin)) return null;
  return Math.max(0, Math.floor((fin - Date.now()) / 60000));
}

/** Devuelve el texto "m:ss" para cuentas regresivas. */
export function cuentaRegresiva(iso) {
  if (!iso) return '—';
  const fin = new Date(iso).getTime();
  if (Number.isNaN(fin)) return '—';
  const restante = Math.max(0, fin - Date.now());
  const min = Math.floor(restante / 60000);
  const seg = Math.floor((restante % 60000) / 1000);
  return `${min}:${String(seg).padStart(2, '0')}`;
}
