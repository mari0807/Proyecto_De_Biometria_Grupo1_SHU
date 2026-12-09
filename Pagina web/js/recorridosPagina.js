import { logicaProxy } from "./logicaProxy.js";
import { actualizarLogoInicio } from "./perfilUi.js";

const params = new URLSearchParams(location.search);
const desde = params.get("desde") === "admin" ? "admin" : "user";
const volverUrl = desde === "admin" ? "admin.html" : "user.html";

const estado = document.querySelector("#recorridos-estado");
const mensajeFiltro = document.querySelector("#recorridos-mensaje");
const vacio = document.querySelector("#recorridos-vacio");
const vacioTexto = document.querySelector("#recorridos-vacio-texto");
const filtroAyuda = document.querySelector("#recorridos-filtro-ayuda");
const inputDesde = document.querySelector("#recorridos-desde");
const inputHasta = document.querySelector("#recorridos-hasta");
const formFiltros = document.querySelector("#form-filtros");
const btnAplicar = document.querySelector("#btn-aplicar");
const btnUltimoDia = document.querySelector("#btn-ultimo-dia");
const btnUltimos7 = document.querySelector("#btn-ultimos-7");
const statDistancia = document.querySelector("#stat-distancia");
const statTramos = document.querySelector("#stat-tramos");
const statMediciones = document.querySelector("#stat-mediciones");
const statRango = document.querySelector("#stat-rango");
const medicionesBody = document.querySelector("#mediciones-body");
const medicionesVacio = document.querySelector("#mediciones-vacio");
const mapaAyuda = document.querySelector("#mapa-ayuda");
const medicionesAyuda = document.querySelector("#mediciones-ayuda");

const COLORES_TRAMO = ["#198db1", "#155b91", "#70b83e", "#edae35", "#e26571", "#8e6fb3"];
const COLOR_PUNTO = "#e26571";

let mapa = null;
let capaRecorridos = null;
let diasDisponibles = [];
let cargando = false;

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
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function formatearFecha(fechaHora) {
  const texto = String(fechaHora ?? "");
  const coincide = texto.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
  if (!coincide) return texto || "sin fecha";
  const [, anio, mes, dia, hora, minuto] = coincide;
  return `${dia}/${mes}/${anio} ${hora}:${minuto} UTC`;
}

function formatearDistancia(metros) {
  const valor = Number(metros) || 0;
  if (valor < 1000) return `${Math.round(valor)} m`;
  return `${(valor / 1000).toFixed(2).replace(/\.00$/, "")} km`;
}

function formatearRango(desdeValor, hastaValor) {
  if (!desdeValor && !hastaValor) return "—";
  if (desdeValor === hastaValor) return formatearFecha(desdeValor).replace(/\d{2}:\d{2} UTC$/, "");
  return `${desdeValor || "…"} — ${hastaValor || "…"}`;
}

function puntosValidos(puntos) {
  if (!Array.isArray(puntos)) return [];
  return puntos
    .map((punto) => [Number(punto.latitud), Number(punto.longitud)])
    .filter(([latitud, longitud]) => Number.isFinite(latitud) && Number.isFinite(longitud));
}

function crearMapa() {
  const contenedor = document.querySelector("#recorridos-canvas");
  if (!contenedor || !globalThis.L) return;
  mapa = globalThis.L.map(contenedor, { scrollWheelZoom: true }).setView([38.9748, -0.1745], 13);
  globalThis.L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
    maxZoom: 19,
    attribution: "&copy; OpenStreetMap",
  }).addTo(mapa);
}

function pintarMapa(tramos, mediciones) {
  if (!mapa || !globalThis.L) return;
  if (capaRecorridos) mapa.removeLayer(capaRecorridos);
  capaRecorridos = globalThis.L.layerGroup().addTo(mapa);

  const limites = [];
  tramos.forEach((tramo, indice) => {
    const coords = puntosValidos(tramo.puntos);
    if (!coords.length) return;
    const color = COLORES_TRAMO[indice % COLORES_TRAMO.length];
    globalThis.L.polyline(coords, { color, weight: 4, opacity: 0.9 }).addTo(capaRecorridos);
    limites.push(...coords);
  });

  mediciones.forEach((punto) => {
    const coords = puntosValidos([punto])[0];
    if (!coords) return;
    const tooltip = `<b>${escapar(punto.nombre_nodo)}</b><br>${formatearFecha(punto.fecha_hora)}<br>${escapar(punto.contaminante)}: ${escapar(punto.valor)} ${escapar(punto.unidad)}`;
    globalThis.L.circleMarker(coords, {
      radius: 7,
      color: "#ffffff",
      weight: 2,
      fillColor: punto.color || COLOR_PUNTO,
      fillOpacity: 1,
    }).bindTooltip(tooltip).addTo(capaRecorridos);
    limites.push(coords);
  });

  if (limites.length) mapa.fitBounds(globalThis.L.latLngBounds(limites).pad(0.15));
  else mapa.setView([38.9748, -0.1745], 13);
}

function pintarMediciones(mediciones) {
  medicionesBody.innerHTML = "";
  if (!mediciones.length) {
    medicionesVacio.hidden = false;
    return;
  }
  medicionesVacio.hidden = true;
  const fragmento = document.createDocumentFragment();
  mediciones.forEach((punto) => {
    const fila = document.createElement("tr");
    const celdas = [
      formatearFecha(punto.fecha_hora),
      punto.nombre_nodo || `Nodo ${punto.id_nodo ?? ""}`.trim(),
      punto.contaminante || "—",
      `${punto.valor ?? "—"}${punto.unidad ? ` ${punto.unidad}` : ""}`,
      punto.latitud !== null && punto.longitud !== null && punto.latitud !== undefined && punto.longitud !== undefined
        ? `${Number(punto.latitud).toFixed(5)}, ${Number(punto.longitud).toFixed(5)}`
        : "—",
    ];
    celdas.forEach((contenido, indice) => {
      const celda = document.createElement("td");
      if (indice === 2 && punto.color) {
        const etiqueta = document.createElement("span");
        etiqueta.className = "medicion-contaminante";
        etiqueta.style.setProperty("--color-medicion", punto.color);
        etiqueta.textContent = contenido;
        celda.appendChild(etiqueta);
      } else {
        celda.textContent = contenido;
      }
      fila.appendChild(celda);
    });
    fragmento.appendChild(fila);
  });
  medicionesBody.appendChild(fragmento);
}

function pintarResumen(resultado) {
  statDistancia.textContent = formatearDistancia(resultado.distancia_total_m);
  statTramos.textContent = String(resultado.tramos.length);
  statMediciones.textContent = String(resultado.mediciones.length);
  statRango.textContent = formatearRango(resultado.desde, resultado.hasta);
  pintarMediciones(resultado.mediciones);
  pintarMapa(resultado.tramos, resultado.mediciones);
}

async function cargar() {
  if (cargando) return;
  const desdeValor = inputDesde.value;
  const hastaValor = inputHasta.value;
  if (desdeValor && hastaValor && desdeValor > hastaValor) {
    mostrar(mensajeFiltro, "La fecha inicial no puede ser posterior a la final.");
    return;
  }

  cargando = true;
  btnAplicar.disabled = true;
  mostrar(mensajeFiltro, "");
  mostrar(estado, "Cargando recorridos…", true);
  vacio.hidden = true;

  const resultado = await logicaProxy.obtenerRecorridos({ desde: desdeValor, hasta: hastaValor });
  cargando = false;
  btnAplicar.disabled = false;
  if (!resultado.ok) {
    mostrar(estado, resultado.mensaje || "No se han podido cargar los recorridos.");
    return;
  }

  if (!resultado.tramos.length && !resultado.mediciones.length) {
    mostrar(estado, "");
    vacioTexto.textContent = diasDisponibles.length
      ? "No hay recorridos disponibles para el rango seleccionado."
      : "Todavía no hay recorridos registrados.";
    vacio.hidden = false;
  } else {
    mostrar(estado, "");
  }

  if (resultado.dias.length) {
    diasDisponibles = resultado.dias;
    const masReciente = resultado.dias[0];
    const masAntiguo = resultado.dias[resultado.dias.length - 1];
    inputDesde.min = masAntiguo;
    inputDesde.max = masReciente;
    inputHasta.min = masAntiguo;
    inputHasta.max = masReciente;
  }

  pintarResumen(resultado);
  mapaAyuda.textContent = resultado.tramos.length
    ? `${resultado.tramos.length} tramo(s) con ${resultado.mediciones.length} medición(es).`
    : "No hay tramos para este rango.";
  medicionesAyuda.textContent = `${resultado.mediciones.length} medición(es) en el rango seleccionado.`;
}

function aplicarRango(desdeValor, hastaValor) {
  inputDesde.value = desdeValor;
  inputHasta.value = hastaValor;
  cargar();
}

formFiltros.addEventListener("submit", (evento) => {
  evento.preventDefault();
  cargar();
});

btnUltimoDia.addEventListener("click", () => {
  if (!diasDisponibles.length) {
    mostrar(mensajeFiltro, "Todavía no hay días con recorridos.");
    return;
  }
  const ultimo = diasDisponibles[0];
  aplicarRango(ultimo, ultimo);
});

btnUltimos7.addEventListener("click", () => {
  if (!diasDisponibles.length) {
    mostrar(mensajeFiltro, "Todavía no hay días con recorridos.");
    return;
  }
  const ultimo = new Date(`${diasDisponibles[0]}T00:00:00Z`);
  const min = new Date(ultimo.getTime() - 6 * 24 * 60 * 60 * 1000).toISOString().slice(0, 10);
  aplicarRango(min, diasDisponibles[0]);
});

const tokenLocal = logicaProxy.sesionActual()?.token || "";
const sesion = await logicaProxy.comprobarSesion(tokenLocal);
if (!sesion.ok) {
  await logicaProxy.cerrarSesion(tokenLocal);
  location.replace("user.html");
} else {
  const usuario = { ...sesion.usuario };
  document.querySelector("#volver-origen").href = volverUrl;
  const enlaceInicio = document.querySelector("#volver-inicio");
  if (enlaceInicio) enlaceInicio.href = volverUrl;
  actualizarLogoInicio(usuario);

  crearMapa();
  document.body.hidden = false;

  const resultadoDias = await logicaProxy.obtenerDiasRecorridos();
  if (!resultadoDias.ok) {
    mostrar(estado, resultadoDias.mensaje || "No se han podido cargar los días de recorridos.");
    return;
  }

  diasDisponibles = resultadoDias.dias;
  if (!diasDisponibles.length) {
    filtroAyuda.textContent = "Todavía no hay días con recorridos. Puedes probar con un rango manual.";
    inputDesde.min = "";
    inputDesde.max = "";
    inputHasta.min = "";
    inputHasta.max = "";
    vacioTexto.textContent = "Todavía no hay recorridos registrados.";
    vacio.hidden = false;
    pintarResumen({ distancia_total_m: 0, tramos: [], mediciones: [], desde: "", hasta: "" });
    return;
  }

  const masReciente = diasDisponibles[0];
  const masAntiguo = diasDisponibles[diasDisponibles.length - 1];
  inputDesde.min = masAntiguo;
  inputDesde.max = masReciente;
  inputHasta.min = masAntiguo;
  inputHasta.max = masReciente;
  inputDesde.value = masReciente;
  inputHasta.value = masReciente;
  filtroAyuda.textContent = `Hay ${diasDisponibles.length} día(s) con recorridos. El último es ${masReciente}.`;
  await cargar();
}
