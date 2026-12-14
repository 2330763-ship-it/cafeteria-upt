// Vista Promociones: listar, crear, editar, activar/desactivar y borrar.
import { h, vaciar, mostrarCarga, mostrarError, moneda, fechaHora } from '../ui.js';

function componentesDe(promo) {
  return (promo.componentes || []).map((c) => ({ productoId: c.productoId, cantidad: c.cantidad }));
}

function cuerpoDesdePromo(promo, cambios = {}) {
  return {
    titulo: promo.titulo,
    descripcion: promo.descripcion || '',
    precioCombo: promo.precioCombo,
    vigenteHasta: promo.vigenteHasta || null,
    activa: promo.activa,
    componentes: componentesDe(promo),
    ...cambios,
  };
}

export function render(contenedor, ctx) {
  const { api, toast: avisar } = ctx;
  let promociones = [];
  let productos = [];

  const lista = h('div', { class: 'promo-lista' });
  const btnNueva = h('button', {
    class: 'btn btn--primario', type: 'button', onclick: () => abrirFormulario(null),
  }, '+ Nueva promoción');

  contenedor.appendChild(h('div', { class: 'promo-vista' },
    h('div', { class: 'barra-herramientas' },
      h('p', { class: 'muted' },
        'Las promociones activas se muestran en la app móvil. La vigencia es opcional.'),
      h('div', { class: 'acciones' }, btnNueva),
    ),
    lista,
  ));

  async function cargar() {
    mostrarCarga(lista, 'Cargando promociones…');
    try {
      [promociones, productos] = await Promise.all([api.promociones(), api.productos()]);
      pintar();
    } catch (e) {
      mostrarError(lista, e.message, cargar);
    }
  }

  function pintar() {
    vaciar(lista);
    if (promociones.length === 0) {
      lista.appendChild(h('div', { class: 'estado' },
        h('h2', {}, 'Sin promociones'),
        h('p', {}, 'Crea una promoción o combo con el botón "+ Nueva promoción".'),
      ));
      return;
    }
    promociones.forEach((promo) => lista.appendChild(tarjeta(promo)));
  }

  function tarjeta(promo) {
    const toggle = h('button', {
      class: 'btn btn--borde btn--chico', type: 'button',
      'aria-pressed': String(promo.activa),
    }, promo.activa ? 'Activa' : 'Inactiva');
    toggle.addEventListener('click', async () => {
      toggle.disabled = true;
      try {
        const actualizada = await api.actualizarPromocion(
          promo.id,
          cuerpoDesdePromo(promo, { activa: !promo.activa }),
        );
        promociones = promociones.map((p) => (p.id === actualizada.id ? actualizada : p));
        avisar(
          `"${promo.titulo}": ${actualizada.activa ? 'activada' : 'desactivada'}.`,
          'ok',
        );
        pintar();
      } catch (e) {
        avisar(e.message, 'error');
      } finally {
        toggle.disabled = false;
      }
    });

    const eliminar = h('button', {
      class: 'btn btn--peligro btn--chico', type: 'button',
    }, 'Eliminar');
    eliminar.addEventListener('click', async () => {
      if (!window.confirm(`¿Eliminar la promoción "${promo.titulo}"? Esta acción no se puede deshacer.`)) return;
      eliminar.disabled = true;
      try {
        await api.eliminarPromocion(promo.id);
        promociones = promociones.filter((p) => p.id !== promo.id);
        avisar('Promoción eliminada.', 'ok');
        pintar();
      } catch (e) {
        avisar(e.message, 'error');
      } finally {
        eliminar.disabled = false;
      }
    });

    const componentes = (promo.componentes || []).map((c) =>
      h('li', {}, `${c.nombreProducto} x${c.cantidad} — ${moneda(c.precioUnitario * c.cantidad)}`));

    return h('article', { class: `tarjeta promo-card ${promo.activa ? '' : 'promo-card--inactiva'}` },
      h('header', { class: 'promo-card__cabecera' },
        h('h2', {}, promo.titulo),
        h('span', { class: `badge ${promo.activa ? 'estado-listo' : 'estado-cancelado'}` },
          promo.activa ? 'Activa' : 'Inactiva'),
      ),
      h('p', { class: 'producto-card__desc' }, promo.descripcion || 'Sin descripción.'),
      h('div', { class: 'promo-card__componentes' },
        h('strong', {}, 'Incluye'),
        componentes.length
          ? h('ul', {}, componentes)
          : h('p', { class: 'muted' }, 'Sin productos configurados.'),
      ),
      h('div', { class: 'promo-card__meta' },
        h('strong', {}, moneda(promo.precioCombo)),
        promo.precioNormalTotal > 0
          ? h('span', { class: 'muted' }, `Precio normal ${moneda(promo.precioNormalTotal)} · Ahorras ${moneda(promo.ahorro || 0)}`)
          : null,
        promo.vigenteHasta
          ? h('span', { class: 'muted' }, `Vigente hasta ${fechaHora(promo.vigenteHasta)}`)
          : h('span', { class: 'muted' }, 'Sin fecha de vigencia'),
      ),
      h('div', { class: 'acciones' },
        toggle,
        h('button', {
          class: 'btn btn--borde btn--chico', type: 'button',
          onclick: () => abrirFormulario(promo),
        }, 'Editar'),
        eliminar,
      ),
    );
  }

  // ---------- Formulario ----------

  function aInputFecha(iso) {
    if (!iso) return '';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '';
    const p = (n) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
  }

  function abrirFormulario(promo) {
    const esEdicion = Boolean(promo);
    const campoTitulo = h('input', {
      id: 'promo-titulo', type: 'text', required: true, maxlength: '150', value: promo?.titulo || '',
    });
    const campoDesc = h('textarea', { id: 'promo-desc', maxlength: '500' });
    campoDesc.value = promo?.descripcion || '';
    const campoPrecio = h('input', {
      id: 'promo-precio', type: 'number', min: '0.01', step: '0.5', required: true,
      value: promo ? String(promo.precioCombo) : '',
    });
    const campoVigencia = h('input', {
      id: 'promo-vigencia', type: 'datetime-local', value: aInputFecha(promo?.vigenteHasta),
    });
    const checkActiva = h('input', { id: 'promo-activa', type: 'checkbox' });
    checkActiva.checked = promo ? promo.activa : true;

    // Componentes seleccionados: productoId -> cantidad
    const seleccionados = new Map();
    (promo?.componentes || []).forEach((c) => seleccionados.set(c.productoId, c.cantidad));

    function infoProducto(productoId) {
      const actual = productos.find((p) => p.id === productoId);
      if (actual) return { nombre: actual.nombre, precio: actual.precio };
      const antiguo = (promo?.componentes || []).find((c) => c.productoId === productoId);
      return {
        nombre: antiguo?.nombreProducto || `Producto #${productoId}`,
        precio: antiguo?.precioUnitario || 0,
      };
    }

    function precioNormalCalculado() {
      let total = 0;
      seleccionados.forEach((cantidad, productoId) => {
        total += infoProducto(productoId).precio * cantidad;
      });
      return total;
    }

    const resumen = h('p', { class: 'muted', role: 'status' });
    function actualizarResumen() {
      const normal = precioNormalCalculado();
      const precio = Number(campoPrecio.value);
      const ahorro = Number.isFinite(precio) ? normal - precio : 0;
      resumen.textContent = seleccionados.size
        ? `Precio normal: ${moneda(normal)}${Number.isFinite(precio) && precio > 0 ? ` · Ahorras ${moneda(Math.max(0, ahorro))}` : ''}`
        : 'Elige al menos un producto para calcular el precio normal.';
    }

    const buscar = h('input', {
      id: 'promo-buscar', type: 'search', placeholder: 'Buscar producto por nombre…', autocomplete: 'off',
    });
    const disponiblesLista = h('div', { class: 'promo-componentes__disponibles' });
    const seleccionadosLista = h('div', { class: 'promo-componentes__seleccionados' });

    function pintarSeleccionados() {
      vaciar(seleccionadosLista);
      if (seleccionados.size === 0) {
        seleccionadosLista.appendChild(h('p', { class: 'muted' }, 'Aún no agregas productos componentes.'));
        actualizarResumen();
        return;
      }
      seleccionados.forEach((cantidad, productoId) => {
        const info = infoProducto(productoId);
        const inputCantidad = h('input', {
          type: 'number', min: '1', step: '1', value: String(cantidad), 'aria-label': `Cantidad de ${info.nombre}`,
        });
        inputCantidad.addEventListener('input', () => {
          const valor = Math.max(1, Math.trunc(Number(inputCantidad.value) || 1));
          seleccionados.set(productoId, valor);
          actualizarResumen();
          pintarSeleccionados();
          pintarDisponibles();
        });
        const quitar = h('button', {
          class: 'btn btn--peligro btn--chico', type: 'button',
        }, 'Quitar');
        quitar.addEventListener('click', () => {
          seleccionados.delete(productoId);
          pintarSeleccionados();
          pintarDisponibles();
        });
        seleccionadosLista.appendChild(h('div', { class: 'fila-componente' },
          h('span', { class: 'fila-componente__nombre' }, `${info.nombre} (${moneda(info.precio)} c/u)`),
          inputCantidad,
          h('span', { class: 'muted' }, moneda(info.precio * cantidad)),
          quitar,
        ));
      });
      actualizarResumen();
    }

    function pintarDisponibles() {
      vaciar(disponiblesLista);
      const texto = buscar.value.trim().toLowerCase();
      const filtrados = productos
        .filter((p) => !seleccionados.has(p.id))
        .filter((p) => !texto || p.nombre.toLowerCase().includes(texto))
        .slice(0, 40);
      if (filtrados.length === 0) {
        disponiblesLista.appendChild(h('p', { class: 'muted' }, 'Sin productos disponibles para agregar.'));
        return;
      }
      filtrados.forEach((p) => {
        const agregar = h('button', {
          class: 'btn btn--borde btn--chico', type: 'button',
        }, 'Agregar');
        agregar.addEventListener('click', () => {
          seleccionados.set(p.id, 1);
          pintarSeleccionados();
          pintarDisponibles();
        });
        disponiblesLista.appendChild(h('div', { class: 'fila-componente' },
          h('span', { class: 'fila-componente__nombre' }, `${p.nombre} (${moneda(p.precio)})`),
          agregar,
        ));
      });
    }

    buscar.addEventListener('input', pintarDisponibles);
    campoPrecio.addEventListener('input', actualizarResumen);

    pintarSeleccionados();
    pintarDisponibles();

    const error = h('p', { class: 'mensaje-error', role: 'alert' });
    const dialogo = h('dialog', { class: 'modal', 'aria-labelledby': 'titulo-form-promo' },
      h('div', { class: 'modal__cabecera' },
        h('h2', { id: 'titulo-form-promo' }, esEdicion ? 'Editar promoción' : 'Nueva promoción'),
        h('button', { class: 'btn btn--fantasma', type: 'button' }, 'Cerrar'),
      ),
      h('form', { class: 'form' },
        h('label', { for: 'promo-titulo' }, 'Título'),
        campoTitulo,
        h('label', { for: 'promo-desc' }, 'Descripción'),
        campoDesc,
        h('div', { class: 'promo-componentes' },
          h('span', { class: 'promo-componentes__titulo' }, 'Productos componentes'),
          h('label', { for: 'promo-buscar' }, 'Buscar producto'),
          buscar,
          h('div', { class: 'promo-componentes__columnas' },
            h('div', {},
              h('strong', {}, 'Productos'),
              disponiblesLista,
            ),
            h('div', {},
              h('strong', {}, 'Incluidos en el combo'),
              seleccionadosLista,
            ),
          ),
        ),
        resumen,
        h('label', { for: 'promo-precio' }, 'Precio del combo (MXN)'),
        campoPrecio,
        h('label', { for: 'promo-vigencia' }, 'Vigente hasta (opcional)'),
        campoVigencia,
        h('label', { class: 'fila-check', for: 'promo-activa' }, checkActiva, 'Activa'),
        error,
        h('button', { class: 'btn btn--primario', type: 'submit' },
          esEdicion ? 'Guardar cambios' : 'Crear promoción'),
      ),
    );
    document.body.appendChild(dialogo);
    dialogo.querySelector('.modal__cabecera button').addEventListener('click', () => dialogo.close());
    dialogo.addEventListener('close', () => dialogo.remove());
    dialogo.showModal();
    campoTitulo.focus();

    dialogo.querySelector('form').addEventListener('submit', async (evento) => {
      evento.preventDefault();
      error.textContent = '';
      const titulo = campoTitulo.value.trim();
      const precio = Number(campoPrecio.value);
      if (!titulo) {
        error.textContent = 'El título es obligatorio.';
        return;
      }
      if (seleccionados.size === 0) {
        error.textContent = 'Agrega al menos un producto componente.';
        return;
      }
      const componentes = [...seleccionados.entries()].map(([productoId, cantidad]) => ({
        productoId,
        cantidad: Math.max(1, Math.trunc(cantidad)),
      }));
      const normal = precioNormalCalculado();
      if (!Number.isFinite(precio) || precio <= 0) {
        error.textContent = 'El precio del combo debe ser mayor que 0.';
        return;
      }
      if (precio > normal + 0.0001) {
        error.textContent = `El precio del combo no puede superar el precio normal (${moneda(normal)}).`;
        return;
      }
      const vigencia = campoVigencia.value ? new Date(campoVigencia.value).toISOString() : null;
      const cuerpo = {
        titulo,
        descripcion: campoDesc.value.trim(),
        precioCombo: precio,
        vigenteHasta: vigencia,
        activa: checkActiva.checked,
        componentes,
      };
      const boton = dialogo.querySelector('button[type="submit"]');
      boton.disabled = true;
      try {
        if (esEdicion) await api.actualizarPromocion(promo.id, cuerpo);
        else await api.crearPromocion(cuerpo);
        avisar(esEdicion ? 'Promoción actualizada.' : 'Promoción creada.', 'ok');
        dialogo.close();
        await cargar();
      } catch (e) {
        error.textContent = e.message;
      } finally {
        boton.disabled = false;
      }
    });
  }

  cargar();
}
