// Vista Resumen: números del día y gráfico de barras sin librerías externas.
import { h, vaciar, mostrarCarga, mostrarError, moneda } from '../ui.js';

const ORDEN_ESTADOS = [
  { clave: 'PENDIENTE_CONFIRMACION', etiqueta: 'Pendientes de confirmar', clase: 'estado-pendiente' },
  { clave: 'EN_PREPARACION', etiqueta: 'En preparación', clase: 'estado-preparacion' },
  { clave: 'LISTO', etiqueta: 'Listos para recoger', clase: 'estado-listo' },
  { clave: 'ENTREGADO', etiqueta: 'Entregados', clase: 'estado-entregado' },
  { clave: 'NO_RECOGIDO', etiqueta: 'No recogidos', clase: 'estado-no-recogido' },
  { clave: 'CANCELADO', etiqueta: 'Cancelados', clase: 'estado-cancelado' },
];

export function render(contenedor, ctx) {
  const { api, toast: avisar } = ctx;

  const fechaEl = h('span', { class: 'muted' }, '—');
  const actualizadoEl = h('span', { class: 'muted' }, 'Sin actualizar');
  const btnRefrescar = h('button', {
    class: 'btn btn--borde', type: 'button', onclick: () => cargar(true),
  }, '↻ Actualizar');
  const kpis = h('div', { class: 'resumen-kpis' });
  const grafico = h('section', { class: 'tarjeta', 'aria-labelledby': 'grafico-titulo' },
    h('h2', { id: 'grafico-titulo' }, 'Pedidos por estado'),
    h('p', { class: 'muted' }, 'Pedidos creados hoy en la cafetería.'),
  );
  const listaEstados = h('div', { class: 'resumen-barras' });
  grafico.appendChild(listaEstados);

  contenedor.appendChild(h('div', { class: 'resumen-vista' },
    h('div', { class: 'barra-herramientas' },
      h('div', { class: 'barra-herramientas__info' },
        'Día: ', fechaEl, ' · Última actualización: ', actualizadoEl),
      h('div', { class: 'acciones' }, btnRefrescar),
    ),
    kpis,
    grafico,
  ));

  async function cargar(manual = false) {
    mostrarCarga(kpis, 'Calculando números del día…');
    vaciar(listaEstados);
    try {
      const resumen = await api.resumen();
      fechaEl.textContent = formatearFecha(resumen.fecha);
      actualizadoEl.textContent = new Date().toLocaleTimeString('es-MX', {
        hour: '2-digit', minute: '2-digit', second: '2-digit',
      });
      pintarKpis(resumen);
      pintarBarras(resumen.porEstado || {});
      if (manual) avisar('Resumen actualizado.', 'ok');
    } catch (e) {
      mostrarError(kpis, e.message, () => cargar(false));
    }
  }

  function formatearFecha(fecha) {
    if (!fecha) return '—';
    const [a, m, d] = fecha.split('-');
    return `${d}/${m}/${a}`;
  }

  function pintarKpis(resumen) {
    vaciar(kpis);
    const totalPedidos = Object.values(resumen.porEstado || {}).reduce((a, b) => a + b, 0);
    const tarjetas = [
      {
        titulo: 'Efectivo entregado hoy',
        valor: moneda(resumen.totalEfectivo),
        nota: 'Pagos en efectivo al recoger',
        clase: 'kpi--dinero',
      },
      {
        titulo: 'Pedidos entregados',
        valor: String(resumen.entregados ?? 0),
        nota: 'Con hora de entrega de hoy',
        clase: 'kpi--ok',
      },
      {
        titulo: 'No recogidos',
        valor: String(resumen.noRecogidos ?? 0),
        nota: 'Creados hoy y no recogidos',
        clase: 'kpi--alerta',
      },
      {
        titulo: 'Promedio confirmación → entrega',
        valor: resumen.promedioConfirmacionAEntregaMinutos == null
          ? '—'
          : `${resumen.promedioConfirmacionAEntregaMinutos} min`,
        nota: 'Solo pedidos entregados hoy',
        clase: 'kpi--tiempo',
      },
      {
        titulo: 'Pedidos creados hoy',
        valor: String(totalPedidos),
        nota: 'Todos los estados',
        clase: '',
      },
    ];
    tarjetas.forEach((t) => {
      kpis.appendChild(h('article', { class: `tarjeta kpi ${t.clase}` },
        h('p', { class: 'kpi__titulo' }, t.titulo),
        h('p', { class: 'kpi__valor' }, t.valor),
        h('p', { class: 'muted kpi__nota' }, t.nota),
      ));
    });
  }

  function pintarBarras(porEstado) {
    vaciar(listaEstados);
    const maximo = Math.max(1, ...ORDEN_ESTADOS.map((e) => porEstado[e.clave] || 0));
    ORDEN_ESTADOS.forEach((estado) => {
      const cantidad = porEstado[estado.clave] || 0;
      const porcentaje = Math.round((cantidad / maximo) * 100);
      listaEstados.appendChild(h('div', { class: 'barra-estado' },
        h('div', { class: 'barra-estado__texto' },
          h('span', { class: `badge ${estado.clase}` }, estado.etiqueta),
          h('strong', {}, String(cantidad)),
        ),
        h('div', {
          class: 'barra-estado__pista',
          role: 'img',
          'aria-label': `${estado.etiqueta}: ${cantidad} pedidos`,
        },
          h('div', { class: `barra-estado__relleno ${estado.clase}`, style: { width: `${porcentaje}%` } }),
        ),
      ));
    });
  }

  cargar(false);
}
