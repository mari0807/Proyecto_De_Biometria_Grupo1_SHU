import { logicaProxy } from "./logicaProxy.js";

/**
 * Comunicaciones del admin: avisos a uno, varios o todos los usuarios.
 */

const modal = document.querySelector("#modal-comunicaciones");
const lista = document.querySelector("#admin-com-lista");
const listaMensaje = document.querySelector("#admin-com-lista-mensaje");
const vistaNueva = document.querySelector("#admin-com-nueva");
const vistaHilo = document.querySelector("#admin-com-hilo");
const hiloAsunto = document.querySelector("#admin-com-hilo-titulo");
const hiloMeta = document.querySelector("#admin-com-meta");
const hiloMensajes = document.querySelector("#admin-com-mensajes");
const formNueva = document.querySelector("#form-admin-com-nueva");
const nuevaMensaje = document.querySelector("#admin-com-nueva-mensaje");
const bloqueSeleccion = document.querySelector("#admin-com-seleccion");
const listaUsuarios = document.querySelector("#admin-com-usuarios");
const inputId = document.querySelector("#admin-com-id");
const btnAddId = document.querySelector("#admin-com-add-id");
const btnOtra = document.querySelector("#btn-admin-com-otra");

let hilos = [];
let hiloActivo = null;
let yoId = 0;
let cacheUsuarios = [];
const seleccionados = new Set();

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

function esComunicacionAdmin(h) {
  if (String(h.alcance || "") === "todos") return true;
  return (
    String(h.alcance || "") === "usuario" &&
    Number(h.id_creador) !== Number(h.id_usuario)
  );
}

function destinoActual() {
  const elegido = formNueva?.querySelector('input[name="destino"]:checked');
  return elegido?.value || "todos";
}

function actualizarModoDestino() {
  if (!bloqueSeleccion) return;
  bloqueSeleccion.hidden = destinoActual() !== "seleccion";
}

function pintarUsuarios() {
  if (!listaUsuarios) return;
  const ids = [...seleccionados];
  if (!ids.length) {
    listaUsuarios.innerHTML = '<p class="admin-com-vacio">Todavía no hay destinatarios.</p>';
    return;
  }
  listaUsuarios.innerHTML = ids
    .map((id) => {
      const u = cacheUsuarios.find((item) => Number(item.id_usuario) === id);
      const etiqueta = u
        ? `#${id} · ${escapar(u.nombre)} ${escapar(u.apellidos)} · ${escapar(u.email)}`
        : `#${id}`;
      return `<div class="admin-com-destinatario">
        <span>${etiqueta}</span>
        <button type="button" class="button button-outline" data-quitar-usuario="${id}">Quitar</button>
      </div>`;
    })
    .join("");
}

function pintarLista() {
  if (!lista) return;
  if (!hilos.length) {
    lista.innerHTML = '<p class="admin-com-vacio">Aún no has enviado comunicaciones.</p>';
    return;
  }
  lista.innerHTML = hilos
    .map((h) => {
      const activo = hiloActivo && hiloActivo.id_hilo === h.id_hilo ? " activo" : "";
      const tipo =
        h.alcance === "todos"
          ? "Todos los usuarios"
          : `Usuario #${escapar(h.id_usuario)}`;
      const extracto = escapar(h.ultimo_extracto || "");
      return `<button type="button" class="admin-com-item${activo}" data-abrir-hilo="${h.id_hilo}">
        <b>${escapar(h.asunto)} <em class="admin-com-estado aviso">Enviada</em></b>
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

function mostrarFormulario() {
  hiloActivo = null;
  if (vistaHilo) vistaHilo.hidden = true;
  if (vistaNueva) vistaNueva.hidden = false;
  pintarLista();
}

async function cargarUsuarios() {
  const resultado = await logicaProxy.listarUsuarios();
  if (!resultado.ok) {
    cacheUsuarios = [];
    pintarUsuarios();
    return;
  }
  cacheUsuarios = (resultado.usuarios || []).filter(
    (u) => String(u.rol || "").toLowerCase() === "usuario" && u.activo !== false
  );
  pintarUsuarios();
}

async function cargarHilos() {
  const resultado = await logicaProxy.listarHilos();
  if (!resultado.ok) {
    hilos = [];
    lista.innerHTML = '<p class="admin-com-vacio">No hay comunicaciones.</p>';
    return;
  }
  hilos = (resultado.hilos || []).filter(esComunicacionAdmin);
  pintarLista();
}

async function abrirHilo(id) {
  const resultado = await logicaProxy.obtenerHilo(id);
  if (!resultado.ok) {
    mostrar(listaMensaje, resultado.mensaje || "No se pudo abrir.", false);
    return;
  }
  hiloActivo = resultado.hilo;
  if (vistaNueva) vistaNueva.hidden = true;
  if (vistaHilo) vistaHilo.hidden = false;
  hiloAsunto.textContent = resultado.hilo.asunto;
  hiloMeta.textContent =
    resultado.hilo.alcance === "todos"
      ? "Alcance: todos los usuarios"
      : `Usuario #${resultado.hilo.id_usuario}`;
  pintarMensajes(resultado.mensajes);
  pintarLista();
}

function anadirPorId() {
  const id = Number(inputId?.value || 0);
  if (!id) {
    mostrar(nuevaMensaje, "Escribe un ID de usuario válido.", false);
    return;
  }
  const usuario = cacheUsuarios.find((u) => Number(u.id_usuario) === id);
  if (!usuario) {
    mostrar(nuevaMensaje, `No hay un usuario activo con ID ${id}.`, false);
    return;
  }
  if (seleccionados.has(id)) {
    mostrar(nuevaMensaje, `El usuario #${id} ya está en la lista.`, false);
    return;
  }
  seleccionados.add(id);
  if (inputId) inputId.value = "";
  pintarUsuarios();
  const nombre = `${usuario.nombre || ""} ${usuario.apellidos || ""}`.trim();
  mostrar(nuevaMensaje, `Añadido: #${id} · ${nombre}.`, true);
  inputId?.focus();
}

export async function abrirGestionComunicaciones() {
  if (!modal) {
    console.error("No está #modal-comunicaciones en admin.html");
    window.alert("Falta el modal de comunicaciones en admin.html. Súbelo de nuevo al servidor.");
    return;
  }
  const sesion = logicaProxy.sesionActual();
  yoId = Number(sesion?.id_usuario || 0);
  seleccionados.clear();
  mostrarFormulario();
  mostrar(nuevaMensaje, "", false);
  mostrar(listaMensaje, "", false);
  formNueva?.reset();
  const radioTodos = formNueva?.querySelector('input[name="destino"][value="todos"]');
  if (radioTodos) radioTodos.checked = true;
  actualizarModoDestino();
  modal.hidden = false;
  await Promise.all([cargarUsuarios(), cargarHilos()]);
}

modal?.querySelectorAll("[data-cerrar-comunicaciones]").forEach((el) => {
  el.addEventListener("click", () => {
    if (modal) modal.hidden = true;
  });
});

formNueva?.querySelectorAll('input[name="destino"]').forEach((radio) => {
  radio.addEventListener("change", actualizarModoDestino);
});

listaUsuarios?.addEventListener("click", (evento) => {
  const boton = evento.target.closest("[data-quitar-usuario]");
  if (!boton) return;
  seleccionados.delete(Number(boton.dataset.quitarUsuario));
  pintarUsuarios();
});

btnAddId?.addEventListener("click", anadirPorId);
inputId?.addEventListener("keydown", (evento) => {
  if (evento.key === "Enter") {
    evento.preventDefault();
    anadirPorId();
  }
});

btnOtra?.addEventListener("click", () => {
  mostrarFormulario();
  mostrar(nuevaMensaje, "", false);
});

lista?.addEventListener("click", (evento) => {
  const boton = evento.target.closest("[data-abrir-hilo]");
  if (!boton) return;
  abrirHilo(Number(boton.dataset.abrirHilo));
});

formNueva?.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  const asunto = String(new FormData(formNueva).get("asunto") || "").trim();
  const cuerpo = String(new FormData(formNueva).get("cuerpo") || "").trim();
  const boton = formNueva.querySelector("button[type=submit]");
  mostrar(nuevaMensaje, "", false);

  if (!asunto || !cuerpo) {
    mostrar(nuevaMensaje, "Asunto y mensaje son obligatorios.", false);
    return;
  }

  boton.disabled = true;
  if (destinoActual() === "todos") {
    const resultado = await logicaProxy.crearHilo({
      asunto,
      cuerpo,
      alcance: "todos",
    });
    boton.disabled = false;
    if (!resultado.ok) {
      mostrar(nuevaMensaje, resultado.mensaje || "No se pudo enviar.", false);
      return;
    }
    formNueva.reset();
    const radioTodos = formNueva.querySelector('input[name="destino"][value="todos"]');
    if (radioTodos) radioTodos.checked = true;
    actualizarModoDestino();
    seleccionados.clear();
    pintarUsuarios();
    mostrar(nuevaMensaje, "Comunicación enviada a todos los usuarios.", true);
    await cargarHilos();
    if (resultado.hilo?.id_hilo) abrirHilo(resultado.hilo.id_hilo);
    return;
  }

  const ids = [...seleccionados];
  if (!ids.length) {
    boton.disabled = false;
    mostrar(nuevaMensaje, "Selecciona al menos un usuario o añádelo por ID.", false);
    return;
  }

  let ok = 0;
  let fallo = "";
  let ultimoId = 0;
  for (const id of ids) {
    const resultado = await logicaProxy.crearHilo({
      asunto,
      cuerpo,
      alcance: "usuario",
      id_usuario: id,
    });
    if (resultado.ok) {
      ok += 1;
      ultimoId = Number(resultado.hilo?.id_hilo || 0);
    } else if (!fallo) {
      fallo = resultado.mensaje || `Error con el usuario #${id}.`;
    }
  }
  boton.disabled = false;

  if (!ok) {
    mostrar(nuevaMensaje, fallo || "No se pudo enviar.", false);
    return;
  }

  formNueva.reset();
  const radioTodos = formNueva.querySelector('input[name="destino"][value="todos"]');
  if (radioTodos) radioTodos.checked = true;
  actualizarModoDestino();
  seleccionados.clear();
  pintarUsuarios();
  const extra = fallo ? ` Algunas fallaron: ${fallo}` : "";
  mostrar(
    nuevaMensaje,
    `Comunicación enviada a ${ok} usuario(s).${extra}`,
    !fallo
  );
  await cargarHilos();
  if (ultimoId) abrirHilo(ultimoId);
});

document.addEventListener("keydown", (evento) => {
  if (evento.key === "Escape" && modal && !modal.hidden) modal.hidden = true;
});
