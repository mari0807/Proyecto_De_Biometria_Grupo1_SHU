import {
  CATEGORIAS_CALIDAD,
  PERFILES_CALIDAD,
  consejoPara,
  explicacionCalibracion,
  etiquetaCategoria,
} from "./guiaCalidad.js";
import { construirConsulta } from "./filtrosMapa.js";

const CLAVE = "queaire_sesion";

function expiracionMs(token) {
  const partes = String(token).split(".");
  if (partes.length !== 3) return null;
  try {
    const base64 = partes[1].replace(/-/g, "+").replace(/_/g, "/");
    const relleno = base64 + "=".repeat((4 - (base64.length % 4)) % 4);
    const json = JSON.parse(atob(relleno));
    return typeof json.exp === "number" ? json.exp * 1000 : null;
  } catch {
    return null;
  }
}

function leerJson(texto) {
  try {
    return JSON.parse(texto);
  } catch {
    return null;
  }
}

export function crearLogicaProxy({
  fetchImpl,
  almacenamiento,
  almacenamientoPersistente,
  apiBase,
  ahora = () => Date.now(),
}) {
  let generacion = 0;
  // Igual que Android: sin «mantener» → solo temporal; con «mantener» → persistente.
  const temporal = almacenamiento;
  const persistente = almacenamientoPersistente || almacenamiento;
  let mantenerSesion = persistente !== temporal && Boolean(persistente.getItem?.(CLAVE));

  function leerDe(almacen) {
    if (!almacen) return null;
    const crudo = almacen.getItem(CLAVE);
    const sesion = leerJson(crudo);
    if (!sesion || typeof sesion.token !== "string" || !sesion.usuario) {
      if (crudo) almacen.removeItem(CLAVE);
      return null;
    }
    const expira = expiracionMs(sesion.token);
    if (expira !== null && expira <= ahora()) {
      almacen.removeItem(CLAVE);
      return null;
    }
    return sesion;
  }

  function leer() {
    const enTemporal = leerDe(temporal);
    if (enTemporal) {
      mantenerSesion = false;
      return enTemporal;
    }
    if (persistente !== temporal) {
      const enPersistente = leerDe(persistente);
      if (enPersistente) {
        mantenerSesion = true;
        return enPersistente;
      }
    }
    return null;
  }

  function borrarLocal() {
    temporal?.removeItem(CLAVE);
    if (persistente && persistente !== temporal) persistente.removeItem(CLAVE);
  }

  function guardar(sesion, mantener = mantenerSesion) {
    mantenerSesion = Boolean(mantener);
    const payload = JSON.stringify(sesion);
    if (mantenerSesion) {
      temporal?.removeItem(CLAVE);
      persistente.setItem(CLAVE, payload);
    } else {
      if (persistente && persistente !== temporal) persistente.removeItem(CLAVE);
      temporal.setItem(CLAVE, payload);
    }
  }

  async function pedir(ruta, opciones) {
    const respuesta = await fetchImpl(`${apiBase}${ruta}`, opciones);
    const datos = await respuesta.json().catch(() => ({}));
    return datos && typeof datos === "object" ? datos : {};
  }

  function resultado(datos) {
    return {
      ok: Boolean(datos.ok),
      mensaje: datos.mensaje || (datos.ok ? "" : "No se ha podido completar la operación."),
      usuario: datos.usuario || null,
      token: datos.token || "",
      obsoleta: false,
      red: false,
    };
  }

  return {
    /**
     * --------------------
     * sesionActual() --> UsuarioPublico
     * --------------------
     */
    sesionActual() {
      const sesion = leer();
      return sesion ? { ...sesion.usuario, token: sesion.token } : null;
    },

    /**
     * --------------------
     * nombre, apellidos, email, password, id_nodo --> registrar() --> ResultadoAuth
     * --------------------
     */
    async registrar(nombre, apellidos, email, password, idNodo) {
      const id = ++generacion;
      let datos;
      try {
        datos = await pedir("/api/registro", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            nombre,
            apellidos,
            email,
            password,
            id_nodo: Number(idNodo) || 0,
          }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido completar el registro.", usuario: null, token: "", obsoleta: id !== generacion, red: true };
      }
      if (id !== generacion) return { ok: false, mensaje: "", usuario: null, token: "", obsoleta: true, red: false };
      return resultado(datos);
    },

    /**
     * --------------------
     * token: Text --> confirmarCorreo() --> ResultadoAuth
     * --------------------
     */
    async confirmarCorreo(token) {
      const id = ++generacion;
      let datos;
      try {
        const q = encodeURIComponent(String(token || ""));
        datos = await pedir(`/api/confirmar-correo?token=${q}`, { method: "GET" });
      } catch {
        return { ok: false, mensaje: "No se ha podido confirmar el correo.", usuario: null, token: "", obsoleta: id !== generacion, red: true };
      }
      if (id !== generacion) return { ok: false, mensaje: "", usuario: null, token: "", obsoleta: true, red: false };
      return resultado(datos);
    },

    /**
     * --------------------
     * email: Text --> solicitarRecuperacion() --> ResultadoAuth
     * --------------------
     */
    async solicitarRecuperacion(email) {
      const id = ++generacion;
      let datos;
      try {
        datos = await pedir("/api/recuperar", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ email }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido solicitar la recuperación.", usuario: null, token: "", obsoleta: id !== generacion, red: true };
      }
      if (id !== generacion) return { ok: false, mensaje: "", usuario: null, token: "", obsoleta: true, red: false };
      return resultado(datos);
    },

    /**
     * --------------------
     * token: Text, password: Text --> restablecerPassword() --> ResultadoAuth
     * --------------------
     */
    async restablecerPassword(token, password) {
      const id = ++generacion;
      let datos;
      try {
        datos = await pedir("/api/restablecer", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ token, password }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido restablecer la contraseña.", usuario: null, token: "", obsoleta: id !== generacion, red: true };
      }
      if (id !== generacion) return { ok: false, mensaje: "", usuario: null, token: "", obsoleta: true, red: false };
      return resultado(datos);
    },

    /**
     * --------------------
     * email: Text, password: Text, mantener: B --> iniciarSesion() --> ResultadoAuth
     * --------------------
     * `mantener` (como en la app): si es true la sesión sobrevive al cerrar
     * el navegador; si no, solo dura mientras la pestaña sigue abierta.
     */
    async iniciarSesion(email, password, mantener = false) {
      const id = ++generacion;
      let datos;
      try {
        datos = await pedir("/api/login", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ email, password }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido iniciar sesión.", usuario: null, token: "", obsoleta: id !== generacion, red: true };
      }
      if (id !== generacion) return { ok: false, mensaje: "", usuario: null, token: "", obsoleta: true, red: false };
      const salida = resultado(datos);
      if (salida.ok && salida.token && salida.usuario) {
        guardar({ token: salida.token, usuario: salida.usuario }, Boolean(mantener));
      }
      return salida;
    },

    /**
     * --------------------
     * token: Text --> cerrarSesion() --> B
     * --------------------
     * Borra la credencial local antes de avisar al servidor.
     */
    async cerrarSesion(token) {
      const id = ++generacion;
      const sesion = leer();
      const credencial = typeof token === "string" && token ? token : (sesion?.token || "");
      borrarLocal();
      if (credencial) {
        try {
          await pedir("/api/logout", {
            method: "POST",
            headers: { Authorization: `Bearer ${credencial}` },
          });
        } catch {
          // La credencial local ya no está.
        }
      }
      return id === generacion;
    },

    /**
     * --------------------
     * token: Text --> comprobarSesion() --> ResultadoAuth
     * --------------------
     */
    async comprobarSesion(token) {
      const id = ++generacion;
      const credencial = token === undefined
        ? (leer()?.token || "")
        : (typeof token === "string" ? token : "");
      if (!credencial) {
        return { ok: false, mensaje: "No hay sesión.", usuario: null, token: "", obsoleta: false, red: false };
      }
      let datos;
      try {
        datos = await pedir("/api/sesion", {
          headers: { Authorization: `Bearer ${credencial}` },
        });
      } catch {
        return { ok: false, mensaje: "No se pudo comprobar la sesión.", usuario: null, token: "", obsoleta: id !== generacion, red: true };
      }
      if (id !== generacion) return { ok: false, mensaje: "", usuario: null, token: "", obsoleta: true, red: false };
      if (!datos.ok) {
        borrarLocal();
        return resultado(datos);
      }
      guardar({ token: credencial, usuario: datos.usuario });
      return { ...resultado(datos), token: credencial };
    },

    /**
     * --------------------
     * ruta: Text --> urlRecurso() --> Text
     * --------------------
     * Resuelve rutas relativas del API (p. ej. /perfiles/...) sin que la GUI conozca el host.
     */
    urlRecurso(ruta) {
      if (!ruta) return "";
      const valor = String(ruta);
      if (valor.startsWith("http") || valor.startsWith("data:")) return valor;
      return `${apiBase}${valor.startsWith("/") ? "" : "/"}${valor}`;
    },

    /**
     * --------------------
     * nombre: Text, apellidos: Text, email: Text, password: Text,
     * password_nueva: Text, foto_base64: Text --> actualizarPerfil() --> ResultadoAuth
     * --------------------
     */
    async actualizarPerfil({
      nombre,
      apellidos,
      email,
      password,
      password_nueva = "",
      foto_base64 = "",
      quitar_foto = false,
    }) {
      const id = ++generacion;
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", usuario: null, token: "", obsoleta: false, red: false };
      }
      let datos;
      try {
        datos = await pedir("/api/perfil", {
          method: "PUT",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${sesion.token}`,
          },
          body: JSON.stringify({
            nombre,
            apellidos,
            email,
            password,
            password_nueva,
            foto_base64,
            quitar_foto: Boolean(quitar_foto),
          }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido actualizar el perfil.", usuario: null, token: "", obsoleta: id !== generacion, red: true };
      }
      if (id !== generacion) return { ok: false, mensaje: "", usuario: null, token: "", obsoleta: true, red: false };
      const salida = resultado(datos);
      if (salida.ok && salida.usuario) {
        guardar({ token: sesion.token, usuario: salida.usuario });
      }
      return { ...salida, token: sesion.token };
    },

    /**
     * --------------------
     * password: Text --> borrarCuenta() --> ResultadoAuth
     * --------------------
     */
    /**
     * --------------------
     * listarUsuarios() --> { ok, mensaje, usuarios }
     * --------------------
     */
    async crearUsuarioAdmin({ nombre, apellidos, email, rol }) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", password_temporal: "", usuario: null };
      }
      let datos;
      try {
        datos = await pedir("/api/usuarios", {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${sesion.token}`,
          },
          body: JSON.stringify({ nombre, apellidos, email, rol }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido crear el usuario.", password_temporal: "", usuario: null };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        password_temporal: datos.password_temporal || "",
        usuario: datos.usuario || null,
      };
    },

    async listarUsuarios() {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", usuarios: [] };
      }
      let datos;
      try {
        datos = await pedir("/api/usuarios", {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido cargar el listado.", usuarios: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        usuarios: Array.isArray(datos.usuarios) ? datos.usuarios : [],
      };
    },

    /**
     * --------------------
     * id, datos --> actualizarUsuarioAdmin() --> ResultadoAuth
     * --------------------
     */
    async actualizarUsuarioAdmin(idUsuario, { nombre, apellidos, email, activo, rol }) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", usuario: null };
      }
      let datos;
      try {
        datos = await pedir(`/api/usuarios/${idUsuario}`, {
          method: "PUT",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${sesion.token}`,
          },
          body: JSON.stringify({ nombre, apellidos, email, activo, rol }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido actualizar el usuario.", usuario: null };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || (datos.ok ? "" : "No se ha podido actualizar el usuario."),
        usuario: datos.usuario || null,
      };
    },

    async borrarUsuarioAdmin(idUsuario) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", usuario: null };
      }
      let datos;
      try {
        datos = await pedir(`/api/usuarios/${idUsuario}`, {
          method: "DELETE",
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido borrar el usuario.", usuario: null };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        usuario: datos.usuario || null,
      };
    },

    async generarPasswordAdmin(idUsuario) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", password_temporal: "", usuario: null };
      }
      let datos;
      try {
        datos = await pedir(`/api/usuarios/${idUsuario}/password`, {
          method: "POST",
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido generar la contraseña.", password_temporal: "", usuario: null };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        password_temporal: datos.password_temporal || "",
        usuario: datos.usuario || null,
      };
    },

    async borrarCuenta(password) {
      const id = ++generacion;
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", usuario: null, token: "", obsoleta: false, red: false };
      }
      let datos;
      try {
        datos = await pedir("/api/cuenta", {
          method: "DELETE",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${sesion.token}`,
          },
          body: JSON.stringify({ password }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido borrar la cuenta.", usuario: null, token: "", obsoleta: id !== generacion, red: true };
      }
      if (id !== generacion) return { ok: false, mensaje: "", usuario: null, token: "", obsoleta: true, red: false };
      const salida = resultado(datos);
      if (salida.ok) {
        borrarLocal();
      }
      return salida;
    },

    async listarNotificaciones() {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", notificaciones: [], sin_leer: 0 };
      }
      let datos;
      try {
        datos = await pedir("/api/notificaciones", {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return {
          ok: false,
          mensaje: "No se han podido cargar los avisos.",
          notificaciones: [],
          sin_leer: 0,
        };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        notificaciones: Array.isArray(datos.notificaciones) ? datos.notificaciones : [],
        sin_leer: Number(datos.sin_leer) || 0,
      };
    },

    async marcarNotificacionLeida(idNotificacion) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión." };
      }
      try {
        const datos = await pedir(`/api/notificaciones/${idNotificacion}/leida`, {
          method: "POST",
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
        return { ok: Boolean(datos.ok), mensaje: datos.mensaje || "" };
      } catch {
        return { ok: false, mensaje: "No se ha podido marcar el aviso." };
      }
    },

    async borrarNotificaciones() {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión." };
      }
      try {
        const datos = await pedir("/api/notificaciones", {
          method: "DELETE",
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
        return { ok: Boolean(datos.ok), mensaje: datos.mensaje || "" };
      } catch {
        return { ok: false, mensaje: "No se han podido borrar los avisos." };
      }
    },

    async crearIncidencia(asunto, mensaje) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión." };
      }
      try {
        const datos = await pedir("/api/incidencias", {
          method: "POST",
          headers: {
            Authorization: `Bearer ${sesion.token}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({ asunto, mensaje }),
        });
        return { ok: Boolean(datos.ok), mensaje: datos.mensaje || "" };
      } catch {
        return { ok: false, mensaje: "No se ha podido enviar la incidencia." };
      }
    },

    async listarHilos() {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", hilos: [] };
      }
      let datos;
      try {
        datos = await pedir("/api/comunicaciones", {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se han podido cargar las comunicaciones.", hilos: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        hilos: Array.isArray(datos.hilos) ? datos.hilos : [],
      };
    },

    async obtenerHilo(idHilo) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", hilo: null, mensajes: [] };
      }
      let datos;
      try {
        datos = await pedir(`/api/comunicaciones/${idHilo}`, {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido abrir la comunicación.", hilo: null, mensajes: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        hilo: datos.hilo || null,
        mensajes: Array.isArray(datos.mensajes) ? datos.mensajes : [],
      };
    },

    async crearHilo({ asunto, cuerpo, alcance = "usuario", id_usuario = 0 } = {}) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", hilo: null, mensajes: [] };
      }
      let datos;
      try {
        datos = await pedir("/api/comunicaciones", {
          method: "POST",
          headers: {
            Authorization: `Bearer ${sesion.token}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({ asunto, cuerpo, alcance, id_usuario }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido crear la comunicación.", hilo: null, mensajes: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        hilo: datos.hilo || null,
        mensajes: Array.isArray(datos.mensajes) ? datos.mensajes : [],
      };
    },

    async responderHilo(idHilo, cuerpo) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", hilo: null, mensajes: [] };
      }
      let datos;
      try {
        datos = await pedir(`/api/comunicaciones/${idHilo}/mensajes`, {
          method: "POST",
          headers: {
            Authorization: `Bearer ${sesion.token}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({ cuerpo }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido enviar el mensaje.", hilo: null, mensajes: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        hilo: datos.hilo || null,
        mensajes: Array.isArray(datos.mensajes) ? datos.mensajes : [],
      };
    },

    async borrarHilo(idHilo) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión." };
      }
      let datos;
      try {
        datos = await pedir(`/api/comunicaciones/${idHilo}`, {
          method: "DELETE",
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido borrar la comunicación." };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
      };
    },

    /**
     * --------------------
     * filtros: Filtros --> obtenerPuntosMapa() --> { ok, mensaje, puntos }
     * --------------------
     * Puntos del mapa: exige sesión (Bearer). No lanza: informa con ok=false.
     */
    async obtenerPuntosMapa(filtros = {}) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", puntos: [] };
      }
      const consulta = construirConsulta(filtros);
      const ruta = consulta ? `/api/mapa?${consulta}` : "/api/mapa";
      let datos;
      try {
        datos = await pedir(ruta, {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido cargar el mapa.", puntos: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        puntos: Array.isArray(datos.puntos) ? datos.puntos : [],
      };
    },

    /**
     * --------------------
     * id_nodo: N --> obtenerDetalleZona() --> { ok, mensaje, zona }
     * --------------------
     * Detalle de una zona (nodo): exige sesión (Bearer).
     */
    async obtenerDetalleZona(idNodo) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", zona: null };
      }
      let datos;
      try {
        datos = await pedir(`/api/mapa/zona/${idNodo}`, {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido cargar la zona.", zona: null };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        zona: datos.zona || null,
      };
    },

    /*
     * --------------------
     * texto: Text, limite: N -->
     *   buscarUbicacionMapa() -->
     * resultado: { ok, mensaje, resultados }
     * --------------------
     * Geocodifica texto con Nominatim (OSM). Sin auth de backend.
     */
    async buscarUbicacionMapa(texto, limite = 6) {
      const q = String(texto || "").trim();
      if (q.length < 3) {
        return { ok: false, mensaje: "Escribe al menos 3 caracteres para buscar una ubicación.", resultados: [] };
      }
      let respuesta;
      try {
        const url = `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=${limite}&addressdetails=0&q=${encodeURIComponent(q)}`;
        respuesta = await fetchImpl(url, { headers: { Accept: "application/json" } });
      } catch {
        return { ok: false, mensaje: "No se ha podido buscar la ubicación. Comprueba la conexión e inténtalo de nuevo.", resultados: [] };
      }
      if (!respuesta.ok) {
        return { ok: false, mensaje: "No se ha podido buscar la ubicación. Comprueba la conexión e inténtalo de nuevo.", resultados: [] };
      }
      const datos = await respuesta.json().catch(() => []);
      const resultados = (Array.isArray(datos) ? datos : [])
        .map((d) => {
          const lat = Number(d.lat);
          const lon = Number(d.lon);
          const placeRank = Number(d.place_rank);
          const zoom = placeRank >= 20 ? 16 : placeRank >= 14 ? 14 : 12;
          return { nombre: String(d.display_name || q), lat, lon, zoom };
        })
        .filter((d) => Number.isFinite(d.lat) && Number.isFinite(d.lon));
      return { ok: true, mensaje: "", resultados };
    },

    /*
     * --------------------
     * () --> guiaCalidad() --> { categorias, perfiles, explicacion }
     * --------------------
     * Catálogo local de H35: sin red, categoria/color siguen viniendo de UMBRAL en el backend.
     */
    guiaCalidad() {
      return {
        categorias: CATEGORIAS_CALIDAD,
        perfiles: PERFILES_CALIDAD,
        explicacion: explicacionCalibracion(),
      };
    },

    /*
     * --------------------
     * categoria: Text, perfil: Text -->
     *   consejoCalidad() --> { etiqueta, consejo }
     * --------------------
     */
    consejoCalidad(categoria, perfil = "general") {
      return {
        etiqueta: etiquetaCategoria(categoria),
        consejo: consejoPara(categoria, perfil),
      };
    },

    /**
     * --------------------
     * id_estacion: N --> obtenerDetalleEstacion() --> { ok, mensaje, zona }
     * --------------------
     */
    async obtenerDetalleEstacion(idEstacion) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", zona: null };
      }
      let datos;
      try {
        datos = await pedir(`/api/mapa/estacion/${idEstacion}`, {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido cargar la estación.", zona: null };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        zona: datos.zona || null,
      };
    },

    /**
     * --------------------
     * obtenerDiasRecorridos() --> { ok, mensaje, dias }
     * --------------------
     * Días con recorridos: exige sesión (Bearer).
     */
    async obtenerDiasRecorridos({ idUsuario } = {}) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", dias: [] };
      }
      const params = new URLSearchParams();
      if (idUsuario) params.set("id_usuario", String(idUsuario));
      const sufijo = params.toString() ? `?${params.toString()}` : "";
      let datos;
      try {
        datos = await pedir(`/api/recorridos/dias${sufijo}`, {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se han podido cargar los días de recorridos.", dias: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        dias: Array.isArray(datos.dias) ? datos.dias : [],
      };
    },

    /**
     * --------------------
     * desde: Text, hasta: Text, idUsuario: N? --> obtenerRecorridos() --> { ok, mensaje, dias, desde, hasta, distancia_total_m, tramos, mediciones }
     * --------------------
     * Recorridos de un rango: exige sesión (Bearer).
     * Un admin puede pasar idUsuario para ver la actividad de un portador.
     */
    async obtenerRecorridos({ desde, hasta, idUsuario } = {}) {
      const sesion = leer();
      if (!sesion) {
        return {
          ok: false,
          mensaje: "No hay sesión.",
          dias: [],
          desde: "",
          hasta: "",
          distancia_total_m: 0,
          tramos: [],
          mediciones: [],
        };
      }
      const params = new URLSearchParams();
      if (desde) params.set("desde", desde);
      if (hasta) params.set("hasta", hasta);
      if (idUsuario) params.set("id_usuario", String(idUsuario));
      const sufijo = params.toString() ? `?${params.toString()}` : "";
      let datos;
      try {
        datos = await pedir(`/api/recorridos${sufijo}`, {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return {
          ok: false,
          mensaje: "No se han podido cargar los recorridos.",
          dias: [],
          desde: desde || "",
          hasta: hasta || "",
          distancia_total_m: 0,
          tramos: [],
          mediciones: [],
        };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        dias: Array.isArray(datos.dias) ? datos.dias : [],
        desde: datos.desde || "",
        hasta: datos.hasta || "",
        distancia_total_m: Number(datos.distancia_total_m) || 0,
        tramos: Array.isArray(datos.tramos) ? datos.tramos : [],
        mediciones: Array.isArray(datos.mediciones) ? datos.mediciones : [],
      };
    },

    /**
     * --------------------
     * idUsuario: N? --> obtenerMiSensor() --> { ok, mensaje, sensor }
     * --------------------
     */
    /**
     * --------------------
     * lat, lon, radio_km, desde, hasta --> obtenerInformeZona() --> { ok, filtros, resumen, mediciones }
     * --------------------
     * Solo admin. Mediciones dentro de un radio y rango de fechas.
     */
    async obtenerInformeZona({ lat, lon, radioKm, desde = "", hasta = "" } = {}) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión. Vuelve a iniciar sesión como admin.", filtros: null, resumen: null, mediciones: [] };
      }
      const params = new URLSearchParams();
      params.set("lat", String(lat));
      params.set("lon", String(lon));
      params.set("radio_km", String(radioKm));
      if (desde) params.set("desde", String(desde).slice(0, 16));
      if (hasta) params.set("hasta", String(hasta).slice(0, 16));
      let respuesta;
      let datos;
      try {
        respuesta = await fetchImpl(`${apiBase}/api/informes?${params.toString()}`, {
          headers: { Authorization: `Bearer ${sesion.token}`, Accept: "application/json" },
        });
        datos = await respuesta.json().catch(() => ({}));
      } catch {
        return { ok: false, mensaje: "No se ha podido contactar con el servidor de informes.", filtros: null, resumen: null, mediciones: [] };
      }
      if (!datos || typeof datos !== "object" || (!("ok" in datos) && !("mensaje" in datos))) {
        const estado = respuesta?.status ? ` (HTTP ${respuesta.status})` : "";
        return { ok: false, mensaje: `La API de informes no responde${estado}. Sube ApiInformes.php, MedicionRepositorio.php y Logica.php a Plesk.`, filtros: null, resumen: null, mediciones: [] };
      }
      if (!datos.ok && (respuesta?.status === 401 || datos.codigo === "sesion_invalida")) {
        return { ok: false, mensaje: datos.mensaje || "Sesión caducada. Cierra sesión y vuelve a entrar como admin.", filtros: null, resumen: null, mediciones: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || (datos.ok ? "Informe generado." : "No se ha podido generar el informe."),
        filtros: datos.filtros || null,
        resumen: datos.resumen || null,
        mediciones: Array.isArray(datos.mediciones) ? datos.mediciones : [],
      };
    },

    async listarNodos() {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", nodos: [] };
      }
      let datos;
      try {
        datos = await pedir("/api/nodos", {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se han podido cargar los nodos.", nodos: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        nodos: Array.isArray(datos.nodos) ? datos.nodos : [],
      };
    },

    /**
     * --------------------
     * () --> listarContaminantesAdmin() --> { ok, mensaje, contaminantes }
     * --------------------
     */
    async listarContaminantesAdmin() {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", contaminantes: [] };
      }
      let datos;
      try {
        datos = await pedir("/api/nodos/contaminantes", {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido cargar el catálogo.", contaminantes: [] };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        contaminantes: Array.isArray(datos.contaminantes) ? datos.contaminantes : [],
      };
    },

    /**
     * --------------------
     * datos --> crearNodoAdmin() --> { ok, mensaje }
     * --------------------
     */
    async crearNodoAdmin({ uuid, major, nombre, id_contaminante, id_usuario, estado, activo }) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión." };
      }
      let datos;
      try {
        datos = await pedir("/api/nodos", {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${sesion.token}`,
          },
          body: JSON.stringify({ uuid, major, nombre, id_contaminante, id_usuario, estado, activo }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido crear el sensor." };
      }
      return { ok: Boolean(datos.ok), mensaje: datos.mensaje || "" };
    },

    /**
     * --------------------
     * id, datos --> actualizarNodoAdmin() --> { ok, mensaje }
     * --------------------
     */
    async actualizarNodoAdmin(idNodo, { nombre, id_contaminante, id_usuario, estado, activo }) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión." };
      }
      let datos;
      try {
        datos = await pedir(`/api/nodos/${idNodo}`, {
          method: "PUT",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${sesion.token}`,
          },
          body: JSON.stringify({ nombre, id_contaminante, id_usuario, estado, activo }),
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido guardar el sensor." };
      }
      return { ok: Boolean(datos.ok), mensaje: datos.mensaje || "" };
    },

    /**
     * --------------------
     * id --> desactivarNodoAdmin() --> { ok, mensaje }
     * --------------------
     */
    async desactivarNodoAdmin(idNodo) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión." };
      }
      let datos;
      try {
        datos = await pedir(`/api/nodos/${idNodo}`, {
          method: "DELETE",
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido desactivar el sensor." };
      }
      return { ok: Boolean(datos.ok), mensaje: datos.mensaje || "" };
    },

    /**
     * --------------------
     * id --> eliminarMedicionAdmin() --> { ok, mensaje }
     * --------------------
     */
    async eliminarMedicionAdmin(idMedicion) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión." };
      }
      let datos;
      try {
        datos = await pedir(`/api/informes/mediciones/${idMedicion}`, {
          method: "DELETE",
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido borrar la medición." };
      }
      return { ok: Boolean(datos.ok), mensaje: datos.mensaje || "" };
    },

    async obtenerMiSensor({ idUsuario } = {}) {
      const sesion = leer();
      if (!sesion) {
        return { ok: false, mensaje: "No hay sesión.", sensor: null };
      }
      const params = new URLSearchParams();
      if (idUsuario) params.set("id_usuario", String(idUsuario));
      const sufijo = params.toString() ? `?${params.toString()}` : "";
      let datos;
      try {
        datos = await pedir(`/api/mi-sensor${sufijo}`, {
          headers: { Authorization: `Bearer ${sesion.token}` },
        });
      } catch {
        return { ok: false, mensaje: "No se ha podido consultar el sensor.", sensor: null };
      }
      return {
        ok: Boolean(datos.ok),
        mensaje: datos.mensaje || "",
        sensor: datos.sensor ?? null,
      };
    },
  };
}

function apiBasePorDefecto() {
  // En hosting (Plesk UPV, etc.) la API va en el mismo origen (/api/...).
  try {
    const host = globalThis.location?.hostname ?? "";
    if (host && host !== "localhost" && host !== "127.0.0.1") {
      return globalThis.location.origin;
    }
    // Servida por un servidor local (XAMPP): se usa la API de ese mismo
    // servidor, para que la web y la app compartan la misma BD en desarrollo.
    // Abierta como fichero (file://) no hay servidor: se usa Plesk.
    const protocolo = globalThis.location?.protocol ?? "";
    if (host && (protocolo === "http:" || protocolo === "https:")) {
      return globalThis.location.origin;
    }
  } catch (_) {
    /* Node / tests sin location */
  }
  return "https://rsanrod1.upv.edu.es";
}

export const logicaProxy = crearLogicaProxy({
  fetchImpl: (...args) => globalThis.fetch(...args),
  almacenamiento: globalThis.sessionStorage,
  almacenamientoPersistente: globalThis.localStorage,
  apiBase: apiBasePorDefecto(),
});
