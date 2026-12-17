import { logicaProxy } from "./logicaProxy.js";

/**
 * Actividad de usuarios (admin): un solo buscador; debajo salen
 * las coincidencias y se elige una para abrir el historial.
 */

const modal = document.querySelector("#modal-actividad");
const inputBuscar = document.querySelector("#actividad-buscar-texto");
const resultados = document.querySelector("#actividad-resultados");
const encontrado = document.querySelector("#actividad-encontrado");
const selectHistorial = document.querySelector("#actividad-historial");
const mensaje = document.querySelector("#actividad-mensaje");
const btnAbrir = document.querySelector("#actividad-abrir");

let cacheUsuarios = [];
let usuarioElegido = null;
let filtroTexto = "";

function mostrar(texto, ok = false) {
  if (!mensaje) return;
  mensaje.hidden = !texto;
  if (!texto) return;
  mensaje.className = `form-message ${ok ? "ok" : "error"}`;
  mensaje.textContent = texto;
}

function nombreCompleto(usuario) {
  return `${usuario?.nombre || ""} ${usuario?.apellidos || ""}`.trim() || "Sin nombre";
}

function compararNombre(a, b) {
  return nombreCompleto(a).localeCompare(nombreCompleto(b), "es", { sensitivity: "base" });
}

function escapar(texto) {
  return String(texto ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function textoBusqueda(usuario) {
  return `${nombreCompleto(usuario)} ${usuario?.email || ""} ${usuario?.id_usuario || ""}`.toLowerCase();
}

function usuariosFiltrados() {
  const q = filtroTexto.trim().toLowerCase();
  const base = [...cacheUsuarios].sort(compararNombre);
  if (!q) return base;
  return base.filter((u) => textoBusqueda(u).includes(q));
}

function pintarEncontrado(usuario) {
  if (!encontrado) return;
  if (!usuario) {
    encontrado.hidden = true;
    encontrado.textContent = "";
    return;
  }
  encontrado.hidden = false;
  encontrado.textContent = `Seleccionado: #${usuario.id_usuario} · ${nombreCompleto(usuario)} · ${usuario.email || ""}`;
}

function elegirUsuario(usuario) {
  usuarioElegido = usuario || null;
  if (usuarioElegido && inputBuscar) {
    inputBuscar.value = String(usuarioElegido.id_usuario);
    filtroTexto = String(usuarioElegido.id_usuario);
  }
  pintarEncontrado(usuarioElegido);
  pintarResultados();
  mostrar("");
}

function pintarResultados() {
  if (!resultados) return;

  // Con alguien elegido, la lista se oculta: abajo ya se ve quién es.
  if (usuarioElegido) {
    resultados.hidden = true;
    resultados.innerHTML = "";
    return;
  }

  resultados.hidden = false;
  const lista = usuariosFiltrados();
  if (!cacheUsuarios.length) {
    resultados.innerHTML = `<p class="actividad-vacio">No hay usuarios portadores activos.</p>`;
    return;
  }
  if (!lista.length) {
    resultados.innerHTML = `<p class="actividad-vacio">Ningún usuario coincide con la búsqueda.</p>`;
    return;
  }

  resultados.innerHTML = lista
    .map((u) => {
      const id = Number(u.id_usuario);
      return `<button type="button" class="actividad-item" role="option" aria-selected="false" data-id="${id}">
        <span class="actividad-item-nombre">${escapar(nombreCompleto(u))}</span>
        <span class="actividad-item-meta">ID ${id} · ${escapar(u.email || "")}</span>
      </button>`;
    })
    .join("");

  resultados.querySelectorAll("[data-id]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const id = Number(btn.dataset.id);
      const hallado = cacheUsuarios.find((u) => Number(u.id_usuario) === id) || null;
      elegirUsuario(hallado);
    });
  });
}

function aplicarFiltro() {
  filtroTexto = String(inputBuscar?.value || "");
  const idEscrito = filtroTexto.trim();
  // Si cambias el texto/ID, se libera la selección y vuelve la lista.
  if (usuarioElegido && idEscrito !== String(usuarioElegido.id_usuario)) {
    usuarioElegido = null;
    pintarEncontrado(null);
  }
  pintarResultados();
}

function abrirModal() {
  if (modal) modal.hidden = false;
}

function cerrarModal() {
  if (modal) modal.hidden = true;
}

async function cargarUsuarios() {
  const resultado = await logicaProxy.listarUsuarios();
  if (!resultado.ok) {
    cacheUsuarios = [];
    pintarResultados();
    mostrar(resultado.mensaje || "No se ha podido cargar el listado.", false);
    return;
  }

  cacheUsuarios = (resultado.usuarios || []).filter(
    (u) => String(u.rol || "").toLowerCase() === "usuario" && u.activo !== false
  );
  pintarResultados();
  if (!cacheUsuarios.length) {
    mostrar("No hay usuarios portadores activos.", false);
    return;
  }
  mostrar("");
}

function abrirHistorial() {
  if (!usuarioElegido) {
    const lista = usuariosFiltrados();
    if (lista.length === 1) {
      elegirUsuario(lista[0]);
    } else {
      mostrar("Elige un usuario de la lista.", false);
      return;
    }
  }
  if (!usuarioElegido) return;

  const historial = selectHistorial?.value || "recorridos";
  const nombre = nombreCompleto(usuarioElegido);
  const params = new URLSearchParams({
    desde: "admin",
    id_usuario: String(usuarioElegido.id_usuario),
    nombre,
  });
  const destino =
    historial === "mediciones"
      ? "mediciones.html"
      : historial === "sensor"
        ? "mi-sensor.html"
        : "recorridos.html";
  location.assign(`${destino}?${params.toString()}`);
}

export async function abrirActividadUsuarios() {
  abrirModal();
  filtroTexto = "";
  if (inputBuscar) inputBuscar.value = "";
  elegirUsuario(null);
  mostrar("");
  await cargarUsuarios();
  inputBuscar?.focus();
}

export function montarActividadUsuarios() {
  if (!modal) return;

  modal.querySelectorAll("[data-cerrar-actividad]").forEach((el) => {
    el.addEventListener("click", cerrarModal);
  });
  btnAbrir?.addEventListener("click", abrirHistorial);
  inputBuscar?.addEventListener("input", aplicarFiltro);
  inputBuscar?.addEventListener("keydown", (evento) => {
    if (evento.key === "Enter") {
      evento.preventDefault();
      const lista = usuariosFiltrados();
      if (lista.length === 1) elegirUsuario(lista[0]);
      else if (usuarioElegido) abrirHistorial();
    }
  });
  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape" && modal && !modal.hidden) cerrarModal();
  });
}
