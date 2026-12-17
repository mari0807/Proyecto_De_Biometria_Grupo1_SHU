import { logicaProxy } from "./logicaProxy.js";

/**
 * Avisos dentro de la web (H30): bandeja de notificaciones del usuario.
 *
 * Aquí solo se reciben avisos: comunicaciones de admin, respuesta a
 * incidencia, sensor, suscripción, etc. Responder incidencias es otra pantalla.
 *
 *   GET    /api/notificaciones
 *   POST   /api/notificaciones/{id}/leida
 *   DELETE /api/notificaciones
 */

const ID_MODAL = "notif-modal";
let panelLista = null;
let panelVacio = null;
let panelResumen = null;
let panelError = null;
let panelAcciones = null;
let panelDetalle = null;
let detalleTitulo = null;
let detalleMensaje = null;
let detalleMeta = null;
let detalleIr = null;
let botonBorrar = null;
let cargando = false;
let destinoDetalle = "";

function fechaLegible(texto) {
  const valor = String(texto || "").trim();
  if (valor.length < 16) {
    return valor || "—";
  }
  const normalizada = valor.slice(0, 16).replace("T", " ");
  const [dia, hora] = normalizada.split(" ");
  const [anio, mes, d] = (dia || "").split("-");
  return `${d}/${mes}/${anio} ${hora} UTC`;
}

function escapar(texto) {
  return String(texto ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function construir() {
  if (document.getElementById(ID_MODAL)) {
    return;
  }

  const modal = document.createElement("div");
  modal.id = ID_MODAL;
  modal.className = "notif-modal";
  modal.hidden = true;
  modal.innerHTML = `
    <div class="notif-backdrop" data-cerrar-notif></div>
    <div class="notif-panel" role="dialog" aria-modal="true" aria-labelledby="notif-titulo">
      <header class="notif-head">
        <div>
          <h2 id="notif-titulo">Avisos</h2>
          <p class="notif-subtitulo">Avisos de administración, sensores, suscripción y respuestas a incidencias</p>
        </div>
        <button type="button" class="notif-close" data-cerrar-notif aria-label="Cerrar">×</button>
      </header>
      <div class="notif-actions" id="notif-acciones">
        <span class="notif-resumen" id="notif-resumen">Cargando…</span>
        <button type="button" class="notif-btn danger" id="notif-borrar">Borrar todas</button>
      </div>
      <p class="notif-error" id="notif-error" hidden></p>
      <ul class="notif-lista" id="notif-lista"></ul>
      <p class="notif-vacio" id="notif-vacio" hidden>
        No tienes avisos. Aquí aparecerán comunicaciones de la administración, respuestas a tus incidencias o alertas del sensor.
      </p>
      <div class="notif-detalle" id="notif-detalle" hidden>
        <button type="button" class="notif-btn outline" id="notif-volver">← Volver a la lista</button>
        <p class="notif-detalle-titulo" id="notif-detalle-titulo"></p>
        <p class="notif-detalle-mensaje" id="notif-detalle-mensaje"></p>
        <p class="notif-fecha" id="notif-detalle-meta"></p>
        <button type="button" class="notif-btn primary" id="notif-ir" hidden>Abrir incidencia</button>
      </div>
    </div>
  `;
  document.body.appendChild(modal);

  panelLista = modal.querySelector("#notif-lista");
  panelVacio = modal.querySelector("#notif-vacio");
  panelResumen = modal.querySelector("#notif-resumen");
  panelError = modal.querySelector("#notif-error");
  panelAcciones = modal.querySelector("#notif-acciones");
  panelDetalle = modal.querySelector("#notif-detalle");
  detalleTitulo = modal.querySelector("#notif-detalle-titulo");
  detalleMensaje = modal.querySelector("#notif-detalle-mensaje");
  detalleMeta = modal.querySelector("#notif-detalle-meta");
  detalleIr = modal.querySelector("#notif-ir");
  botonBorrar = modal.querySelector("#notif-borrar");

  modal.querySelectorAll("[data-cerrar-notif]").forEach((el) => {
    el.addEventListener("click", cerrar);
  });

  botonBorrar.addEventListener("click", borrarTodas);
  modal.querySelector("#notif-volver")?.addEventListener("click", mostrarLista);
  detalleIr?.addEventListener("click", () => {
    if (!destinoDetalle) return;
    cerrar();
    location.assign(destinoDetalle);
  });

  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape" && !modal.hidden) {
      if (panelDetalle && !panelDetalle.hidden) {
        mostrarLista();
        return;
      }
      cerrar();
    }
  });
}

function abrir() {
  construir();
  const modal = document.getElementById(ID_MODAL);
  if (!modal) {
    return;
  }
  modal.hidden = false;
  mostrarLista();
  cargar();
}

function cerrar() {
  const modal = document.getElementById(ID_MODAL);
  if (modal) {
    modal.hidden = true;
  }
  destinoDetalle = "";
}

function mostrarLista() {
  destinoDetalle = "";
  if (panelDetalle) panelDetalle.hidden = true;
  if (panelLista) panelLista.hidden = false;
  if (panelAcciones) panelAcciones.hidden = false;
  if (panelVacio && panelLista && panelLista.children.length === 0) {
    panelVacio.hidden = false;
  }
}

function mostrarDetalle({ titulo, mensaje, fecha, tipo, destino }) {
  if (!panelDetalle) return;
  if (panelLista) panelLista.hidden = true;
  if (panelVacio) panelVacio.hidden = true;
  if (panelAcciones) panelAcciones.hidden = true;
  panelDetalle.hidden = false;
  if (detalleTitulo) detalleTitulo.textContent = titulo || "Aviso";
  if (detalleMensaje) detalleMensaje.textContent = mensaje || "Sin contenido.";
  if (detalleMeta) {
    detalleMeta.textContent = [fechaLegible(fecha), tipo].filter(Boolean).join(" · ");
  }
  destinoDetalle = destino || "";
  if (detalleIr) {
    detalleIr.hidden = !destinoDetalle;
    detalleIr.textContent =
      String(logicaProxy.sesionActual()?.rol || "").toLowerCase() === "admin"
        ? "Abrir incidencia"
        : "Ver en Incidencias";
  }
}

function mostrarError(texto) {
  if (!panelError) {
    return;
  }
  panelError.textContent = texto || "";
  panelError.hidden = !texto;
}

async function cargar() {
  if (cargando || !panelLista) {
    return;
  }
  cargando = true;
  mostrarError("");
  panelResumen.textContent = "Cargando…";

  const resultado = await logicaProxy.listarNotificaciones();
  cargando = false;

  if (!resultado.ok) {
    mostrarError(resultado.mensaje || "No se han podido cargar los avisos.");
    panelLista.innerHTML = "";
    panelVacio.hidden = true;
    panelResumen.textContent = "";
    return;
  }

  pintarLista(resultado.notificaciones, resultado.sin_leer);
  actualizarContador(resultado.sin_leer);
}

function pintarLista(notificaciones, sinLeer) {
  const lista = notificaciones || [];
  panelVacio.hidden = lista.length > 0;
  botonBorrar.disabled = lista.length === 0;
  const pendientes = typeof sinLeer === "number" ? sinLeer : contarSinLeer(lista);
  panelResumen.textContent = pendientes > 0
    ? `${pendientes} sin leer`
    : "Todo leído";

  panelLista.innerHTML = lista
    .map((aviso) => {
      const leida = Boolean(aviso.leida);
      const ref = Number(aviso.id_referencia || 0);
      return `
        <li class="notif-item ${leida ? "leida" : ""}" data-id="${aviso.id_notificacion}" data-tipo="${escapar(aviso.tipo)}" data-ref="${ref || ""}" data-titulo="${escapar(aviso.titulo)}" data-mensaje="${escapar(aviso.mensaje)}" data-fecha="${escapar(aviso.fecha_creacion)}" role="button" tabindex="0">
          <span class="notif-punto" aria-hidden="true"></span>
          <div class="notif-copy">
            <p class="notif-titulo">${escapar(aviso.titulo)}</p>
            <p class="notif-mensaje">${escapar(aviso.mensaje)}</p>
            <p class="notif-fecha">${escapar(fechaLegible(aviso.fecha_creacion))} · ${escapar(aviso.tipo)}</p>
          </div>
        </li>`;
    })
    .join("");

  panelLista.querySelectorAll(".notif-item").forEach((item) => {
    const abrir = () => abrirAviso(item);
    item.addEventListener("click", abrir);
    item.addEventListener("keydown", (evento) => {
      if (evento.key === "Enter" || evento.key === " ") {
        evento.preventDefault();
        abrir();
      }
    });
  });
  mostrarLista();
}

function destinoAviso(tipo, idReferencia) {
  const sesion = logicaProxy.sesionActual();
  const esAdmin = String(sesion?.rol || "").toLowerCase() === "admin";
  const ref = Number(idReferencia || 0);
  // Solo respuestas/incidencias ofrecen ir al hilo. Los avisos de Comunicaciones
  // (tipo «aviso») se leen en el detalle, sin salir de Avisos.
  const esMensaje = tipo === "mensaje" || tipo === "incidencia";

  if (esMensaje && esAdmin) {
    return ref > 0 ? `admin.html#incidencias?hilo=${ref}` : "admin.html#incidencias";
  }
  if (esMensaje) {
    return ref > 0 ? `comunicaciones.html?hilo=${ref}` : "comunicaciones.html";
  }
  return "";
}

async function abrirAviso(item) {
  const id = Number(item?.dataset?.id || 0);
  const tipo = String(item?.dataset?.tipo || "");
  const ref = Number(item?.dataset?.ref || 0);
  const titulo = String(item?.dataset?.titulo || "");
  const mensaje = String(item?.dataset?.mensaje || "");
  const fecha = String(item?.dataset?.fecha || "");
  if (id) {
    await logicaProxy.marcarNotificacionLeida(id);
    item.classList.add("leida");
  }
  mostrarDetalle({
    titulo,
    mensaje,
    fecha,
    tipo,
    destino: destinoAviso(tipo, ref),
  });
  refrescarContador();
}

function contarSinLeer(lista) {
  return lista.filter((aviso) => !aviso.leida).length;
}

async function borrarTodas() {
  if (!window.confirm("¿Borrar todas las notificaciones?\n\nDejarán de aparecer en la lista. Esta acción no se puede deshacer.")) {
    return;
  }
  botonBorrar.disabled = true;
  const resultado = await logicaProxy.borrarNotificaciones();
  botonBorrar.disabled = false;
  if (!resultado.ok) {
    mostrarError(resultado.mensaje || "No se han podido borrar los avisos.");
    return;
  }
  cargar();
}

function actualizarContador(sinLeer) {
  document.querySelectorAll('[data-accion="notificaciones"]').forEach((boton) => {
    const total = Number(sinLeer);
    boton.textContent = "Avisos";
    if (total > 0) {
      const insignia = document.createElement("span");
      insignia.className = "notif-badge";
      insignia.textContent = String(total);
      boton.appendChild(insignia);
    }
  });
}

async function refrescarContador() {
  if (!logicaProxy.sesionActual()) {
    return;
  }
  const resultado = await logicaProxy.listarNotificaciones();
  if (resultado.ok) {
    actualizarContador(resultado.sin_leer);
  }
}

export function montarNotificaciones() {
  const botones = document.querySelectorAll('[data-accion="notificaciones"]');
  if (!botones.length) {
    return;
  }
  botones.forEach((boton) => {
    boton.disabled = false;
    boton.hidden = false;
    boton.textContent = "Avisos";
    boton.addEventListener("click", abrir);
  });

  const toggle = document.getElementById("profile-toggle");
  if (toggle) {
    toggle.addEventListener("click", refrescarContador);
  }
  window.setInterval(() => {
    if (!document.hidden) {
      refrescarContador();
    }
  }, 60000);

  construir();
  refrescarContador();
}

if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", montarNotificaciones);
} else {
  montarNotificaciones();
}
