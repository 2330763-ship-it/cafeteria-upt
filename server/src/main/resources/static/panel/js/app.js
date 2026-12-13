// Arranque del panel: sesión, login, layout y navegación entre vistas.
import { ApiPanel, ApiError } from './api.js';
import { h, vaciar, toast } from './ui.js';
import * as vistaPedidos from './views/pedidos.js';
import * as vistaMenu from './views/menu.js';
import * as vistaPromociones from './views/promociones.js';
import * as vistaResumen from './views/resumen.js';

const CLAVE_TOKEN = 'comedorPanelToken';
const CLAVE_USUARIO = 'comedorPanelUsuario';
const CLAVE_TEMA = 'comedorPanelTema';

const VISTAS = {
  pedidos: { titulo: 'Pedidos', modulo: vistaPedidos },
  menu: { titulo: 'Menú', modulo: vistaMenu },
  promociones: { titulo: 'Promociones', modulo: vistaPromociones },
  resumen: { titulo: 'Resumen', modulo: vistaResumen },
};

const app = document.getElementById('app');

const api = new ApiPanel({
  getToken: () => sessionStorage.getItem(CLAVE_TOKEN),
  onUnauthorized: () => {
    cerrarSesionLocal();
    renderLogin('Tu sesión expiró. Vuelve a iniciar sesión.');
  },
});

// ---------------- Sesión ----------------

function leerUsuario() {
  try {
    return JSON.parse(sessionStorage.getItem(CLAVE_USUARIO) || 'null');
  } catch {
    return null;
  }
}

function guardarSesion(token, usuario) {
  sessionStorage.setItem(CLAVE_TOKEN, token);
  sessionStorage.setItem(CLAVE_USUARIO, JSON.stringify(usuario));
}

function cerrarSesionLocal() {
  sessionStorage.removeItem(CLAVE_TOKEN);
  sessionStorage.removeItem(CLAVE_USUARIO);
}

// ---------------- Tema ----------------

function aplicarTemaGuardado() {
  const tema = localStorage.getItem(CLAVE_TEMA);
  if (tema === 'claro' || tema === 'oscuro') {
    document.documentElement.dataset.theme = tema;
  } else {
    delete document.documentElement.dataset.theme;
  }
}

function alternarTema() {
  const actual = document.documentElement.dataset.theme;
  const oscuroPorSistema = window.matchMedia('(prefers-color-scheme: dark)').matches;
  const esOscuro = actual ? actual === 'oscuro' : oscuroPorSistema;
  const nuevo = esOscuro ? 'claro' : 'oscuro';
  document.documentElement.dataset.theme = nuevo;
  localStorage.setItem(CLAVE_TEMA, nuevo);
  toast(nuevo === 'oscuro' ? 'Tema oscuro activado.' : 'Tema claro activado.', 'info');
}

// ---------------- Login ----------------

function renderLogin(mensajeInicial = '') {
  vaciar(app);
  app.appendChild(h('main', { class: 'login-fondo' },
    h('section', { class: 'login-card', 'aria-labelledby': 'titulo-login' },
      h('div', { class: 'marca' },
        h('span', { class: 'marca__icono', 'aria-hidden': 'true' }, '☕'),
        h('div', {},
          h('h1', { id: 'titulo-login' }, 'Panel de la cafetería'),
          h('p', { class: 'muted' }, 'ComedorApp · Colonial UPT'),
        ),
      ),
      h('p', { class: 'muted' }, 'Acceso exclusivo para el personal de la cafetería.'),
      h('form', { class: 'form', id: 'form-login', novalidate: true },
        h('label', { for: 'correo' }, 'Correo'),
        h('input', {
          id: 'correo', name: 'correo', type: 'email', autocomplete: 'username',
          required: true, placeholder: 'empleado@upt.edu.mx',
        }),
        h('label', { for: 'password' }, 'Contraseña'),
        h('input', {
          id: 'password', name: 'password', type: 'password', autocomplete: 'current-password',
          required: true, placeholder: '••••••••',
        }),
        h('p', { class: 'mensaje-error', id: 'error-login', role: 'alert' }, mensajeInicial),
        h('button', { class: 'btn btn--primario', type: 'submit', id: 'btn-login' }, 'Entrar'),
      ),
    ),
  ));

  const form = document.getElementById('form-login');
  const error = document.getElementById('error-login');
  const boton = document.getElementById('btn-login');
  document.getElementById('correo')?.focus();

  form.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const correo = form.correo.value.trim();
    const password = form.password.value;
    error.textContent = '';
    if (!correo || !password) {
      error.textContent = 'Escribe tu correo y contraseña.';
      return;
    }
    boton.disabled = true;
    boton.textContent = 'Entrando…';
    try {
      const respuesta = await api.login(correo, password);
      if (!respuesta?.usuario || respuesta.usuario.rol !== 'EMPLEADO') {
        // Un estudiante no debe entrar al panel aunque sus credenciales sean válidas.
        cerrarSesionLocal();
        error.textContent = 'Esta área es solo para el personal de la cafetería.';
        return;
      }
      guardarSesion(respuesta.token, respuesta.usuario);
      if (!location.hash) location.hash = '#/pedidos';
      renderShell();
      toast(`Bienvenido, ${respuesta.usuario.nombre}.`, 'ok');
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        error.textContent = 'Correo o contraseña incorrectos.';
      } else if (e instanceof ApiError && e.status === 0) {
        error.textContent = e.message;
      } else {
        error.textContent = e.message || 'No se pudo iniciar sesión.';
      }
    } finally {
      boton.disabled = false;
      boton.textContent = 'Entrar';
    }
  });
}

// ---------------- Layout ----------------

function renderShell() {
  const usuario = leerUsuario();
  if (!usuario) {
    renderLogin();
    return;
  }
  vaciar(app);

  const contenido = h('section', {
    class: 'contenido', id: 'contenido', tabindex: '-1', 'aria-live': 'polite',
  });

  const navBoton = (clave, etiqueta, icono) => h('a', {
    class: 'nav__item',
    href: `#/${clave}`,
    dataset: { vista: clave },
    onclick: () => {},
  }, h('span', { class: 'nav__icono', 'aria-hidden': 'true' }, icono), etiqueta);

  const barra = h('aside', { class: 'barra', 'aria-label': 'Navegación del panel' },
    h('div', { class: 'barra__marca' },
      h('span', { class: 'marca__icono', 'aria-hidden': 'true' }, '☕'),
      h('div', {},
        h('strong', {}, 'ComedorApp'),
        h('span', { class: 'muted' }, 'Panel cafetería'),
      ),
    ),
    h('nav', { class: 'nav' },
      navBoton('pedidos', 'Pedidos', '🧾'),
      navBoton('menu', 'Menú', '🍽️'),
      navBoton('promociones', 'Promociones', '🏷️'),
      navBoton('resumen', 'Resumen', '📊'),
    ),
    h('div', { class: 'barra__pie' },
      h('button', {
        class: 'btn btn--fantasma', type: 'button', id: 'btn-tema',
        title: 'Cambiar entre tema claro y oscuro',
      }, '🌓 Tema'),
    ),
  );

  const cabecera = h('header', { class: 'cabecera' },
    h('div', {},
      h('p', { class: 'muted cabecera__saludo' }, 'Sesión de personal'),
      h('strong', { id: 'nombre-empleado' }, usuario.nombre || 'Empleado'),
    ),
    h('button', {
      class: 'btn btn--borde', type: 'button', id: 'btn-salir',
    }, 'Salir'),
  );

  app.appendChild(h('div', { class: 'panel-app' },
    barra,
    h('div', { class: 'panel-principal' }, cabecera, contenido),
  ));

  document.getElementById('btn-salir').addEventListener('click', () => {
    cerrarSesionLocal();
    toast('Sesión cerrada.', 'info');
    renderLogin();
  });
  document.getElementById('btn-tema').addEventListener('click', alternarTema);

  window.removeEventListener('hashchange', renderVista);
  window.addEventListener('hashchange', renderVista);
  renderVista();
}

function claveVistaActual() {
  const clave = (location.hash || '#/pedidos').replace(/^#\/?/, '');
  return VISTAS[clave] ? clave : 'pedidos';
}

function renderVista() {
  const contenido = document.getElementById('contenido');
  if (!contenido) return;
  // Avisa a la vista anterior para que detenga polling, cámara o chat.
  window.dispatchEvent(new CustomEvent('panel:vista-cambia'));
  const clave = claveVistaActual();
  const vista = VISTAS[clave];

  document.querySelectorAll('.nav__item').forEach((item) => {
    const activa = item.dataset.vista === clave;
    item.classList.toggle('nav__item--activa', activa);
    if (activa) item.setAttribute('aria-current', 'page');
    else item.removeAttribute('aria-current');
  });

  const usuario = leerUsuario();
  vaciar(contenido);
  contenido.appendChild(h('header', { class: 'vista__cabecera' },
    h('h1', { tabindex: '-1', class: 'vista__titulo' }, vista.titulo),
  ));
  const cuerpo = h('div', { class: 'vista__cuerpo' });
  contenido.appendChild(cuerpo);
  contenido.querySelector('.vista__titulo')?.focus();

  vista.modulo.render(cuerpo, { api, usuario, toast });
}

// ---------------- Inicio ----------------

aplicarTemaGuardado();
if (sessionStorage.getItem(CLAVE_TOKEN) && leerUsuario()) {
  renderShell();
} else {
  renderLogin();
}
