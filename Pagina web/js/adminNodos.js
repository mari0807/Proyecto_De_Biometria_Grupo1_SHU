import { logicaProxy } from "./logicaProxy.js?v=15";

const modal = document.querySelector("#modal-sensores");
const tbody = document.querySelector("#nodos-tbody");
const mensaje = document.querySelector("#nodos-mensaje");
const footer = document.querySelector("#nodos-footer");
const btnAbrir = document.querySelector("#btn-gestionar-sensores");
const filtroSelect = document.querySelector("#nodos-filtro");
const ordenSelect = document.querySelector("#nodos-orden");

const btnNuevo = document.querySelector("#btn-nuevo-sensor");
const modalNodo = document.querySelector("#modal-nodo");
const formNodo = document.querySelector("#form-nodo");
const nodoId = document.querySelector("#nodo-id");
const nodoUuid = document.querySelector("#nodo-uuid");
const nodoMajor = document.querySelector("#nodo-major");
const nodoNombre = document.querySelector("#nodo-nombre");
const nodoContaminante = document.querySelector("#nodo-contaminante");
const nodoUsuario = document.querySelector("#nodo-usuario");
const nodoEstado = document.querySelector("#nodo-estado");
const nodoActivo = document.querySelector("#nodo-activo");
const nodoMensaje = document.querySelector("#nodo-mensaje");
const nodoTitulo = document.querySelector("#nodo-titulo");
const nodoSub = document.querySelector("#nodo-sub");

let contaminantesCache = [];
let usuariosCache = [];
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

function mostrarNodo(texto, ok = false) {
  if (!nodoMensaje) return;
  nodoMensaje.hidden = !texto;
  if (!texto) return;
  nodoMensaje.className = `form-message ${ok ? "ok" : "error"}`;
  nodoMensaje.textContent = texto;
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
  const activo = Boolean(nodo.activo);
  return `
    <tr data-id="${escapar(nodo.id_nodo)}">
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
      <td class="nodo-acciones">
        <button type="button" class="row-action" data-editar="${escapar(nodo.id_nodo)}">Editar</button>
        ${activo ? `<button type="button" class="row-action danger" data-desactivar="${escapar(nodo.id_nodo)}">Desactivar</button>` : ""}
      </td>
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
    tbody.innerHTML = '<tr><td colspan="6">No hay nodos con este filtro.</td></tr>';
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

async function cargarCatalogos() {
  if (contaminantesCache.length && usuariosCache.length) return true;

  const [contaminantes, usuarios] = await Promise.all([
    logicaProxy.listarContaminantesAdmin(),
    logicaProxy.listarUsuarios(),
  ]);
  if (!contaminantes.ok) {
    mostrarNodo(contaminantes.mensaje || "No se ha podido cargar el catálogo.", false);
    return false;
  }

  contaminantesCache = contaminantes.contaminantes || [];
  usuariosCache = usuarios.ok ? (usuarios.usuarios || []) : [];

  if (nodoContaminante) {
    nodoContaminante.innerHTML = contaminantesCache
      .map((c) => `<option value="${c.id_contaminante}">${escapar(c.nombre)} (${escapar(c.unidad_medida)})</option>`)
      .join("");
  }
  if (nodoUsuario) {
    const opciones = usuariosCache
      .map((u) => `<option value="${u.id_usuario}">${escapar(`${u.nombre} ${u.apellidos}`.trim())} · ${escapar(u.email)}</option>`)
      .join("");
    nodoUsuario.innerHTML = `<option value="">Sin portador</option>${opciones}`;
  }

  return true;
}

async function abrirNodo(nodo = null) {
  if (!modalNodo) return;
  const catalogos = await cargarCatalogos();
  if (!catalogos) return;

  const edicion = Boolean(nodo);
  nodoId.value = edicion ? nodo.id_nodo : "";
  nodoUuid.value = edicion ? (nodo.uuid || "") : "";
  nodoMajor.value = edicion ? nodo.major : "";
  nodoUuid.disabled = edicion;
  nodoMajor.disabled = edicion;
  nodoNombre.value = edicion ? (nodo.nombre || "") : "";
  nodoContaminante.value = edicion
    ? String(nodo.id_contaminante || "")
    : String(contaminantesCache[0]?.id_contaminante ?? "");
  nodoUsuario.value = edicion && nodo.id_usuario ? String(nodo.id_usuario) : "";
  nodoEstado.value = edicion ? (nodo.estado_bd || "activo") : "activo";
  nodoActivo.checked = edicion ? Boolean(nodo.activo) : true;

  nodoTitulo.textContent = edicion ? `Editar sensor #${nodo.id_nodo}` : "Nuevo sensor";
  nodoSub.textContent = edicion
    ? "Cambia nombre, contaminante, portador o estado. UUID y major no se modifican."
    : "Registra un nodo por su identidad BLE (UUID y major).";
  mostrarNodo("");
  modalNodo.hidden = false;
  nodoNombre.focus();
}

function cerrarNodo() {
  if (!modalNodo || modalNodo.hidden) return;
  modalNodo.hidden = true;
  mostrarNodo("");
}

async function guardarNodo(evento) {
  evento.preventDefault();
  const idNodo = nodoId.value ? Number(nodoId.value) : null;
  const cuerpo = {
    nombre: nodoNombre.value.trim(),
    id_contaminante: Number(nodoContaminante.value),
    id_usuario: nodoUsuario.value ? Number(nodoUsuario.value) : null,
    estado: nodoEstado.value,
    activo: nodoActivo.checked,
  };

  if (!cuerpo.nombre) {
    mostrarNodo("El nombre es obligatorio.", false);
    return;
  }

  const resultado = idNodo
    ? await logicaProxy.actualizarNodoAdmin(idNodo, cuerpo)
    : await logicaProxy.crearNodoAdmin({
        ...cuerpo,
        uuid: nodoUuid.value.trim(),
        major: Number(nodoMajor.value),
      });

  if (!resultado.ok) {
    mostrarNodo(resultado.mensaje || "No se ha podido guardar el sensor.", false);
    return;
  }

  cerrarNodo();
  mostrar(resultado.mensaje || "Sensor guardado.", true);
  await cargarEstadoNodos();
}

async function desactivarNodo(idNodo) {
  const nodo = nodosCache.find((n) => Number(n.id_nodo) === idNodo);
  const nombre = nodo?.nombre || `#${idNodo}`;
  if (!window.confirm(`¿Desactivar el sensor "${nombre}"? Sus mediciones se conservan.`)) return;

  const resultado = await logicaProxy.desactivarNodoAdmin(idNodo);
  mostrar(resultado.mensaje || "", resultado.ok);
  if (resultado.ok) await cargarEstadoNodos();
}

export async function cargarEstadoNodos() {
  if (!tbody) return;
  tbody.innerHTML = '<tr><td colspan="6">Cargando nodos…</td></tr>';
  mostrar("");

  const resultado = await logicaProxy.listarNodos();
  if (!resultado.ok) {
    nodosCache = [];
    tbody.innerHTML = `<tr><td colspan="6">${escapar(resultado.mensaje || "No se pudo cargar.")}</td></tr>`;
    if (footer) footer.textContent = "No se ha podido cargar el estado de la red.";
    mostrar(resultado.mensaje || "No se han podido cargar los nodos.", false);
    return;
  }

  nodosCache = resultado.nodos || [];
  if (!nodosCache.length) {
    tbody.innerHTML = '<tr><td colspan="6">No hay nodos registrados.</td></tr>';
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
  cerrarNodo();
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

  btnNuevo?.addEventListener("click", () => abrirNodo(null));
  formNodo?.addEventListener("submit", guardarNodo);
  modalNodo?.querySelectorAll("[data-cerrar-nodo]").forEach((elemento) => {
    elemento.addEventListener("click", cerrarNodo);
  });

  tbody?.addEventListener("click", (evento) => {
    const editar = evento.target.closest("[data-editar]");
    if (editar) {
      const id = Number(editar.dataset.editar);
      const nodo = nodosCache.find((n) => Number(n.id_nodo) === id);
      if (nodo) abrirNodo(nodo);
      return;
    }
    const desactivar = evento.target.closest("[data-desactivar]");
    if (desactivar) {
      desactivarNodo(Number(desactivar.dataset.desactivar));
    }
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
    if (evento.key !== "Escape") return;
    if (modalNodo && !modalNodo.hidden) {
      cerrarNodo();
      return;
    }
    cerrarEstadoNodos();
  });

  window.setInterval(() => {
    if (!document.hidden && modal && !modal.hidden) cargarEstadoNodos();
  }, 60000);
}
