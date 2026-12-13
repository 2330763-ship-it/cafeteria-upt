// Vista Menú: búsqueda, agrupación por categoría, edición rápida y formulario.
import {
  h, vaciar, mostrarCarga, mostrarError, insigniaTiempo, moneda,
} from '../ui.js';

const TIEMPOS = [
  { valor: 'INMEDIATO', etiqueta: 'Inmediato (0 min)' },
  { valor: 'DE_5_A_15', etiqueta: '5-15 minutos' },
  { valor: 'DE_10_A_25', etiqueta: '10-25 minutos' },
];

export function render(contenedor, ctx) {
  const { api, toast: avisar } = ctx;
  let categorias = [];
  let productos = [];
  let busqueda = '';

  const entradaBusqueda = h('input', {
    type: 'search', id: 'buscar-producto', placeholder: 'Buscar por nombre o descripción…',
    'aria-label': 'Buscar producto',
  });
  entradaBusqueda.addEventListener('input', () => {
    busqueda = entradaBusqueda.value.trim().toLowerCase();
    pintarLista();
  });

  const btnNuevo = h('button', {
    class: 'btn btn--primario', type: 'button',
    onclick: () => abrirFormulario(null),
  }, '+ Nuevo producto');

  const dia = h('section', { class: 'tarjeta menu-dia', 'aria-labelledby': 'menu-dia-titulo' },
    h('h2', { id: 'menu-dia-titulo' }, 'Menú del día'),
    h('p', { class: 'muted' }, 'Cambia rápido la descripción de la torta y el burrito del día.'),
  );
  const diaLista = h('div', { class: 'menu-dia__lista' });
  dia.appendChild(diaLista);

  const lista = h('div', { class: 'menu-lista' });

  contenedor.appendChild(h('div', { class: 'menu-vista' },
    h('div', { class: 'barra-herramientas' },
      h('div', { class: 'campo campo--busqueda' }, entradaBusqueda),
      h('div', { class: 'acciones' }, btnNuevo),
    ),
    dia,
    lista,
  ));

  // ---------- Datos ----------

  async function cargar() {
    mostrarCarga(lista, 'Cargando menú…');
    try {
      const [cats, prods] = await Promise.all([api.categorias(), api.productos()]);
      categorias = cats;
      productos = prods;
      pintar();
    } catch (e) {
      mostrarError(lista, e.message, cargar);
    }
  }

  function nombreCategoria(id) {
    return categorias.find((c) => c.id === id)?.nombre || 'Otros';
  }

  function actualizarProductoLocal(actualizado) {
    productos = productos.map((p) => (p.id === actualizado.id ? actualizado : p));
  }

  function pintar() {
    pintarDia();
    pintarLista();
  }

  function pintarDia() {
    vaciar(diaLista);
    const especiales = productos.filter((p) => /(torta|burrito) del d[ií]a/i.test(p.nombre));
    if (especiales.length === 0) {
      diaLista.appendChild(h('p', { class: 'muted' }, 'No se encontraron "Torta del día" ni "Burrito del día" en el menú.'));
      return;
    }
    especiales.forEach((producto) => {
      const area = h('textarea', {
        rows: '2', maxlength: '300', 'aria-label': `Descripción de ${producto.nombre}`,
      });
      area.value = producto.descripcion || '';
      const guardar = h('button', { class: 'btn btn--borde btn--chico', type: 'button' }, 'Guardar descripción');
      guardar.addEventListener('click', async () => {
        guardar.disabled = true;
        try {
          const actualizado = await api.actualizarProducto(producto.id, { ...producto, descripcion: area.value.trim() });
          actualizarProductoLocal(actualizado);
          avisar(`Descripción de ${producto.nombre} actualizada.`, 'ok');
          pintarLista();
        } catch (e) {
          avisar(e.message, 'error');
        } finally {
          guardar.disabled = false;
        }
      });
      diaLista.appendChild(h('div', { class: 'menu-dia__item' },
        h('strong', {}, producto.nombre),
        area,
        guardar,
      ));
    });
  }

  function pintarLista() {
    vaciar(lista);
    const filtrados = productos.filter((p) => {
      if (!busqueda) return true;
      return `${p.nombre} ${p.descripcion || ''}`.toLowerCase().includes(busqueda);
    });

    if (productos.length === 0) {
      lista.appendChild(h('div', { class: 'estado' },
        h('h2', {}, 'Sin productos'),
        h('p', {}, 'Crea el primer producto del menú con el botón "+ Nuevo producto".'),
      ));
      return;
    }
    if (filtrados.length === 0) {
      lista.appendChild(h('div', { class: 'estado' },
        h('h2', {}, 'Sin resultados'),
        h('p', {}, 'No hay productos que coincidan con tu búsqueda.'),
      ));
      return;
    }

    const grupos = new Map();
    filtrados.forEach((p) => {
      if (!grupos.has(p.categoriaId)) grupos.set(p.categoriaId, []);
      grupos.get(p.categoriaId).push(p);
    });

    [...grupos.entries()]
      .sort((a, b) => nombreCategoria(a[0]).localeCompare(nombreCategoria(b[0]), 'es'))
      .forEach(([categoriaId, items]) => {
        lista.appendChild(h('section', { class: 'menu-grupo', 'aria-labelledby': `cat-${categoriaId}` },
          h('header', { class: 'menu-grupo__cabecera' },
            h('h2', { id: `cat-${categoriaId}` }, nombreCategoria(categoriaId)),
            h('span', { class: 'contador' }, String(items.length)),
          ),
          h('div', { class: 'menu-grid' }, items.map(tarjetaProducto)),
        ));
      });
  }

  function tarjetaProducto(producto) {
    const precio = h('input', {
      type: 'number', min: '0', step: '0.5', value: String(producto.precio),
      'aria-label': `Precio de ${producto.nombre}`,
    });
    const stock = h('input', {
      type: 'number', min: '0', step: '1', value: String(producto.stock),
      'aria-label': `Stock de ${producto.nombre}`,
    });
    const guardar = h('button', { class: 'btn btn--borde btn--chico', type: 'button' }, 'Guardar');
    guardar.addEventListener('click', async () => {
      const nuevoPrecio = Number(precio.value);
      const nuevoStock = Number(stock.value);
      if (!Number.isFinite(nuevoPrecio) || nuevoPrecio < 0) {
        avisar('El precio debe ser un número mayor o igual a 0.', 'error');
        return;
      }
      if (!Number.isInteger(nuevoStock) || nuevoStock < 0) {
        avisar('El stock debe ser un entero mayor o igual a 0.', 'error');
        return;
      }
      guardar.disabled = true;
      try {
        const actualizado = await api.actualizarProducto(producto.id, {
          ...producto, precio: nuevoPrecio, stock: nuevoStock,
        });
        actualizarProductoLocal(actualizado);
        avisar(`"${producto.nombre}" actualizado.`, 'ok');
        pintarLista();
      } catch (e) {
        avisar(e.message, 'error');
      } finally {
        guardar.disabled = false;
      }
    });

    const btnDisponible = h('button', {
      class: `btn btn--chico ${producto.disponible ? 'btn--borde' : 'btn--peligro'}`,
      type: 'button',
      'aria-pressed': String(producto.disponible),
    }, producto.disponible ? 'Disponible' : 'Agotado');
    btnDisponible.addEventListener('click', async () => {
      btnDisponible.disabled = true;
      try {
        const actualizado = await api.disponibilidadProducto(producto.id, !producto.disponible);
        actualizarProductoLocal(actualizado);
        avisar(
          `${producto.nombre}: ${actualizado.disponible ? 'disponible' : 'marcado como agotado'}.`,
          'ok',
        );
        pintarLista();
      } catch (e) {
        avisar(e.message, 'error');
      } finally {
        btnDisponible.disabled = false;
      }
    });

    return h('article', { class: 'producto-card' },
      h('header', { class: 'producto-card__cabecera' },
        h('h3', {}, producto.nombre),
        producto.empaquetado ? h('span', { class: 'badge' }, 'Para llevar') : null,
      ),
      h('p', { class: 'producto-card__desc' }, producto.descripcion || 'Sin descripción.'),
      h('div', { class: 'producto-card__meta' },
        insigniaTiempo(producto.tiempoPreparacion),
        h('span', { class: 'muted' }, moneda(producto.precio)),
        h('span', { class: 'muted' }, `Stock: ${producto.stock}`),
      ),
      h('div', { class: 'producto-card__rapido' },
        h('label', {}, 'Precio', precio),
        h('label', {}, 'Stock', stock),
        guardar,
      ),
      h('div', { class: 'acciones' },
        btnDisponible,
        h('button', {
          class: 'btn btn--borde btn--chico', type: 'button',
          onclick: () => abrirFormulario(producto),
        }, 'Editar'),
      ),
      h('p', { class: 'muted producto-card__nota' },
        'Para retirarlo del menú, desactívalo. Los productos con pedidos no se pueden eliminar.'),
    );
  }

  // ---------- Formulario ----------

  function abrirFormulario(producto) {
    const esEdicion = Boolean(producto);
    const categoriaSelect = h('select', { id: 'prod-categoria', required: true },
      h('option', { value: '' }, 'Selecciona una categoría'),
      categorias.map((c) => h('option', {
        value: String(c.id), selected: producto?.categoriaId === c.id,
      }, c.nombre)),
    );
    const tiempoSelect = h('select', { id: 'prod-tiempo', required: true },
      TIEMPOS.map((t) => h('option', {
        value: t.valor, selected: (producto?.tiempoPreparacion || 'INMEDIATO') === t.valor,
      }, t.etiqueta)),
    );
    const campoNombre = h('input', {
      id: 'prod-nombre', type: 'text', required: true, maxlength: '120', value: producto?.nombre || '',
    });
    const campoDesc = h('textarea', { id: 'prod-desc', maxlength: '500' });
    campoDesc.value = producto?.descripcion || '';
    const campoPrecio = h('input', {
      id: 'prod-precio', type: 'number', min: '0', step: '0.5', required: true,
      value: producto ? String(producto.precio) : '',
    });
    const campoStock = h('input', {
      id: 'prod-stock', type: 'number', min: '0', step: '1', required: true,
      value: producto ? String(producto.stock) : '0',
    });
    const checkDisponible = h('input', { id: 'prod-disponible', type: 'checkbox' });
    checkDisponible.checked = producto ? producto.disponible : true;
    const checkEmpaquetado = h('input', { id: 'prod-empaquetado', type: 'checkbox' });
    checkEmpaquetado.checked = Boolean(producto?.empaquetado);

    const error = h('p', { class: 'mensaje-error', role: 'alert' });
    const dialogo = h('dialog', { class: 'modal', 'aria-labelledby': 'titulo-form-producto' },
      h('div', { class: 'modal__cabecera' },
        h('h2', { id: 'titulo-form-producto' }, esEdicion ? 'Editar producto' : 'Nuevo producto'),
        h('button', { class: 'btn btn--fantasma', type: 'button' }, 'Cerrar'),
      ),
      h('form', { class: 'form', id: 'form-producto' },
        h('label', { for: 'prod-nombre' }, 'Nombre'),
        campoNombre,
        h('label', { for: 'prod-desc' }, 'Descripción'),
        campoDesc,
        h('label', { for: 'prod-categoria' }, 'Categoría'),
        categoriaSelect,
        h('label', { for: 'prod-precio' }, 'Precio (MXN)'),
        campoPrecio,
        h('label', { for: 'prod-tiempo' }, 'Tiempo de preparación'),
        tiempoSelect,
        h('label', { for: 'prod-stock' }, 'Stock'),
        campoStock,
        h('label', { class: 'fila-check', for: 'prod-disponible' }, checkDisponible, 'Disponible'),
        h('label', { class: 'fila-check', for: 'prod-empaquetado' }, checkEmpaquetado, 'Empaquetado (para llevar)'),
        error,
        h('button', { class: 'btn btn--primario', type: 'submit' },
          esEdicion ? 'Guardar cambios' : 'Crear producto'),
      ),
    );
    document.body.appendChild(dialogo);
    dialogo.querySelector('.modal__cabecera button').addEventListener('click', () => dialogo.close());
    dialogo.addEventListener('close', () => dialogo.remove());
    dialogo.showModal();
    campoNombre.focus();

    dialogo.querySelector('form').addEventListener('submit', async (evento) => {
      evento.preventDefault();
      error.textContent = '';
      const nombre = campoNombre.value.trim();
      const categoriaId = Number(categoriaSelect.value);
      const precio = Number(campoPrecio.value);
      const stock = Number(campoStock.value);
      if (!nombre) {
        error.textContent = 'El nombre es obligatorio.';
        return;
      }
      if (!categoriaId) {
        error.textContent = 'Selecciona una categoría.';
        return;
      }
      if (!Number.isFinite(precio) || precio < 0) {
        error.textContent = 'El precio debe ser un número mayor o igual a 0.';
        return;
      }
      if (!Number.isInteger(stock) || stock < 0) {
        error.textContent = 'El stock debe ser un entero mayor o igual a 0.';
        return;
      }
      const cuerpo = {
        categoriaId,
        nombre,
        descripcion: campoDesc.value.trim(),
        precio,
        disponible: checkDisponible.checked,
        empaquetado: checkEmpaquetado.checked,
        imagenUrl: producto?.imagenUrl ?? null,
        stock,
        tiempoPreparacion: tiempoSelect.value,
      };
      const boton = dialogo.querySelector('button[type="submit"]');
      boton.disabled = true;
      try {
        if (esEdicion) await api.actualizarProducto(producto.id, cuerpo);
        else await api.crearProducto(cuerpo);
        avisar(esEdicion ? 'Producto actualizado.' : 'Producto creado.', 'ok');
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
