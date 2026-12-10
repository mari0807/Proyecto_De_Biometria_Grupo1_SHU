import { logicaProxy } from "./logicaProxy.js";

const lista = document.querySelector("#lista-hilos");
const listaMensaje = document.querySelector("#lista-mensaje");
const vistaNueva = document.querySelector("#vista-nueva");
const vistaHilo = document.querySelector("#vista-hilo");
const hiloAsunto = document.querySelector("#hilo-asunto");
const hiloMeta = document.querySelector("#hilo-meta");
const hiloMensajes = document.querySelector("#hilo-mensajes");
const formNueva = document.querySelector("#form-nueva");
const formRespuesta = document.querySelector("#form-respuesta");
const nuevaMensaje = document.querySelector("#nueva-mensaje");
const respuestaMensaje = document.querySelector("#respuesta-mensaje");
const btnNuevaOtra = document.querySelector("#btn-nueva-otra");
const btnBorrar = document.querySelector("#btn-borrar-com");

let hilos = [];
let hiloActivo = null;
let yoId = 0;
let idReciente = 0;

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

function etiquetaEstado(h) {
  if (h.ultimo_autor_rol === "admin") return "Respondida";
  if (h.alcance === "todos") return "Aviso";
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
    lista.innerHTML = '<p class="vacio">No hay comunicaciones.</p>';
    return;
  }
  lista.innerHTML = hilos
    .map((h) => {
      const activo = hiloActivo && hiloActivo.id_hilo === h.id_hilo ? " activo" : "";
      const reciente = Number(h.id_hilo) === idReciente ? " reciente" : "";
      const alcance = h.alcance === "todos" ? "Aviso general · " : "";
      return `<button type="button" class="hilo-item${activo}${reciente}" data-id="${h.id_hilo}">
        <b>${escapar(h.asunto)} <em class="estado-hilo ${claseEstado(h)}">${etiquetaEstado(h)}</em></b>
        <span>${alcance}${escapar(h.ultimo_extracto || "Sin mensajes")}</span>
      </button>`;
    })
    .join("");
}

function pintarMensajes(mensajes) {
  if (!hiloMensajes) return;
  hiloMensajes.innerHTML = mensajes
    .map((m) => {
      const propia = Number(m.id_autor) === yoId ? " propia" : "";
      return `<article class="burbuja${propia}">
        <p class="meta">${escapar(m.autor_nombre)} · ${escapar(m.autor_rol)} · ${escapar(m.creado_en)}</p>
        <p class="texto">${escapar(m.cuerpo)}</p>
      </article>`;
    })
    .join("");
  hiloMensajes.scrollTop = hiloMensajes.scrollHeight;
}

function metaHilo(hilo, mensajes = []) {
  const estado = etiquetaEstado({
    ...hilo,
    ultimo_autor_rol: mensajes.length
      ? mensajes[mensajes.length - 1].autor_rol
      : hilo.ultimo_autor_rol,
  });
  if (hilo.alcance === "todos") {
    return `Comunicación para todos · ${estado}`;
  }
  return `Tu comunicación · ${estado}`;
}

async function abrirHilo(id) {
  const resultado = await logicaProxy.obtenerHilo(id);
  if (!resultado.ok) {
    mostrar(listaMensaje, resultado.mensaje, false);
    return;
  }
  hiloActivo = {
    ...resultado.hilo,
    ultimo_autor_rol: resultado.mensajes?.length
      ? resultado.mensajes[resultado.mensajes.length - 1].autor_rol
      : resultado.hilo.ultimo_autor_rol,
  };
  vistaNueva.hidden = true;
  vistaHilo.hidden = false;
  hiloAsunto.textContent = resultado.hilo.asunto;
  hiloMeta.textContent = metaHilo(resultado.hilo, resultado.mensajes);
  pintarMensajes(resultado.mensajes);
  pintarLista();
  formRespuesta?.reset();
  mostrar(respuestaMensaje, "", false);
}

async function cargar() {
  if (lista) lista.innerHTML = '<p class="vacio">Cargando…</p>';
  let resultado;
  try {
    resultado = await Promise.race([
      logicaProxy.listarHilos(),
      new Promise((resolve) =>
        setTimeout(() => resolve({ ok: false, mensaje: "Tiempo de espera agotado.", hilos: [] }), 8000)
      ),
    ]);
  } catch {
    resultado = { ok: false, mensaje: "No se han podido cargar.", hilos: [] };
  }
  if (!resultado?.ok) {
    // No vaciar si ya había algo en pantalla (p. ej. acabas de enviar).
    if (!hilos.length && lista) {
      lista.innerHTML = '<p class="vacio">No hay comunicaciones.</p>';
    } else {
      pintarLista();
    }
    return false;
  }
  hilos = Array.isArray(resultado.hilos) ? resultado.hilos : [];
  pintarLista();
  return true;
}

function insertarHiloLocal(hilo, cuerpo) {
  if (!hilo?.id_hilo) return;
  const local = {
    ...hilo,
    ultimo_extracto: String(cuerpo || "").slice(0, 120),
    ultimo_autor_rol: "usuario",
  };
  hilos = [local, ...hilos.filter((h) => h.id_hilo !== hilo.id_hilo)];
  idReciente = Number(hilo.id_hilo);
  pintarLista();
}

lista?.addEventListener("click", (evento) => {
  const boton = evento.target.closest("[data-id]");
  if (!boton) return;
  abrirHilo(Number(boton.dataset.id));
});

btnNuevaOtra?.addEventListener("click", () => {
  hiloActivo = null;
  vistaHilo.hidden = true;
  vistaNueva.hidden = false;
  formNueva?.reset();
  mostrar(nuevaMensaje, "", false);
  pintarLista();
});

btnBorrar?.addEventListener("click", async () => {
  if (!hiloActivo?.id_hilo) return;
  const ok = window.confirm(
    "¿Seguro que quieres quitar esta comunicación de tu bandeja?\n\nSolo desaparecerá para ti; no se borra del sistema."
  );
  if (!ok) return;
  const resultado = await logicaProxy.borrarHilo(hiloActivo.id_hilo);
  if (!resultado.ok) {
    mostrar(respuestaMensaje, resultado.mensaje || "No se pudo borrar.", false);
    return;
  }
  hiloActivo = null;
  idReciente = 0;
  vistaHilo.hidden = true;
  vistaNueva.hidden = false;
  formNueva?.reset();
  await cargar();
  mostrar(nuevaMensaje, "Comunicación borrada.", true);
});

formNueva?.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  const datos = new FormData(formNueva);
  const asunto = String(datos.get("asunto") || "").trim();
  const cuerpo = String(datos.get("cuerpo") || "").trim();
  const boton = formNueva.querySelector("button[type=submit]");
  boton.disabled = true;
  const resultado = await logicaProxy.crearHilo({ asunto, cuerpo, alcance: "usuario" });
  boton.disabled = false;
  if (!resultado.ok) {
    const msg =
      resultado.mensaje === "Ruta no encontrada."
        ? "No se pudo enviar. Falta subir la API de comunicaciones al servidor."
        : resultado.mensaje || "No se pudo enviar.";
    mostrar(nuevaMensaje, msg, false);
    return;
  }
  formNueva.reset();
  hiloActivo = null;
  if (vistaHilo) vistaHilo.hidden = true;
  if (vistaNueva) vistaNueva.hidden = false;
  insertarHiloLocal(resultado.hilo, cuerpo);
  idReciente = Number(resultado.hilo?.id_hilo || idReciente);
  const cargado = await cargar();
  if (!cargado && resultado.hilo) {
    insertarHiloLocal(resultado.hilo, cuerpo);
  } else {
    idReciente = Number(resultado.hilo?.id_hilo || idReciente);
    pintarLista();
  }
  mostrar(
    nuevaMensaje,
    "¡Comunicación enviada con éxito! Queda pendiente de respuesta. Ya puedes escribir otra.",
    true
  );
  document.querySelector("#nuevo-asunto")?.focus();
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
    mostrar(respuestaMensaje, resultado.mensaje, false);
    return;
  }
  formRespuesta.reset();
  mostrar(respuestaMensaje, "Mensaje enviado.", true);
  idReciente = Number(hiloActivo.id_hilo);
  await cargar();
  pintarMensajes(resultado.mensajes);
  hiloActivo = resultado.hilo;
  if (hiloMeta && resultado.hilo) {
    hiloMeta.textContent = metaHilo(resultado.hilo, resultado.mensajes);
  }
});

try {
  const sesion = logicaProxy.sesionActual();
  if (!sesion) {
    location.replace("user.html#login");
  } else if (sesion.rol === "admin") {
    location.replace("admin.html#comunicaciones");
  } else {
    yoId = Number(sesion.id_usuario || 0);
    await cargar();
  }
} catch {
  if (lista) {
    lista.innerHTML =
      '<p class="vacio">No se han podido cargar las comunicaciones. Revisa que la API y el SQL estén subidos.</p>';
  }
  mostrar(listaMensaje, "Error al cargar comunicaciones.", false);
}
