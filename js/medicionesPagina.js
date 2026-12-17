import { logicaProxy } from "./logicaProxy.js";
import { actualizarLogoInicio } from "./perfilUi.js";

const params = new URLSearchParams(location.search);
const idUsuarioAdmin = Number(params.get("id_usuario") || 0) || null;
const modoAdmin = params.get("desde") === "admin" && idUsuarioAdmin;
const nombrePortador = String(params.get("nombre") || "").trim();
const volverUrl = modoAdmin ? "admin.html#actividad" : "user.html";
const optsUsuario = modoAdmin ? { idUsuario: idUsuarioAdmin } : {};

const estado = document.querySelector("#mediciones-estado");
const mensajeFiltro = document.querySelector("#mediciones-mensaje");
const vacioBloque = document.querySelector("#mediciones-vacio-bloque");
const vacioTexto = document.querySelector("#mediciones-vacio-texto");
const filtroAyuda = document.querySelector("#mediciones-filtro-ayuda");
const inputDia = document.querySelector("#mediciones-dia");
const btnAplicar = document.querySelector("#btn-aplicar");
const btnUltimoDia = document.querySelector("#btn-ultimo-dia");
const btnMesAnterior = document.querySelector("#btn-mes-anterior");
const btnMesSiguiente = document.querySelector("#btn-mes-siguiente");
const calendarioMes = document.querySelector("#calendario-mes");
const calendarioDias = document.querySelector("#calendario-dias");
const statMediciones = document.querySelector("#stat-mediciones");
const statRango = document.querySelector("#stat-rango");
const medicionesBody = document.querySelector("#mediciones-body");
const tablaVacio = document.querySelector("#mediciones-tabla-vacio");
const medicionesAyuda = document.querySelector("#mediciones-ayuda");

const MESES = [
  "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
  "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre",
];

let diasDisponibles = [];
let diasSet = new Set();
let cargando = false;
let mesVisible = null;

function mostrar(nodo, texto, ok = false) {
  if (!nodo) return;
  nodo.hidden = !texto;
  if (!texto) return;
  nodo.className = `form-message ${ok ? "ok" : "error"}`;
  nodo.textContent = texto;
}

function escapar(texto) {
  return String(texto ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function isoADma(iso) {
  const m = String(iso ?? "").match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (!m) return iso || "—";
  return `${m[3]}/${m[2]}/${m[1]}`;
}

function formatearFecha(fechaHora) {
  const texto = String(fechaHora ?? "");
  const coincide = texto.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
  if (!coincide) return texto || "sin fecha";
  const [, anio, mes, dia, hora, minuto] = coincide;
  return `${dia}/${mes}/${anio} ${hora}:${minuto} UTC`;
}

function diaSeleccionado() {
  return String(inputDia?.value || "").trim();
}

function establecerDia(iso) {
  if (!inputDia) return;
  inputDia.value = iso;
  const m = String(iso || "").match(/^(\d{4})-(\d{2})/);
  if (m) mesVisible = [Number(m[1]), Number(m[2]) - 1];
  pintarCalendario();
}

function pintarCalendario() {
  if (!calendarioDias || !calendarioMes) return;
  if (!mesVisible) {
    const base = diasDisponibles[0] || new Date().toISOString().slice(0, 10);
    const m = base.match(/^(\d{4})-(\d{2})/);
    mesVisible = m ? [Number(m[1]), Number(m[2]) - 1] : [new Date().getFullYear(), new Date().getMonth()];
  }
  const [anio, mes] = mesVisible;
  calendarioMes.textContent = `${MESES[mes]} ${anio}`;
  const primero = new Date(Date.UTC(anio, mes, 1));
  const offset = (primero.getUTCDay() + 6) % 7;
  const diasMes = new Date(Date.UTC(anio, mes + 1, 0)).getUTCDate();
  const elegido = diaSeleccionado();
  let html = "";
  for (let i = 0; i < offset; i++) html += "<span></span>";
  for (let d = 1; d <= diasMes; d++) {
    const iso = `${anio}-${String(mes + 1).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
    const clases = ["calendario-dia"];
    if (diasSet.has(iso)) clases.push("con-datos");
    if (iso === elegido) clases.push("seleccionado");
    html += `<button type="button" class="${clases.join(" ")}" data-dia="${iso}">${d}</button>`;
  }
  calendarioDias.innerHTML = html;
  calendarioDias.querySelectorAll("[data-dia]").forEach((btn) => {
    btn.addEventListener("click", () => {
      establecerDia(btn.dataset.dia);
      cargar();
    });
  });
}

function moverMes(delta) {
  if (!mesVisible) return;
  let [anio, mes] = mesVisible;
  mes += delta;
  if (mes < 0) {
    mes = 11;
    anio -= 1;
  } else if (mes > 11) {
    mes = 0;
    anio += 1;
  }
  mesVisible = [anio, mes];
  pintarCalendario();
}

function pintarTabla(mediciones) {
  medicionesBody.innerHTML = "";
  if (!mediciones.length) {
    tablaVacio.hidden = false;
    return;
  }
  tablaVacio.hidden = true;
  const fragmento = document.createDocumentFragment();
  mediciones.forEach((punto) => {
    const tr = document.createElement("tr");
    tr.innerHTML = `
      <td>${escapar(formatearFecha(punto.fecha_hora))}</td>
      <td>${escapar(punto.nombre_nodo)}</td>
      <td>${escapar(punto.contaminante)}</td>
      <td>${escapar(punto.valor)} ${escapar(punto.unidad)}</td>
      <td>${escapar(punto.categoria)}</td>`;
    fragmento.appendChild(tr);
  });
  medicionesBody.appendChild(fragmento);
}

async function cargar() {
  if (cargando) return;
  const dia = diaSeleccionado();
  if (!dia) {
    mostrar(mensajeFiltro, "Selecciona un día para ver las mediciones.");
    return;
  }
  cargando = true;
  btnAplicar.disabled = true;
  mostrar(mensajeFiltro, "");
  mostrar(estado, "Cargando mediciones…", true);
  vacioBloque.hidden = true;

  const resultado = await logicaProxy.obtenerRecorridos({ desde: dia, hasta: dia, ...optsUsuario });
  cargando = false;
  btnAplicar.disabled = false;
  if (!resultado.ok) {
    mostrar(estado, resultado.mensaje || "No se han podido cargar las mediciones.");
    return;
  }
  if (resultado.dias?.length) {
    diasDisponibles = resultado.dias;
    diasSet = new Set(resultado.dias);
    pintarCalendario();
  }

  const lista = resultado.mediciones || [];
  statMediciones.textContent = String(lista.length);
  statRango.textContent = isoADma(dia);
  medicionesAyuda.textContent = `${lista.length} medición(es) en el día seleccionado.`;
  pintarTabla(lista);

  if (!lista.length) {
    mostrar(estado, "");
    vacioTexto.textContent = "No hay mediciones para el día seleccionado.";
    vacioBloque.hidden = false;
  } else {
    mostrar(estado, "");
  }
}

btnAplicar?.addEventListener("click", async () => {
  await cargar();
  document.querySelector("#resumen")?.scrollIntoView({ behavior: "smooth", block: "start" });
});
inputDia?.addEventListener("change", () => {
  const dia = diaSeleccionado();
  if (dia) establecerDia(dia);
  cargar();
});
btnUltimoDia?.addEventListener("click", () => {
  if (!diasDisponibles.length) {
    mostrar(mensajeFiltro, "Todavía no hay días con mediciones.");
    return;
  }
  establecerDia(diasDisponibles[0]);
  cargar();
});
btnMesAnterior?.addEventListener("click", () => moverMes(-1));
btnMesSiguiente?.addEventListener("click", () => moverMes(1));

const tokenLocal = logicaProxy.sesionActual()?.token || "";
const sesion = await logicaProxy.comprobarSesion(tokenLocal);
const rol = String(sesion.usuario?.rol || "").toLowerCase();

if (rol === "admin" && !modoAdmin) {
  location.replace("admin.html#actividad");
} else if (params.get("desde") === "admin" && !idUsuarioAdmin) {
  location.replace("admin.html#actividad");
} else if (!sesion.ok && !sesion.red) {
  await logicaProxy.cerrarSesion(tokenLocal);
  location.replace("user.html");
} else if (!sesion.ok && sesion.red) {
  document.body.hidden = false;
  mostrar(estado, sesion.mensaje || "No se ha podido conectar con el servidor.");
} else if (modoAdmin && rol !== "admin") {
  location.replace("user.html");
} else {
  const usuario = { ...(sesion.usuario || logicaProxy.sesionActual() || {}) };
  document.querySelector("#volver-origen").href = volverUrl;
  const enlaceInicio = document.querySelector("#volver-inicio");
  if (enlaceInicio) enlaceInicio.href = volverUrl;
  actualizarLogoInicio(usuario);

  if (modoAdmin) {
    const titulo = document.querySelector(".page-hero h1");
    const sub = document.querySelector(".page-hero .sub");
    const kicker = document.querySelector(".page-hero .kicker");
    if (kicker) kicker.textContent = "ACTIVIDAD DE USUARIOS";
    if (titulo) titulo.textContent = nombrePortador ? `Mediciones de ${nombrePortador}` : "Mediciones del usuario";
    if (sub) sub.textContent = "Historial de mediciones del portador seleccionado.";
    document.title = `${titulo?.textContent || "Mediciones"} | QuAire`;
  }

  document.body.hidden = false;
  const resultadoDias = await logicaProxy.obtenerDiasRecorridos(optsUsuario);
  if (!resultadoDias.ok) {
    mostrar(estado, resultadoDias.mensaje || "No se han podido cargar los días.");
  } else {
    diasDisponibles = resultadoDias.dias;
    diasSet = new Set(resultadoDias.dias);
  }

  if (!diasDisponibles.length) {
    filtroAyuda.textContent = modoAdmin
      ? "Este usuario todavía no tiene mediciones."
      : "Todavía no hay días con mediciones.";
    vacioTexto.textContent = filtroAyuda.textContent;
    vacioBloque.hidden = false;
    mesVisible = [new Date().getFullYear(), new Date().getMonth()];
    pintarCalendario();
  } else {
    const masReciente = diasDisponibles[0];
    const masAntiguo = diasDisponibles[diasDisponibles.length - 1];
    inputDia.min = masAntiguo;
    inputDia.max = masReciente;
    establecerDia(masReciente);
    filtroAyuda.textContent = `Hay ${diasDisponibles.length} día(s) con mediciones.`;
    await cargar();
  }
}
