import { logicaProxy } from "./logicaProxy.js";

const modal = document.querySelector("#modal-comunicaciones");
const lista = document.querySelector("#admin-com-lista");
const listaMensaje = document.querySelector("#admin-com-lista-mensaje");
const vistaNueva = document.querySelector("#admin-com-nueva");
const vistaHilo = document.querySelector("#admin-com-hilo");
const hiloAsunto = document.querySelector("#admin-com-hilo-titulo");
const hiloMeta = document.querySelector("#admin-com-meta");
const hiloMensajes = document.querySelector("#admin-com-mensajes");
const formRespuesta = document.querySelector("#form-admin-respuesta");
const respuestaMensaje = document.querySelector("#admin-respuesta-mensaje");
const btnBorrar = document.querySelector("#btn-admin-borrar-com");

let hilos = [];
let hiloActivo = null;
let yoId = 0;

function mostrar(nodo, texto, ok = false) {
  if (!nodo) return;
  nodo.hidden = !texto;
  if (!texto) return;
  nodo.className = `form-message ${ok ? "ok" : "error"}`;
  nodo.textContent = texto;
}

function escapar(texto) {
  return String(texto ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function abrir(modalEl) {
  if (modalEl) modalEl.hidden = false;
}

function cerrar(modalEl) {
  if (modalEl) modalEl.hidden = true;
}

function etiquetaEstado(h) {
  if (h.ultimo_autor_rol === "admin") return "Respondida";
  if (h.alcance === "todos") return "Enviada";
  return "Pendiente de respuesta";
}

function claseEstado(h) {
  if (h.ultimo_autor_rol === "admin") return "respondida";
  if (h.alcance === "todos") return "aviso";
  return "pendiente";
}

function pintarLista() {
  if (!lista) return;
  if (!hilos.length) {
    lista.innerHTML = '<p class="admin-com-vacio">No hay comunicaciones.</p>';
    return;
  }
  lista.innerHTML = hilos
    .map((h) => {
      const activo = hiloActivo && hiloActivo.id_hilo === h.id_hilo ? " activo" : "";
      const tipo = h.alcance === "todos" ? "Todos los usuarios" : escapar(h.autor_nombre || "Usuario");
      const estado = etiquetaEstado(h);
      const extracto = escapar(h.ultimo_extracto || "");
      return `<button type="button" class="admin-com-item${activo}" data-abrir-hilo="${h.id_hilo}">
        <b>${escapar(h.asunto)} <em class="admin-com-estado ${claseEstado(h)}">${estado}</em></b>
        <span>${tipo}${extracto ? ` · ${extracto}` : ""}</span>
      </button>`;
    })
    .join("");
}

function pintarMensajes(mensajes) {
  if (!hiloMensajes) return;
  if (!mensajes.length) {
    hiloMensajes.innerHTML = '<p class="admin-com-vacio">No hay mensajes.</p>';
    return;
  }
  hiloMensajes.innerHTML = mensajes
    .map((m) => {
      const propia = Number(m.id_autor) === yoId;
      return `<div class="admin-com-burbuja${propia ? " propia" : ""}">
        <p class="meta">${escapar(m.autor_nombre)} · ${escapar(m.autor_rol)} · ${escapar(m.creado_en)}</p>
        <p class="texto">${escapar(m.cuerpo)}</p>
      </div>`;
    })
    .join("");
}

function mostrarSeleccion() {
  hiloActivo = null;
  if (vistaHilo) vistaHilo.hidden = true;
  if (vistaNueva) vistaNueva.hidden = false;
  pintarLista();
}

async function cargarHilos() {
  const resultado = await logicaProxy.listarHilos();
  if (!resultado.ok) {
    hilos = [];
    lista.innerHTML = '<p class="admin-com-vacio">No hay comunicaciones.</p>';
    return;
  }
  hilos = Array.isArray(resultado.hilos) ? resultado.hilos : [];
  pintarLista();
}

async function abrirHilo(id) {
  const resultado = await logicaProxy.obtenerHilo(id);
  if (!resultado.ok) {
    mostrar(listaMensaje, resultado.mensaje || "No se pudo abrir la comunicación.", false);
    return;
  }
  hiloActivo = resultado.hilo;
  if (vistaNueva) vistaNueva.hidden = true;
  if (vistaHilo) vistaHilo.hidden = false;
  hiloAsunto.textContent = resultado.hilo.asunto;
  hiloMeta.textContent =
    resultado.hilo.alcance === "todos"
      ? `Alcance: todos · ${etiquetaEstado(resultado.hilo)}`
      : `Usuario #${resultado.hilo.id_usuario} · ${etiquetaEstado(resultado.hilo)}`;
  pintarMensajes(resultado.mensajes);
  pintarLista();
  mostrar(respuestaMensaje, "", false);
}

export async function abrirGestionComunicaciones() {
  if (!modal) {
    console.error("No está #modal-comunicaciones en admin.html");
    window.alert("Falta el modal de comunicaciones en admin.html. Súbelo de nuevo al servidor.");
    return;
  }
  const sesion = logicaProxy.sesionActual();
  yoId = Number(sesion?.id_usuario || 0);
  mostrarSeleccion();
  mostrar(respuestaMensaje, "", false);
  mostrar(listaMensaje, "", false);
  abrir(modal);
  await cargarHilos();
}

modal?.querySelectorAll("[data-cerrar-comunicaciones]").forEach((el) => {
  el.addEventListener("click", () => cerrar(modal));
});

lista?.addEventListener("click", (evento) => {
  const boton = evento.target.closest("[data-abrir-hilo]");
  if (!boton) return;
  abrirHilo(Number(boton.dataset.abrirHilo));
});

formRespuesta?.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  if (!hiloActivo) return;
  const cuerpo = String(new FormData(formRespuesta).get("cuerpo") || "").trim();
  const boton = formRespuesta.querySelector("button[type=submit]");
  boton.disabled = true;
  const resultado = await logicaProxy.responderHilo(hiloActivo.id_hilo, cuerpo);
  boton.disabled = false;
  if (!resultado.ok) {
    mostrar(respuestaMensaje, resultado.mensaje || "No se pudo responder.", false);
    return;
  }
  formRespuesta.reset();
  mostrar(respuestaMensaje, "Respuesta enviada con éxito.", true);
  await cargarHilos();
  pintarMensajes(resultado.mensajes);
  hiloActivo = resultado.hilo;
  if (hiloMeta && resultado.hilo) {
    hiloMeta.textContent =
      resultado.hilo.alcance === "todos"
        ? `Alcance: todos · ${etiquetaEstado({ ...resultado.hilo, ultimo_autor_rol: "admin" })}`
        : `Usuario #${resultado.hilo.id_usuario} · Respondida`;
  }
});

btnBorrar?.addEventListener("click", async () => {
  if (!hiloActivo?.id_hilo) return;
  const ok = window.confirm(
    "¿Seguro que quieres quitar esta comunicación de tu bandeja?\n\nSolo desaparecerá para ti; no se borra de la base de datos."
  );
  if (!ok) return;
  const resultado = await logicaProxy.borrarHilo(hiloActivo.id_hilo);
  if (!resultado.ok) {
    mostrar(respuestaMensaje, resultado.mensaje || "No se pudo quitar.", false);
    return;
  }
  mostrarSeleccion();
  await cargarHilos();
  mostrar(listaMensaje, "Comunicación quitada de tu bandeja.", true);
});

document.addEventListener("keydown", (evento) => {
  if (evento.key === "Escape" && modal && !modal.hidden) cerrar(modal);
});
