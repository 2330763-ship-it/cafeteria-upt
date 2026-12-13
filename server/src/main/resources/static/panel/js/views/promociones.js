// Vista Promociones: listar, crear, editar, activar/desactivar y borrar.
import { h, vaciar, mostrarCarga, mostrarError, moneda, fechaHora } from '../ui.js';

export function render(contenedor, ctx) {
  const { api, toast: avisar } = ctx;
  let promociones = [];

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
      promociones = await api.promociones();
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
        const actualizada = await api.actualizarPromocion(promo.id, { ...promo, activa: !promo.activa });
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

    return h('article', { class: `tarjeta promo-card ${promo.activa ? '' : 'promo-card--inactiva'}` },
      h('header', { class: 'promo-card__cabecera' },
        h('h2', {}, promo.titulo),
        h('span', { class: `badge ${promo.activa ? 'estado-listo' : 'estado-cancelado'}` },
          promo.activa ? 'Activa' : 'Inactiva'),
      ),
      h('p', { class: 'producto-card__desc' }, promo.descripcion || 'Sin descripción.'),
      h('div', { class: 'promo-card__meta' },
        h('strong', {}, moneda(promo.precioCombo)),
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
      id: 'promo-precio', type: 'number', min: '0', step: '0.5', required: true,
      value: promo ? String(promo.precioCombo) : '',
    });
    const campoVigencia = h('input', {
      id: 'promo-vigencia', type: 'datetime-local', value: aInputFecha(promo?.vigenteHasta),
    });
    const checkActiva = h('input', { id: 'promo-activa', type: 'checkbox' });
    checkActiva.checked = promo ? promo.activa : true;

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
      if (!Number.isFinite(precio) || precio <= 0) {
        error.textContent = 'El precio debe ser mayor que 0.';
        return;
      }
      const vigencia = campoVigencia.value ? new Date(campoVigencia.value).toISOString() : null;
      const cuerpo = {
        titulo,
        descripcion: campoDesc.value.trim(),
        precioCombo: precio,
        vigenteHasta: vigencia,
        activa: checkActiva.checked,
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
