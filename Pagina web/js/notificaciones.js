import { logicaProxy } from "./logicaProxy.js";

/**
 * Avisos dentro de la web (H30): bandeja de notificaciones del usuario.
 *
 * Las dudas/incidencias se envían desde Comunicaciones; aquí solo se reciben
 * avisos (mensaje nuevo, sensor, suscripción, etc.).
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
let botonBorrar = null;
let cargando = false;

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
          <p class="notif-subtitulo">Alertas de sensores, suscripción y mensajes nuevos en Comunicaciones</p>
        </div>
        <button type="button" class="notif-close" data-cerrar-notif aria-label="Cerrar">×</button>
      </header>
      <div class="notif-actions">
        <span class="notif-resumen" id="notif-resumen">Cargando…</span>
        <button type="button" class="notif-btn danger" id="notif-borrar">Borrar todas</button>
      </div>
      <p class="notif-error" id="notif-error" hidden></p>
      <ul class="notif-lista" id="notif-lista"></ul>
      <p class="notif-vacio" id="notif-vacio" hidden>
        No tienes avisos. Aquí aparecerán, por ejemplo, un mensaje nuevo en Comunicaciones o si se desconecta tu sensor.
      </p>
    </div>
  `;
  document.body.appendChild(modal);

  panelLista = modal.querySelector("#notif-lista");
  panelVacio = modal.querySelector("#notif-vacio");
  panelResumen = modal.querySelector("#notif-resumen");
  panelError = modal.querySelector("#notif-error");
  botonBorrar = modal.querySelector("#notif-borrar");

  modal.querySelectorAll("[data-cerrar-notif]").forEach((el) => {
    el.addEventListener("click", cerrar);
  });

  botonBorrar.addEventListener("click", borrarTodas);

  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape" && !modal.hidden) {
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
  cargar();
}

function cerrar() {
  const modal = document.getElementById(ID_MODAL);
  if (modal) {
    modal.hidden = true;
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
      return `
        <li class="notif-item ${leida ? "leida" : ""}" data-id="${aviso.id_notificacion}" role="button" tabindex="0">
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
    item.addEventListener("click", () => marcarLeida(Number(item.dataset.id)));
    item.addEventListener("keydown", (evento) => {
      if (evento.key === "Enter" || evento.key === " ") {
        evento.preventDefault();
        marcarLeida(Number(item.dataset.id));
      }
    });
  });
}

function contarSinLeer(lista) {
  return lista.filter((aviso) => !aviso.leida).length;
}

async function marcarLeida(idNotificacion) {
  if (!idNotificacion) {
    return;
  }
  const resultado = await logicaProxy.marcarNotificacionLeida(idNotificacion);
  if (!resultado.ok) {
    mostrarError(resultado.mensaje || "No se ha podido marcar el aviso.");
    return;
  }
  cargar();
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
