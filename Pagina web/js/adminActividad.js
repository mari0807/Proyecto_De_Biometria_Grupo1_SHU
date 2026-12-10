import { logicaProxy } from "./logicaProxy.js";

/**
 * Actividad de usuarios (admin): elige un portador y abre la misma pantalla
 * de recorridos que usa el usuario, pero con los datos de esa persona.
 */

const modal = document.querySelector("#modal-actividad");
const selectUsuario = document.querySelector("#actividad-usuario");
const selectHistorial = document.querySelector("#actividad-historial");
const mensaje = document.querySelector("#actividad-mensaje");
const btnAbrir = document.querySelector("#actividad-abrir");

let cacheUsuarios = [];

function mostrar(texto, ok = false) {
  if (!mensaje) return;
  mensaje.hidden = !texto;
  if (!texto) return;
  mensaje.className = `form-message ${ok ? "ok" : "error"}`;
  mensaje.textContent = texto;
}

function escapar(texto) {
  return String(texto ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function abrirModal() {
  if (modal) modal.hidden = false;
}

function cerrarModal() {
  if (modal) modal.hidden = true;
}

async function cargarUsuarios() {
  if (!selectUsuario) return;
  selectUsuario.innerHTML = '<option value="">Cargando…</option>';
  const resultado = await logicaProxy.listarUsuarios();
  if (!resultado.ok) {
    cacheUsuarios = [];
    selectUsuario.innerHTML = '<option value="">No se pudo cargar</option>';
    mostrar(resultado.mensaje || "No se ha podido cargar el listado.", false);
    return;
  }

  cacheUsuarios = (resultado.usuarios || []).filter(
    (u) => String(u.rol || "").toLowerCase() === "usuario" && u.activo !== false
  );
  if (!cacheUsuarios.length) {
    selectUsuario.innerHTML = '<option value="">No hay portadores</option>';
    mostrar("No hay usuarios portadores activos.", false);
    return;
  }

  selectUsuario.innerHTML =
    '<option value="">Elige un usuario</option>' +
    cacheUsuarios
      .map(
        (u) =>
          `<option value="${u.id_usuario}">${escapar(u.nombre)} ${escapar(u.apellidos)} · ${escapar(u.email)}</option>`
      )
      .join("");
  mostrar("");
}

function abrirHistorial() {
  const id = Number(selectUsuario?.value || 0);
  const historial = selectHistorial?.value || "recorridos";
  if (!id) {
    mostrar("Elige un usuario para continuar.", false);
    return;
  }
  const elegido = cacheUsuarios.find((u) => Number(u.id_usuario) === id);
  if (!elegido) {
    mostrar("Ese usuario no está en el listado.", false);
    return;
  }

  const nombre = `${elegido.nombre || ""} ${elegido.apellidos || ""}`.trim();
  const params = new URLSearchParams({
    desde: "admin",
    id_usuario: String(id),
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
  await cargarUsuarios();
  selectUsuario?.focus();
}

export function montarActividadUsuarios() {
  if (!modal) return;

  modal.querySelectorAll("[data-cerrar-actividad]").forEach((el) => {
    el.addEventListener("click", cerrarModal);
  });
  btnAbrir?.addEventListener("click", abrirHistorial);
  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape" && modal && !modal.hidden) cerrarModal();
  });
}
