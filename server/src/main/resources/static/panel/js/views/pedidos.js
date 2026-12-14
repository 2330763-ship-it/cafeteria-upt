// Tablero de pedidos del panel: columnas por estado, QR, chat y polling.
import {
  h, vaciar, toast, mostrarCarga, mostrarError,
  insigniaEstado, insigniaTiempo, moneda, hora, fechaHora, cuentaRegresiva,
} from '../ui.js';

const EN_CURSO = ['PENDIENTE_CONFIRMACION', 'EN_PREPARACION', 'LISTO'];
const TODOS = [...EN_CURSO, 'ENTREGADO', 'NO_RECOGIDO', 'CANCELADO'];
const COLUMNAS = [
  { estado: 'PENDIENTE_CONFIRMACION', titulo: 'Pendiente de confirmar' },
  { estado: 'EN_PREPARACION', titulo: 'En preparación' },
  { estado: 'LISTO', titulo: 'Listos para recoger' },
  { estado: 'ENTREGADO', titulo: 'Entregados hoy' },
];
const TIEMPO_ORDEN = { INMEDIATO: 0, DE_5_A_15: 1, DE_10_A_25: 2 };
const CLAVE_SONIDO = 'comedorPanelSonido';
const INTERVALO_PEDIDOS = 5000;
const INTERVALO_CHAT = 4000;

export function render(contenedor, ctx) {
  const { api, usuario, toast: avisar } = ctx;
  let vivo = true;
  let timerPedidos = null;
  let timerCuentas = null;
  let chat = null;
  let datos = { enCurso: [], entregados: [], terminales: [] };
  let firmaActual = '';
  let renderBloqueado = false;
  let primeraCarga = true;
  let pendientesPrevios = new Set();
  let sonidoActivo = localStorage.getItem(CLAVE_SONIDO) === '1';

  // ---------- Estructura ----------
  const ultima = h('span', { class: 'muted', id: 'ultima-actualizacion' }, 'Sin actualizar');
  const btnRefrescar = h('button', {
    class: 'btn btn--borde', type: 'button', onclick: () => cargarPedidos(false, true),
  }, '↻ Refrescar');
  const btnSonido = h('button', {
    class: 'btn btn--borde', type: 'button', 'aria-pressed': String(sonidoActivo),
    title: 'Aviso sonoro al llegar un pedido nuevo',
  }, sonidoActivo ? '🔔 Sonido activo' : '🔕 Sonido desactivado');

  btnSonido.addEventListener('click', () => {
    sonidoActivo = !sonidoActivo;
    localStorage.setItem(CLAVE_SONIDO, sonidoActivo ? '1' : '0');
    btnSonido.textContent = sonidoActivo ? '🔔 Sonido activo' : '🔕 Sonido desactivado';
    btnSonido.setAttribute('aria-pressed', String(sonidoActivo));
    avisar(sonidoActivo ? 'Aviso sonoro activado.' : 'Aviso sonoro desactivado.', 'info');
    if (sonidoActivo) reproducirAviso();
  });

  // ---------- QR ----------
  const entradaQr = h('input', {
    id: 'codigo-qr', name: 'codigo-qr', type: 'text', placeholder: 'PED-XXXXXXXX',
    autocomplete: 'off', spellcheck: 'false', 'aria-describedby': 'qr-ayuda',
  });
  const resultadoQr = h('p', { class: 'qr-resultado', id: 'qr-resultado', role: 'status' });
  const btnCamara = h('button', { class: 'btn btn--borde', type: 'button', hidden: true }, '📷 Cámara');
  const formQr = h('form', { class: 'qr-form', id: 'form-qr' },
    h('label', { for: 'codigo-qr' }, 'Validar código QR'),
    h('div', { class: 'qr-form__fila' },
      entradaQr,
      h('button', { class: 'btn btn--primario', type: 'submit' }, 'Entregar pedido'),
      btnCamara,
    ),
    h('small', { id: 'qr-ayuda', class: 'muted' },
      'Pega el código del pedido o escanéalo con la cámara si el navegador lo permite.'),
    resultadoQr,
  );

  formQr.addEventListener('submit', (evento) => {
    evento.preventDefault();
    validarCodigo(entradaQr.value);
  });

  const puedeUsarCamara = 'BarcodeDetector' in window && !!navigator.mediaDevices?.getUserMedia;
  if (puedeUsarCamara) {
    btnCamara.hidden = false;
    btnCamara.addEventListener('click', abrirCamara);
  }

  // ---------- Tablero ----------
  const tablero = h('div', { class: 'tablero', 'aria-live': 'off' });
  const finalizados = h('details', { class: 'finalizados' });

  contenedor.appendChild(h('div', { class: 'pedidos-vista' },
    h('div', { class: 'barra-herramientas' },
      h('div', { class: 'barra-herramientas__info' }, 'Última actualización: ', ultima),
      h('div', { class: 'acciones' }, btnSonido, btnRefrescar),
    ),
    h('section', { class: 'tarjeta qr-tarjeta', 'aria-labelledby': 'qr-titulo' },
      h('h2', { id: 'qr-titulo' }, 'Entrega con QR'),
      formQr,
    ),
    tablero,
    finalizados,
  ));

  // ---------- Datos ----------

  function hoyLocal(iso) {
    if (!iso) return false;
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return false;
    const hoy = new Date();
    return d.getFullYear() === hoy.getFullYear()
      && d.getMonth() === hoy.getMonth()
      && d.getDate() === hoy.getDate();
  }

  function separar(lista) {
    const enCurso = lista.filter((p) => EN_CURSO.includes(p.estado));
    const entregados = lista
      .filter((p) => p.estado === 'ENTREGADO' && hoyLocal(p.entregadoEn || p.creadoEn))
      .sort((a, b) => String(b.entregadoEn || '').localeCompare(String(a.entregadoEn || '')))
      .slice(0, 30);
    const terminales = lista
      .filter((p) => (p.estado === 'NO_RECOGIDO' || p.estado === 'CANCELADO') && hoyLocal(p.creadoEn))
      .slice(0, 20);
    return { enCurso, entregados, terminales };
  }

  function firmaDe(nuevos) {
    return JSON.stringify([
      nuevos.enCurso.map((p) => [p.id, p.estado, p.mensajesNoLeidos, p.total, p.llegada?.fecha, p.limiteRecogida, p.promociones?.length]),
      nuevos.entregados.map((p) => [p.id, p.estado, p.entregadoEn]),
      nuevos.terminales.map((p) => [p.id, p.estado]),
    ]);
  }

  function detectarPedidoNuevo(enCurso) {
    const pendientes = new Set(
      enCurso.filter((p) => p.estado === 'PENDIENTE_CONFIRMACION').map((p) => p.id),
    );
    const hayNuevo = [...pendientes].some((id) => !pendientesPrevios.has(id));
    pendientesPrevios = pendientes;
    if (hayNuevo && sonidoActivo && !primeraCarga) reproducirAviso();
  }

  async function cargarPedidos(mostrarCarga = false, manual = false) {
    if (!vivo) return;
    if (mostrarCarga) mostrarCarga(tablero, 'Cargando pedidos…');
    try {
      const lista = await api.pedidos(TODOS);
      if (!vivo) return;
      const nuevos = separar(lista);
      detectarPedidoNuevo(nuevos.enCurso);
      ultima.textContent = new Date().toLocaleTimeString('es-MX', {
        hour: '2-digit', minute: '2-digit', second: '2-digit',
      });
      datos = nuevos;
      const firma = firmaDe(nuevos);
      if (firma === firmaActual) {
        actualizarCuentas();
        return;
      }
      firmaActual = firma;
      if (renderBloqueado) return; // no se pinta mientras haya un diálogo abierto
      pintar();
      if (manual) avisar('Pedidos actualizados.', 'ok');
    } catch (e) {
      if (!vivo) return;
      if (manual || datos.enCurso.length === 0) {
        mostrarError(tablero, e.message, () => cargarPedidos(true));
      } else {
        avisar(`No se pudo actualizar: ${e.message}`, 'error');
      }
    } finally {
      primeraCarga = false;
    }
  }

  // ---------- Pintado ----------

  function pintar() {
    const foco = document.activeElement?.dataset?.focusKey || null;
    vaciar(tablero);

    tablero.appendChild(h('div', { class: 'tablero__columnas' },
      COLUMNAS.map((columna) => {
        const pedidosCol = datos.enCurso.concat(datos.entregados)
          .filter((p) => p.estado === columna.estado);
        return h('section', { class: 'columna', 'aria-labelledby': `col-${columna.estado}` },
          h('header', { class: 'columna__cabecera' },
            h('h2', { id: `col-${columna.estado}` }, columna.titulo),
            h('span', { class: 'contador' }, String(pedidosCol.length)),
          ),
          pedidosCol.length
            ? pedidosCol.map((p) => tarjetaPedido(p, columna.estado === 'ENTREGADO'))
            : h('p', { class: 'columna__vacia' }, 'Sin pedidos en este estado.'),
        );
      }),
    ));

    // Finalizados (no recogidos / cancelados) en sección plegable.
    vaciar(finalizados);
    finalizados.appendChild(h('summary', {},
      `Finalizados hoy (${datos.terminales.length})`,
    ));
    if (datos.terminales.length === 0) {
      finalizados.appendChild(h('p', { class: 'columna__vacia' }, 'Sin pedidos no recogidos o cancelados hoy.'));
    } else {
      finalizados.appendChild(h('div', { class: 'finalizados__lista' },
        datos.terminales.map((p) => tarjetaPedido(p, true)),
      ));
    }

    actualizarCuentas();
    if (foco) {
      const objetivo = tablero.querySelector(`[data-focus-key="${foco}"]`)
        || document.querySelector(`[data-focus-key="${foco}"]`);
      objetivo?.focus();
    }
  }

  function tarjetaPedido(pedido, soloLectura) {
    const tiempos = (pedido.items || []).map((i) => i.tiempoPreparacion)
      .concat((pedido.promociones || []).flatMap((p) => (p.componentes || []).map((c) => c.tiempoPreparacion)));
    const maxTiempo = tiempos
      .sort((a, b) => (TIEMPO_ORDEN[b] ?? 0) - (TIEMPO_ORDEN[a] ?? 0))[0];

    const cuenta = pedido.estado === 'LISTO' && pedido.limiteRecogida
      ? h('div', { class: 'cuenta', dataset: { cuenta: pedido.limiteRecogida } },
        h('span', {}, 'Recoger en'),
        h('strong', { class: 'cuenta__valor' }, cuentaRegresiva(pedido.limiteRecogida)))
      : pedido.estado === 'PENDIENTE_CONFIRMACION' && pedido.confirmacionExpiraEn
        ? h('div', { class: 'cuenta cuenta--suave', dataset: { cuenta: pedido.confirmacionExpiraEn } },
          h('span', {}, 'Confirma en'),
          h('strong', { class: 'cuenta__valor' }, cuentaRegresiva(pedido.confirmacionExpiraEn)))
        : null;

    const items = (pedido.promociones || []).map((promo) =>
      h('li', { class: 'pedido-card__combo' },
        h('strong', {}, `${promo.nombrePromocion} ×${promo.cantidad}`),
        h('span', {}, ` — ${moneda(promo.precioUnitario * promo.cantidad)}`),
        (promo.componentes || []).length
          ? h('div', { class: 'muted' },
            `Incluye: ${promo.componentes.map((c) => `${c.nombreProducto} ×${c.cantidad}`).join(', ')}`)
          : null,
      )).concat((pedido.items || []).map((item) =>
      h('li', {}, `${item.cantidad}× ${item.nombreProducto}`)));

    const acciones = [];
    acciones.push(h('button', {
      class: 'btn btn--borde btn--chico',
      type: 'button',
      dataset: { focusKey: `chat-${pedido.id}` },
      onclick: () => abrirChat(pedido),
    }, pedido.mensajesNoLeidos > 0 ? `💬 Chat (${pedido.mensajesNoLeidos})` : '💬 Chat'));

    if (!soloLectura) {
      if (pedido.estado === 'PENDIENTE_CONFIRMACION') {
        acciones.push(botonEstado(pedido, 'CANCELADO', 'Cancelar', 'btn--peligro', true));
      }
      if (pedido.estado === 'EN_PREPARACION') {
        acciones.push(botonEstado(pedido, 'LISTO', 'Marcar listo', 'btn--primario', false));
        acciones.push(botonEstado(pedido, 'CANCELADO', 'Cancelar', 'btn--peligro', true));
      }
      if (pedido.estado === 'LISTO') {
        acciones.push(botonEstado(pedido, 'ENTREGADO', 'Entregar', 'btn--primario', true));
        acciones.push(botonEstado(pedido, 'NO_RECOGIDO', 'No recogido', 'btn--peligro', true));
      }
    }

    return h('article', { class: 'pedido-card', dataset: { pedido: pedido.id } },
      h('header', { class: 'pedido-card__cabecera' },
        h('strong', {}, `#${pedido.id}`),
        insigniaEstado(pedido.estado),
      ),
      h('p', { class: 'pedido-card__nombre' }, pedido.nombreUsuario || 'Estudiante'),
      items.length ? h('ul', { class: 'pedido-card__items' }, items) : null,
      h('div', { class: 'pedido-card__total' },
        h('span', {}, 'Total en efectivo'),
        h('strong', {}, moneda(pedido.total)),
      ),
      h('div', { class: 'pedido-card__meta' },
        maxTiempo ? insigniaTiempo(maxTiempo) : null,
        h('span', { class: 'muted' }, `Creado ${hora(pedido.creadoEn)}`),
        pedido.llegada
          ? h('span', { class: 'badge llegada' },
            `📍 Ya llegó (${Math.round(pedido.llegada.distanciaMetros)} m)`)
          : null,
      ),
      pedido.horaRecogida
        ? h('p', { class: 'muted' }, `Recogida solicitada: ${fechaHora(pedido.horaRecogida)}`)
        : null,
      cuenta,
      h('div', { class: 'acciones' }, acciones),
    );
  }

  function botonEstado(pedido, nuevoEstado, etiqueta, clase, confirmar) {
    const boton = h('button', {
      class: `btn ${clase} btn--chico`,
      type: 'button',
      dataset: { focusKey: `accion-${pedido.id}-${nuevoEstado}` },
    }, etiqueta);
    boton.addEventListener('click', async () => {
      if (confirmar && !window.confirm(`¿Confirmas "${etiqueta}" para el pedido #${pedido.id}? Esta acción no se puede deshacer.`)) {
        return;
      }
      boton.disabled = true;
      boton.textContent = 'Guardando…';
      try {
        await api.cambiarEstado(pedido.id, nuevoEstado);
        avisar(`Pedido #${pedido.id}: ${etiqueta.toLowerCase()}.`, 'ok');
        await cargarPedidos(false, false);
      } catch (e) {
        avisar(`Pedido #${pedido.id}: ${e.message}`, 'error');
      } finally {
        boton.disabled = false;
        boton.textContent = etiqueta;
      }
    });
    return boton;
  }

  function actualizarCuentas() {
    document.querySelectorAll('[data-cuenta]').forEach((el) => {
      const valor = el.querySelector('.cuenta__valor');
      if (!valor) return;
      valor.textContent = cuentaRegresiva(el.dataset.cuenta);
      const fin = new Date(el.dataset.cuenta).getTime();
      const urgente = !Number.isNaN(fin) && fin - Date.now() <= 5 * 60000;
      el.classList.toggle('cuenta--urgente', urgente);
    });
  }

  // ---------- QR ----------

  async function validarCodigo(codigoCrudo) {
    const codigo = String(codigoCrudo || '').trim().toUpperCase();
    resultadoQr.className = 'qr-resultado';
    if (!codigo) {
      resultadoQr.textContent = 'Escribe o pega el código del pedido.';
      resultadoQr.classList.add('qr-resultado--error');
      return;
    }
    if (!codigo.startsWith('PED-')) {
      resultadoQr.textContent = 'Ese código no pertenece a ComedorApp: debe empezar con PED-.';
      resultadoQr.classList.add('qr-resultado--error');
      return;
    }
    try {
      const pedido = await api.validarQr(codigo);
      resultadoQr.textContent = `Pedido #${pedido.id} entregado correctamente.`;
      resultadoQr.classList.add('qr-resultado--ok');
      entradaQr.value = '';
      toast(`Pedido #${pedido.id} entregado.`, 'ok');
      await cargarPedidos(false, false);
    } catch (e) {
      const mensajes = {
        ALREADY_DELIVERED: 'Ese pedido ya fue entregado.',
        QR_NOT_FOUND: 'No se encontró un pedido con ese código QR.',
        INVALID_STATE: 'El pedido no está en un estado válido para entregarse.',
      };
      resultadoQr.textContent = mensajes[e.codigo] || e.message;
      resultadoQr.classList.add('qr-resultado--error');
    }
  }

  function abrirCamara() {
    const video = h('video', { class: 'camara', autoplay: true, playsinline: true, muted: true });
    const estadoCam = h('p', { class: 'muted', role: 'status' }, 'Apunta la cámara al código QR del pedido…');
    const dialogo = h('dialog', { class: 'modal' },
      h('div', { class: 'modal__cabecera' },
        h('h2', {}, 'Escanear código QR'),
        h('button', { class: 'btn btn--fantasma', type: 'button' }, 'Cerrar'),
      ),
      video,
      estadoCam,
    );
    document.body.appendChild(dialogo);
    dialogo.querySelector('button').addEventListener('click', () => dialogo.close());

    let stream = null;
    let activo = true;
    dialogo.addEventListener('close', () => {
      activo = false;
      stream?.getTracks().forEach((t) => t.stop());
      dialogo.remove();
    });

    dialogo.showModal();
    navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false })
      .then(async (media) => {
        stream = media;
        video.srcObject = media;
        await video.play();
        const detector = new BarcodeDetector({ formats: ['qr_code'] });
        const bucle = async () => {
          if (!activo) return;
          try {
            const codigos = await detector.detect(video);
            if (codigos.length && codigos[0].rawValue) {
              const codigo = codigos[0].rawValue;
              entradaQr.value = codigo;
              dialogo.close();
              await validarCodigo(codigo);
              return;
            }
          } catch {
            // Fotograma no válido; se reintenta en el siguiente.
          }
          requestAnimationFrame(bucle);
        };
        requestAnimationFrame(bucle);
      })
      .catch(() => {
        estadoCam.textContent = 'No se pudo abrir la cámara. Usa la entrada manual del código.';
      });
  }

  // ---------- Chat ----------

  function abrirChat(pedido) {
    if (chat) cerrarChat();
    renderBloqueado = true;

    const lista = h('div', { class: 'chat-mensajes', 'aria-live': 'polite' });
    const aviso = h('p', { class: 'mensaje-error', role: 'alert' });
    const activo = EN_CURSO.includes(pedido.estado);
    const entrada = h('textarea', {
      rows: '2', maxlength: '300', placeholder: 'Escribe un mensaje…',
      'aria-label': 'Mensaje para el estudiante', disabled: !activo,
    });
    const botonEnviar = h('button', {
      class: 'btn btn--primario', type: 'submit', disabled: !activo,
    }, 'Enviar');

    const form = h('form', { class: 'chat-form' },
      entrada,
      botonEnviar,
    );

    const dialogo = h('dialog', { class: 'modal modal--chat', 'aria-labelledby': `chat-titulo-${pedido.id}` },
      h('div', { class: 'modal__cabecera' },
        h('div', {},
          h('h2', { id: `chat-titulo-${pedido.id}` }, `Chat · Pedido #${pedido.id}`),
          h('p', { class: 'muted' }, pedido.nombreUsuario || 'Estudiante'),
        ),
        h('button', { class: 'btn btn--fantasma', type: 'button' }, 'Cerrar'),
      ),
      activo
        ? null
        : h('p', { class: 'nota-solo-lectura' }, 'Este pedido ya está cerrado: la conversación es de solo lectura.'),
      lista,
      aviso,
      activo ? form : null,
    );
    document.body.appendChild(dialogo);

    const sesion = { dialogo, pedido, timer: null, lista, aviso, entrada };
    chat = sesion;

    dialogo.querySelector('.modal__cabecera button').addEventListener('click', () => dialogo.close());
    dialogo.addEventListener('close', () => {
      if (sesion.timer) clearInterval(sesion.timer);
      if (chat === sesion) chat = null;
      dialogo.remove();
      renderBloqueado = false;
      cargarPedidos(false, false);
    });

    form.addEventListener('submit', async (evento) => {
      evento.preventDefault();
      const texto = entrada.value.trim();
      aviso.textContent = '';
      if (!texto) {
        aviso.textContent = 'Escribe un mensaje.';
        return;
      }
      if (texto.length > 300) {
        aviso.textContent = 'El mensaje no puede superar los 300 caracteres.';
        return;
      }
      botonEnviar.disabled = true;
      try {
        await api.enviarMensaje(pedido.id, texto);
        entrada.value = '';
        await cargarMensajes(sesion);
      } catch (e) {
        aviso.textContent = e.message;
      } finally {
        botonEnviar.disabled = !activo;
      }
    });

    entrada.addEventListener('keydown', (evento) => {
      if (evento.key === 'Enter' && !evento.shiftKey) {
        evento.preventDefault();
        form.requestSubmit();
      }
    });

    dialogo.showModal();
    cargarMensajes(sesion);
    sesion.timer = setInterval(() => cargarMensajes(sesion), INTERVALO_CHAT);
  }

  function cerrarChat() {
    if (!chat) return;
    if (chat.timer) clearInterval(chat.timer);
    chat.dialogo.close();
  }

  async function cargarMensajes(sesion) {
    if (!sesion || !sesion.dialogo.open) return;
    try {
      const mensajes = await api.mensajes(sesion.pedido.id);
      const cercaDelFinal = sesion.lista.scrollHeight - sesion.lista.scrollTop - sesion.lista.clientHeight < 80;
      vaciar(sesion.lista);
      if (mensajes.length === 0) {
        sesion.lista.appendChild(h('p', { class: 'muted' }, 'Aún no hay mensajes en este pedido.'));
      } else {
        mensajes.forEach((mensaje) => {
          const propio = mensaje.emisorId === usuario?.id;
          sesion.lista.appendChild(h('div', { class: `burbuja ${propio ? 'burbuja--propia' : ''}` },
            h('span', { class: 'burbuja__autor' }, mensaje.nombreEmisor || 'Cafetería'),
            h('p', { class: 'burbuja__texto' }, mensaje.texto),
            h('span', { class: 'burbuja__hora' }, hora(mensaje.fecha)),
          ));
        });
      }
      if (cercaDelFinal) sesion.lista.scrollTop = sesion.lista.scrollHeight;
      sesion.aviso.textContent = '';
    } catch (e) {
      sesion.aviso.textContent = e.message;
    }
  }

  // ---------- Sonido ----------

  function reproducirAviso() {
    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return;
      const ctxAudio = new AudioCtx();
      const osc = ctxAudio.createOscillator();
      const ganancia = ctxAudio.createGain();
      osc.type = 'sine';
      osc.frequency.value = 880;
      ganancia.gain.value = 0.08;
      osc.connect(ganancia).connect(ctxAudio.destination);
      osc.start();
      osc.stop(ctxAudio.currentTime + 0.2);
    } catch {
      // El navegador puede bloquear el audio; no es crítico.
    }
  }

  // ---------- Ciclo de vida ----------

  function limpiar() {
    vivo = false;
    if (timerPedidos) clearTimeout(timerPedidos);
    if (timerCuentas) clearInterval(timerCuentas);
    if (chat) {
      if (chat.timer) clearInterval(chat.timer);
      chat.dialogo.close();
      chat = null;
    }
  }

  window.addEventListener('panel:vista-cambia', limpiar, { once: true });

  async function ciclo() {
    if (!vivo) return;
    await cargarPedidos(primeraCarga && datos.enCurso.length === 0 && datos.entregados.length === 0);
    if (!vivo) return;
    timerPedidos = setTimeout(ciclo, INTERVALO_PEDIDOS);
  }

  timerCuentas = setInterval(actualizarCuentas, 1000);
  ciclo();
}
