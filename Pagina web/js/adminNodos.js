import { logicaProxy } from "./logicaProxy.js?v=15";

const modal = document.querySelector("#modal-sensores");
const tbody = document.querySelector("#nodos-tbody");
const mensaje = document.querySelector("#nodos-mensaje");
const footer = document.querySelector("#nodos-footer");
const btnAbrir = document.querySelector("#btn-gestionar-sensores");
const filtroSelect = document.querySelector("#nodos-filtro");
const ordenSelect = document.querySelector("#nodos-orden");

let nodosCache = [];
let orden = "id_asc"; // id_asc | id_desc | conexion_desc | conexion_asc
let filtro = "utiles"; // utiles | todos | portador | stock | activos | inactivos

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

function tienePortador(nodo) {
  if (typeof nodo.tiene_portador === "boolean") return nodo.tiene_portador;
  const p = String(nodo.portador || "").trim();
  return p !== "" && p.toLowerCase() !== "sin portador";
}

function tieneConexion(nodo) {
  return nodo.segundos_sin_comunicar != null || Boolean(nodo.ultima_comunicacion);
}

function esStockLibre(nodo) {
  return !tienePortador(nodo) && !tieneConexion(nodo);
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

function formatearUltimaConexion(nodo) {
  const raw = nodo.ultima_comunicacion;
  if (!raw) return { fecha: "Sin conexión", relativo: "Sin datos" };
  const m = String(raw).match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
  const fecha = m ? `${m[3]}/${m[2]}/${m[1]} ${m[4]}:${m[5]}` : String(raw);
  return { fecha, relativo: nodo.tiempo_sin_comunicar || "—" };
}

function filaHtml(nodo) {
  const tiempoClase = nodo.alerta ? ' class="danger-text"' : "";
  const conexion = formatearUltimaConexion(nodo);
  const portador = tienePortador(nodo) ? nodo.portador : "Sin portador";
  return `
    <tr>
      <td>
        <b class="node-id">#${escapar(nodo.id_nodo)}</b>
        <span class="nodo-nombre">${escapar(nodo.nombre || "Sensor")}</span>
      </td>
      <td>${escapar(nodo.ubicacion || "Sin ubicación")}</td>
      <td>${escapar(portador)}</td>
      <td${tiempoClase}>
        <span class="nodo-fecha">${escapar(conexion.fecha)}</span>
        <span class="nodo-relativo">${escapar(conexion.relativo)}</span>
      </td>
      <td>${pill(nodo.estado)}</td>
    </tr>`;
}

function filtrarNodos(lista) {
  return lista.filter((n) => {
    if (filtro === "todos") return true;
    if (filtro === "utiles") return tienePortador(n) || tieneConexion(n);
    if (filtro === "portador") return tienePortador(n);
    if (filtro === "stock") return esStockLibre(n);
    if (filtro === "activos") return n.estado === "activo";
    if (filtro === "inactivos") return n.estado !== "activo";
    return true;
  });
}

function ordenarNodos(lista) {
  const copia = [...lista];
  copia.sort((a, b) => {
    if (orden === "id_asc") return a.id_nodo - b.id_nodo;
    if (orden === "id_desc") return b.id_nodo - a.id_nodo;

    const sa = a.segundos_sin_comunicar;
    const sb = b.segundos_sin_comunicar;
    // Sin conexión al final cuando ordenamos por fecha reciente primero.
    if (orden === "conexion_desc") {
      if (sa == null && sb == null) return a.id_nodo - b.id_nodo;
      if (sa == null) return 1;
      if (sb == null) return -1;
      return sa - sb; // menos segundos = conexión más reciente
    }
    // conexion_asc: más tiempo sin comunicar primero; sin datos al final
    if (sa == null && sb == null) return a.id_nodo - b.id_nodo;
    if (sa == null) return 1;
    if (sb == null) return -1;
    return sb - sa;
  });
  return copia;
}

function pintarTabla() {
  if (!tbody) return;
  const visibles = ordenarNodos(filtrarNodos(nodosCache));
  if (!visibles.length) {
    tbody.innerHTML = '<tr><td colspan="5">No hay nodos con este filtro.</td></tr>';
  } else {
    tbody.innerHTML = visibles.map(filaHtml).join("");
  }

  const total = nodosCache.length;
  const utiles = nodosCache.filter((n) => tienePortador(n) || tieneConexion(n)).length;
  const stock = nodosCache.filter(esStockLibre).length;
  const activos = nodosCache.filter((n) => n.estado === "activo").length;
  const inactivosVista = visibles.filter((n) => n.estado !== "activo").length;
  if (footer) {
    footer.textContent = `Mostrando ${visibles.length} · ${activos} activos en total · ${utiles} con uso · ${stock} stock libre · ${total} en BD`;
    if (filtro !== "todos" && inactivosVista > 0) {
      footer.textContent += ` · ${inactivosVista} inactivos en vista`;
    }
  }
  actualizarCabecerasOrden();
}

function actualizarCabecerasOrden() {
  document.querySelectorAll("#modal-sensores th[data-orden]").forEach((th) => {
    const clave = th.getAttribute("data-orden");
    th.classList.toggle("is-sorted", orden.startsWith(clave));
    const mark = th.querySelector(".sort-mark");
    if (!mark) return;
    if (orden === `${clave}_asc`) mark.textContent = "↑";
    else if (orden === `${clave}_desc`) mark.textContent = "↓";
    else mark.textContent = "";
  });
  if (ordenSelect && ordenSelect.value !== orden) ordenSelect.value = orden;
  if (filtroSelect && filtroSelect.value !== filtro) filtroSelect.value = filtro;
}

function cicloOrden(clave) {
  if (clave === "id") {
    orden = orden === "id_asc" ? "id_desc" : "id_asc";
  } else if (clave === "conexion") {
    orden = orden === "conexion_desc" ? "conexion_asc" : "conexion_desc";
  }
  pintarTabla();
}

export async function cargarEstadoNodos() {
  if (!tbody) return;
  tbody.innerHTML = '<tr><td colspan="5">Cargando nodos…</td></tr>';
  mostrar("");

  const resultado = await logicaProxy.listarNodos();
  if (!resultado.ok) {
    nodosCache = [];
    tbody.innerHTML = `<tr><td colspan="5">${escapar(resultado.mensaje || "No se pudo cargar.")}</td></tr>`;
    if (footer) footer.textContent = "No se ha podido cargar el estado de la red.";
    mostrar(resultado.mensaje || "No se han podido cargar los nodos.", false);
    return;
  }

  nodosCache = resultado.nodos || [];
  if (!nodosCache.length) {
    tbody.innerHTML = '<tr><td colspan="5">No hay nodos registrados.</td></tr>';
    if (footer) footer.textContent = "Sin nodos en la base de datos.";
    return;
  }

  pintarTabla();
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

  filtroSelect?.addEventListener("change", () => {
    filtro = filtroSelect.value || "utiles";
    pintarTabla();
  });
  ordenSelect?.addEventListener("change", () => {
    orden = ordenSelect.value || "id_asc";
    pintarTabla();
  });

  modal?.querySelectorAll("th[data-orden]").forEach((th) => {
    th.addEventListener("click", () => {
      const clave = th.getAttribute("data-orden");
      if (clave) cicloOrden(clave);
    });
  });

  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape") cerrarEstadoNodos();
  });

  window.setInterval(() => {
    if (!document.hidden && modal && !modal.hidden) cargarEstadoNodos();
  }, 60000);
}
