import { logicaProxy } from "./logicaProxy.js";

/**
 * Bandeja de incidencias del admin: solo hilos abiertos por usuarios.
 */

const modal = document.querySelector("#modal-incidencias");
const lista = document.querySelector("#admin-inc-lista");
const listaMensaje = document.querySelector("#admin-inc-lista-mensaje");
const vistaNueva = document.querySelector("#admin-inc-nueva");
const vistaHilo = document.querySelector("#admin-inc-hilo");
const hiloAsunto = document.querySelector("#admin-inc-hilo-titulo");
const hiloMeta = document.querySelector("#admin-inc-meta");
const hiloMensajes = document.querySelector("#admin-inc-mensajes");
const formRespuesta = document.querySelector("#form-admin-inc-respuesta");
const respuestaMensaje = document.querySelector("#admin-inc-respuesta-mensaje");
const btnBorrar = document.querySelector("#btn-admin-borrar-inc");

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

function esIncidenciaUsuario(h) {
  return (
    String(h.alcance || "") === "usuario" &&
    Number(h.id_creador) === Number(h.id_usuario)
  );
}

function etiquetaEstado(h) {
  if (h.ultimo_autor_rol === "admin") return "Respondida";
  return "Pendiente de respuesta";
}

function claseEstado(h) {
  if (h.ultimo_autor_rol === "admin") return "respondida";
  return "pendiente";
}

function pintarLista() {
  if (!lista) return;
  if (!hilos.length) {
    lista.innerHTML = '<p class="admin-com-vacio">No hay incidencias.</p>';
    return;
  }
  lista.innerHTML = hilos
    .map((h) => {
      const activo = hiloActivo && hiloActivo.id_hilo === h.id_hilo ? " activo" : "";
      const tipo = escapar(h.autor_nombre || `Usuario #${h.id_usuario}`);
      const extracto = escapar(h.ultimo_extracto || "");
      return `<button type="button" class="admin-com-item${activo}" data-abrir-hilo="${h.id_hilo}">
        <b>${escapar(h.asunto)} <em class="admin-com-estado ${claseEstado(h)}">${etiquetaEstado(h)}</em></b>
        <span>#${escapar(h.id_usuario)} · ${tipo}${extracto ? ` · ${extracto}` : ""}</span>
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
    lista.innerHTML = '<p class="admin-com-vacio">No hay incidencias.</p>';
    return;
  }
  hilos = (resultado.hilos || []).filter(esIncidenciaUsuario);
  pintarLista();
}

async function abrirHilo(id) {
  const resultado = await logicaProxy.obtenerHilo(id);
  if (!resultado.ok) {
    mostrar(listaMensaje, resultado.mensaje || "No se pudo abrir la incidencia.", false);
    return;
  }
  hiloActivo = resultado.hilo;
  if (vistaNueva) vistaNueva.hidden = true;
  if (vistaHilo) vistaHilo.hidden = false;
  hiloAsunto.textContent = resultado.hilo.asunto;
  hiloMeta.textContent = `Usuario #${resultado.hilo.id_usuario} · ${etiquetaEstado(resultado.hilo)}`;
  pintarMensajes(resultado.mensajes);
  pintarLista();
  mostrar(respuestaMensaje, "", false);
}

export async function abrirGestionIncidencias() {
  if (!modal) {
    console.error("No está #modal-incidencias en admin.html");
    window.alert("Falta el modal de incidencias en admin.html. Súbelo de nuevo al servidor.");
    return;
  }
  const sesion = logicaProxy.sesionActual();
  yoId = Number(sesion?.id_usuario || 0);
  mostrarSeleccion();
  mostrar(respuestaMensaje, "", false);
  mostrar(listaMensaje, "", false);
  modal.hidden = false;
  await cargarHilos();

  const hash = location.hash || "";
  const query = hash.includes("?") ? hash.slice(hash.indexOf("?") + 1) : "";
  const hilo = Number(new URLSearchParams(query).get("hilo") || 0);
  if (hilo > 0) {
    await abrirHilo(hilo);
  }
}

modal?.querySelectorAll("[data-cerrar-incidencias]").forEach((el) => {
  el.addEventListener("click", () => {
    if (modal) modal.hidden = true;
  });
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
    hiloMeta.textContent = `Usuario #${resultado.hilo.id_usuario} · Respondida`;
  }
});

btnBorrar?.addEventListener("click", async () => {
  if (!hiloActivo?.id_hilo) return;
  const ok = window.confirm(
    "¿Seguro que quieres quitar esta incidencia de tu bandeja?\n\nSolo desaparecerá para ti; no se borra de la base de datos."
  );
  if (!ok) return;
  const resultado = await logicaProxy.borrarHilo(hiloActivo.id_hilo);
  if (!resultado.ok) {
    mostrar(respuestaMensaje, resultado.mensaje || "No se pudo quitar.", false);
    return;
  }
  mostrarSeleccion();
  await cargarHilos();
  mostrar(listaMensaje, "Incidencia quitada de tu bandeja.", true);
});

document.addEventListener("keydown", (evento) => {
  if (evento.key === "Escape" && modal && !modal.hidden) modal.hidden = true;
});
