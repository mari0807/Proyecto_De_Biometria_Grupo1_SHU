import { logicaProxy } from "./logicaProxy.js";

/**
 * Actividad de usuarios (admin): localiza un portador por su ID
 * (útil con muchos usuarios) y abre recorridos / mediciones / sensor.
 */

const modal = document.querySelector("#modal-actividad");
const inputId = document.querySelector("#actividad-id");
const btnBuscar = document.querySelector("#actividad-buscar");
const encontrado = document.querySelector("#actividad-encontrado");
const selectHistorial = document.querySelector("#actividad-historial");
const mensaje = document.querySelector("#actividad-mensaje");
const btnAbrir = document.querySelector("#actividad-abrir");

let cacheUsuarios = [];
let usuarioElegido = null;

function mostrar(texto, ok = false) {
  if (!mensaje) return;
  mensaje.hidden = !texto;
  if (!texto) return;
  mensaje.className = `form-message ${ok ? "ok" : "error"}`;
  mensaje.textContent = texto;
}

function pintarEncontrado(usuario) {
  if (!encontrado) return;
  if (!usuario) {
    encontrado.hidden = true;
    encontrado.textContent = "";
    return;
  }
  const nombre = `${usuario.nombre || ""} ${usuario.apellidos || ""}`.trim();
  encontrado.hidden = false;
  encontrado.textContent = `Usuario #${usuario.id_usuario} · ${nombre} · ${usuario.email || ""}`;
}

function abrirModal() {
  if (modal) modal.hidden = false;
}

function cerrarModal() {
  if (modal) modal.hidden = true;
}

function buscarPorId() {
  const id = Number(inputId?.value || 0);
  usuarioElegido = null;
  pintarEncontrado(null);

  if (!id) {
    mostrar("Escribe el ID del usuario.", false);
    inputId?.focus();
    return;
  }

  const hallado = cacheUsuarios.find((u) => Number(u.id_usuario) === id) || null;
  if (!hallado) {
    mostrar(`No hay un usuario portador activo con ID ${id}.`, false);
    return;
  }

  usuarioElegido = hallado;
  pintarEncontrado(hallado);
  mostrar("Usuario encontrado.", true);
}

async function cargarUsuarios() {
  const resultado = await logicaProxy.listarUsuarios();
  if (!resultado.ok) {
    cacheUsuarios = [];
    mostrar(resultado.mensaje || "No se ha podido cargar el listado.", false);
    return;
  }

  cacheUsuarios = (resultado.usuarios || []).filter(
    (u) => String(u.rol || "").toLowerCase() === "usuario" && u.activo !== false
  );
  if (!cacheUsuarios.length) {
    mostrar("No hay usuarios portadores activos.", false);
    return;
  }
  mostrar("");
}

function abrirHistorial() {
  if (!usuarioElegido) {
    buscarPorId();
  }
  if (!usuarioElegido) return;

  const historial = selectHistorial?.value || "recorridos";
  const nombre = `${usuarioElegido.nombre || ""} ${usuarioElegido.apellidos || ""}`.trim();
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
  usuarioElegido = null;
  pintarEncontrado(null);
  if (inputId) inputId.value = "";
  mostrar("");
  await cargarUsuarios();
  inputId?.focus();
}

export function montarActividadUsuarios() {
  if (!modal) return;

  modal.querySelectorAll("[data-cerrar-actividad]").forEach((el) => {
    el.addEventListener("click", cerrarModal);
  });
  btnAbrir?.addEventListener("click", abrirHistorial);
  btnBuscar?.addEventListener("click", buscarPorId);
  inputId?.addEventListener("keydown", (evento) => {
    if (evento.key === "Enter") {
      evento.preventDefault();
      buscarPorId();
    }
  });
  inputId?.addEventListener("input", () => {
    usuarioElegido = null;
    pintarEncontrado(null);
    mostrar("");
  });
  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape" && modal && !modal.hidden) cerrarModal();
  });
}
