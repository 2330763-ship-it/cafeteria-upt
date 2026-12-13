// Cliente de la API REST del panel. Usa el mismo JWT de la app móvil.

export class ApiError extends Error {
  constructor(status, mensaje, codigo = null) {
    super(mensaje);
    this.status = status;
    this.codigo = codigo;
  }
}

export class ApiPanel {
  /**
   * @param {object} opciones
   * @param {() => string|null} opciones.getToken
   * @param {() => void} [opciones.onUnauthorized] se llama ante un 401 con sesión
   */
  constructor({ getToken, onUnauthorized }) {
    this.getToken = getToken;
    this.onUnauthorized = onUnauthorized;
  }

  async request(path, { method = 'GET', body, auth = true } = {}) {
    const headers = { Accept: 'application/json' };
    const token = auth ? this.getToken() : null;
    if (token) headers.Authorization = `Bearer ${token}`;
    if (body !== undefined) headers['Content-Type'] = 'application/json';

    let respuesta;
    try {
      respuesta = await fetch(path, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
        credentials: 'same-origin',
      });
    } catch {
      throw new ApiError(0, 'No se pudo conectar con el servidor. Revisa tu conexión.', 'NETWORK');
    }

    if (respuesta.status === 401 && token) {
      if (this.onUnauthorized) this.onUnauthorized();
      throw new ApiError(401, 'Tu sesión expiró. Vuelve a iniciar sesión.', 'UNAUTHORIZED');
    }

    if (!respuesta.ok) {
      let mensaje = `Error ${respuesta.status}`;
      let codigo = null;
      try {
        const datos = await respuesta.json();
        if (datos && datos.error) mensaje = datos.error;
        if (datos && datos.codigo) codigo = datos.codigo;
      } catch {
        // El servidor no devolvió JSON; se conserva el mensaje genérico.
      }
      throw new ApiError(respuesta.status, mensaje, codigo);
    }

    if (respuesta.status === 204) return null;
    return respuesta.json();
  }

  // ---- Auth ----
  login(correo, password) {
    return this.request('/auth/login', {
      method: 'POST',
      body: { correo, password },
      auth: false,
    });
  }

  // ---- Pedidos (empleado) ----
  pedidos(estados = []) {
    const partes = estados.length
      ? `?${estados.map((e) => `estado=${encodeURIComponent(e)}`).join('&')}`
      : '';
    return this.request(`/empleado/pedidos${partes}`);
  }

  pedido(id) {
    return this.request(`/empleado/pedidos/${id}`);
  }

  cambiarEstado(id, estado) {
    return this.request(`/empleado/pedidos/${id}/estado`, {
      method: 'PATCH',
      body: { estado },
    });
  }

  validarQr(codigoQr) {
    return this.request('/empleado/pedidos/validar-qr', {
      method: 'POST',
      body: { codigoQr },
    });
  }

  mensajes(pedidoId) {
    return this.request(`/pedidos/${pedidoId}/mensajes`);
  }

  enviarMensaje(pedidoId, texto) {
    return this.request(`/pedidos/${pedidoId}/mensajes`, {
      method: 'POST',
      body: { texto },
    });
  }

  // ---- Menú / promociones ----
  categorias() {
    return this.request('/categorias', { auth: false });
  }

  productos() {
    return this.request('/productos', { auth: false });
  }

  crearProducto(producto) {
    return this.request('/productos', { method: 'POST', body: producto });
  }

  actualizarProducto(id, producto) {
    return this.request(`/productos/${id}`, { method: 'PUT', body: producto });
  }

  eliminarProducto(id) {
    return this.request(`/productos/${id}`, { method: 'DELETE' });
  }

  disponibilidadProducto(id, disponible) {
    return this.request(`/productos/${id}/disponibilidad`, {
      method: 'PATCH',
      body: { disponible },
    });
  }

  stockProducto(id, stock) {
    return this.request(`/productos/${id}/stock`, { method: 'PATCH', body: { stock } });
  }

  promociones() {
    return this.request('/promociones', { auth: false });
  }

  crearPromocion(promocion) {
    return this.request('/promociones', { method: 'POST', body: promocion });
  }

  actualizarPromocion(id, promocion) {
    return this.request(`/promociones/${id}`, { method: 'PUT', body: promocion });
  }

  eliminarPromocion(id) {
    return this.request(`/promociones/${id}`, { method: 'DELETE' });
  }

  // ---- Resumen ----
  resumen() {
    return this.request('/empleado/pedidos/resumen');
  }
}
