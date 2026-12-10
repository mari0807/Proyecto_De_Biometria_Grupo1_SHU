import { logicaProxy } from "./logicaProxy.js";

const modal = document.querySelector("#modal-sensores");
const tbody = document.querySelector("#nodos-tbody");
const mensaje = document.querySelector("#nodos-mensaje");
const footer = document.querySelector("#nodos-footer");
const btnAbrir = document.querySelector("#btn-gestionar-sensores");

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

function pill(estado) {
  if (estado === "activo") {
    return '<span class="pill active"><i></i> Activo</span>';
  }
  if (estado === "mantenimiento") {
    return '<span class="pill offline"><i></i> Mantenimiento</span>';
  }
  return '<span class="pill offline"><i></i> Inactivo</span>';
}

function filaHtml(nodo) {
  const tiempoClase = nodo.alerta ? ' class="danger-text"' : "";
  return `
    <tr>
      <td><b class="node-id">${escapar(nodo.nombre || `Nodo ${nodo.id_nodo}`)}</b></td>
      <td>${escapar(nodo.ubicacion || "Sin ubicación")}</td>
      <td>${escapar(nodo.portador || "—")}</td>
      <td${tiempoClase}>${escapar(nodo.tiempo_sin_comunicar || "Sin datos")}</td>
      <td>${pill(nodo.estado)}</td>
    </tr>`;
}

export async function cargarEstadoNodos() {
  if (!tbody) return;
  tbody.innerHTML = '<tr><td colspan="5">Cargando nodos…</td></tr>';
  mostrar("");

  const resultado = await logicaProxy.listarNodos();
  if (!resultado.ok) {
    tbody.innerHTML = `<tr><td colspan="5">${escapar(resultado.mensaje || "No se pudo cargar.")}</td></tr>`;
    if (footer) footer.textContent = "No se ha podido cargar el estado de la red.";
    mostrar(resultado.mensaje || "No se han podido cargar los nodos.", false);
    return;
  }

  const nodos = resultado.nodos || [];
  if (!nodos.length) {
    tbody.innerHTML = '<tr><td colspan="5">No hay nodos registrados.</td></tr>';
    if (footer) footer.textContent = "Sin nodos en la base de datos.";
    return;
  }

  tbody.innerHTML = nodos.map(filaHtml).join("");
  const inactivos = nodos.filter((n) => n.estado !== "activo").length;
  if (footer) {
    footer.textContent = `${nodos.length} nodo(s) · ${inactivos} sin conexión reciente.`;
  }
}

export function abrirEstadoNodos() {
  if (!modal) return;
  history.replaceState(null, "", "#sensores");
  modal.hidden = false;
  modal.querySelector(".admin-modal-close")?.focus();
  cargarEstadoNodos();
}

function cerrarEstadoNodos() {
  if (!modal || modal.hidden) return;
  modal.hidden = true;
  if (location.hash === "#sensores") {
    history.replaceState(null, "", "#resumen");
  }
  document.querySelectorAll(".sidebar [data-seccion]").forEach((enlace) => {
    const activo = enlace.dataset.seccion === "resumen";
    enlace.classList.toggle("active", activo);
    if (activo) enlace.setAttribute("aria-current", "page");
    else enlace.removeAttribute("aria-current");
  });
}

export function montarEstadoNodos() {
  btnAbrir?.addEventListener("click", (evento) => {
    evento.preventDefault();
    abrirEstadoNodos();
  });

  modal?.querySelectorAll("[data-cerrar-sensores]").forEach((elemento) => {
    elemento.addEventListener("click", cerrarEstadoNodos);
  });

  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape") cerrarEstadoNodos();
  });

  window.setInterval(() => {
    if (!document.hidden && modal && !modal.hidden) cargarEstadoNodos();
  }, 60000);
}
