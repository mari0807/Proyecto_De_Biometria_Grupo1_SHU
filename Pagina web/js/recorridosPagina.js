import { logicaProxy } from "./logicaProxy.js";
import { actualizarLogoInicio } from "./perfilUi.js";

const params = new URLSearchParams(location.search);
// Misma pantalla que hizo Raúl.
// - Usuario: sus propios recorridos (sin id_usuario).
// - Admin (desde Actividad): mismos controles, datos del portador elegido.
const idUsuarioAdmin = Number(params.get("id_usuario") || 0) || null;
const modoAdmin = params.get("desde") === "admin" && idUsuarioAdmin;
const nombrePortador = String(params.get("nombre") || "").trim();
const desde = modoAdmin ? "admin" : "user";
const volverUrl = modoAdmin ? "admin.html#actividad" : "user.html";
const optsUsuario = modoAdmin ? { idUsuario: idUsuarioAdmin } : {};

const estado = document.querySelector("#recorridos-estado");
const mensajeFiltro = document.querySelector("#recorridos-mensaje");
const vacio = document.querySelector("#recorridos-vacio");
const vacioTexto = document.querySelector("#recorridos-vacio-texto");
const filtroAyuda = document.querySelector("#recorridos-filtro-ayuda");
const inputDia = document.querySelector("#recorridos-dia");
const btnAplicar = document.querySelector("#btn-aplicar");
const btnUltimoDia = document.querySelector("#btn-ultimo-dia");
const btnMesAnterior = document.querySelector("#btn-mes-anterior");
const btnMesSiguiente = document.querySelector("#btn-mes-siguiente");
const calendarioMes = document.querySelector("#calendario-mes");
const calendarioDias = document.querySelector("#calendario-dias");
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
const MESES = [
  "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
  "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre",
];

let mapa = null;
let capaRecorridos = null;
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
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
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

function formatearDistancia(metros) {
  const valor = Number(metros) || 0;
  if (valor < 1000) return `${Math.round(valor)} m`;
  return `${(valor / 1000).toFixed(2).replace(/\.00$/, "")} km`;
}

function distanciaEntre(a, b) {
  const media = ((a[0] + b[0]) / 2) * (Math.PI / 180);
  const dLat = ((b[0] - a[0]) * Math.PI) / 180;
  const dLng = ((b[1] - a[1]) * Math.PI) / 180;
  const x = dLng * Math.cos(media);
  return Math.sqrt(dLat * dLat + x * x) * 6371000;
}

/** Distancia del recorrido del día (por si la API aún no la calcula bien). */
function distanciaDelDia(mediciones) {
  const coords = puntosValidos(mediciones);
  let total = 0;
  for (let i = 1; i < coords.length; i += 1) {
    const salto = distanciaEntre(coords[i - 1], coords[i]);
    if (salto <= 50000) total += salto;
  }
  return total;
}

function formatearRango(desdeValor, hastaValor) {
  if (!desdeValor && !hastaValor) return "—";
  if (desdeValor === hastaValor) return isoADma(desdeValor);
  return `${isoADma(desdeValor)} - ${isoADma(hastaValor)}`;
}

function coordenadaValida(latitud, longitud) {
  if (!Number.isFinite(latitud) || !Number.isFinite(longitud)) return false;
  if (Math.abs(latitud) > 90 || Math.abs(longitud) > 180) return false;
  // (0,0) y cercanías = sin fix GPS; generan las rayas hacia el borde del mapa.
  if (Math.abs(latitud) < 0.01 && Math.abs(longitud) < 0.01) return false;
  return true;
}

function puntosValidos(puntos) {
  if (!Array.isArray(puntos)) return [];
  return puntos
    .map((punto) => [Number(punto.latitud), Number(punto.longitud)])
    .filter(([latitud, longitud]) => coordenadaValida(latitud, longitud));
}

function refrescarTamanoMapa() {
  if (!mapa) return;
  mapa.invalidateSize({ animate: false });
}

function crearMapa() {
  const contenedor = document.querySelector("#recorridos-canvas");
  if (!contenedor || !globalThis.L) return;
  // El body debe estar visible: si no, Leaflet calcula 0×0 y solo pinta una esquina.
  mapa = globalThis.L.map(contenedor, { scrollWheelZoom: true }).setView([38.9748, -0.1745], 13);
  globalThis.L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
    maxZoom: 19,
    attribution: "&copy; OpenStreetMap",
  }).addTo(mapa);
  requestAnimationFrame(() => {
    refrescarTamanoMapa();
    requestAnimationFrame(refrescarTamanoMapa);
  });
  window.addEventListener("resize", refrescarTamanoMapa);
}

function pintarMapa(tramos, mediciones) {
  if (!mapa || !globalThis.L) return;
  refrescarTamanoMapa();
  if (capaRecorridos) mapa.removeLayer(capaRecorridos);
  capaRecorridos = globalThis.L.layerGroup().addTo(mapa);

  const limites = [];

  // Un trazo por tramo/nodo: no se unen puntos de sensores distintos.
  const listaTramos =
    Array.isArray(tramos) && tramos.length
      ? tramos
      : [{ id: 1, puntos: mediciones }];
  listaTramos.forEach((tramo, indice) => {
    const ruta = puntosValidos(Array.isArray(tramo.puntos) ? tramo.puntos : []);
    if (ruta.length < 2) return;
    globalThis.L.polyline(ruta, {
      color: COLORES_TRAMO[indice % COLORES_TRAMO.length],
      weight: 5,
      opacity: 0.9,
    }).addTo(capaRecorridos);
    limites.push(...ruta);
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
  requestAnimationFrame(refrescarTamanoMapa);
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
  const distanciaApi = Number(resultado.distancia_total_m) || 0;
  const distancia =
    distanciaApi > 0 ? distanciaApi : distanciaDelDia(resultado.mediciones || []);
  statDistancia.textContent = formatearDistancia(distancia);
  statTramos.textContent = String(resultado.tramos.length);
  statMediciones.textContent = String(resultado.mediciones.length);
  statRango.textContent = formatearRango(resultado.desde, resultado.hasta);
  pintarMediciones(resultado.mediciones);
  pintarMapa(resultado.tramos, resultado.mediciones);
}

function diaSeleccionado() {
  return String(inputDia.value || "").trim();
}

function pintarCalendario() {
  if (!mesVisible || !calendarioDias) return;
  const [anio, mes] = mesVisible;
  calendarioMes.textContent = `${MESES[mes]} ${anio}`;
  calendarioDias.innerHTML = "";

  const primerDia = new Date(Date.UTC(anio, mes, 1));
  const offset = (primerDia.getUTCDay() + 6) % 7; // lunes=0
  const diasMes = new Date(Date.UTC(anio, mes + 1, 0)).getUTCDate();
  const seleccionado = diaSeleccionado();

  for (let i = 0; i < offset; i += 1) {
    const hueco = document.createElement("span");
    hueco.className = "cal-dia cal-vacio";
    calendarioDias.appendChild(hueco);
  }

  for (let dia = 1; dia <= diasMes; dia += 1) {
    const iso = `${anio}-${String(mes + 1).padStart(2, "0")}-${String(dia).padStart(2, "0")}`;
    const boton = document.createElement("button");
    boton.type = "button";
    boton.className = "cal-dia";
    boton.textContent = String(dia);
    boton.dataset.dia = iso;
    const tieneRuta = diasSet.has(iso);
    if (tieneRuta) boton.classList.add("tiene-ruta");
    if (iso === seleccionado) boton.classList.add("seleccionado");
    boton.title = tieneRuta ? `Ver recorrido del ${isoADma(iso)}` : isoADma(iso);
    boton.addEventListener("click", () => {
      inputDia.value = iso;
      pintarCalendario();
      cargar();
    });
    calendarioDias.appendChild(boton);
  }
}

function moverMes(delta) {
  if (!mesVisible) return;
  let [anio, mes] = mesVisible;
  mes += delta;
  while (mes < 0) { mes += 12; anio -= 1; }
  while (mes > 11) { mes -= 12; anio += 1; }
  mesVisible = [anio, mes];
  pintarCalendario();
}

function establecerDia(iso) {
  inputDia.value = iso || "";
  const m = String(iso || "").match(/^(\d{4})-(\d{2})/);
  if (m) mesVisible = [Number(m[1]), Number(m[2]) - 1];
  pintarCalendario();
}

async function cargar() {
  if (cargando) return;
  const dia = diaSeleccionado();
  if (!dia) {
    mostrar(mensajeFiltro, "Selecciona un día para ver el recorrido.");
    return;
  }

  cargando = true;
  btnAplicar.disabled = true;
  mostrar(mensajeFiltro, "");
  mostrar(estado, "Cargando recorrido…", true);
  vacio.hidden = true;

  const resultado = await logicaProxy.obtenerRecorridos({ desde: dia, hasta: dia, ...optsUsuario });
  cargando = false;
  btnAplicar.disabled = false;
  if (!resultado.ok) {
    if (/sesión|sesion/i.test(resultado.mensaje || "")) {
      await logicaProxy.cerrarSesion(logicaProxy.sesionActual()?.token || "");
      location.replace("user.html");
      return;
    }
    mostrar(estado, resultado.mensaje || "No se ha podido cargar el recorrido.");
    return;
  }

  if (resultado.dias && resultado.dias.length) {
    diasDisponibles = resultado.dias;
    diasSet = new Set(resultado.dias);
    pintarCalendario();
  }

  if (!resultado.tramos.length && !resultado.mediciones.length) {
    mostrar(estado, "");
    vacioTexto.textContent = diasSet.has(dia)
      ? "No hay datos de recorrido para el día seleccionado."
      : "No hay recorrido registrado en este día.";
    vacio.hidden = false;
  } else {
    mostrar(estado, "");
  }

  pintarResumen(resultado);
  mapaAyuda.textContent = resultado.mediciones.length
    ? `Recorrido continuo del día · ${resultado.mediciones.length} medición(es).`
    : "No hay recorrido para este día.";
  medicionesAyuda.textContent = `${resultado.mediciones.length} medición(es) en el día seleccionado.`;
}

btnAplicar?.addEventListener("click", () => cargar());
inputDia?.addEventListener("change", () => {
  const dia = diaSeleccionado();
  if (dia) establecerDia(dia);
  cargar();
});
btnUltimoDia?.addEventListener("click", () => {
  if (!diasDisponibles.length) {
    mostrar(mensajeFiltro, "Todavía no hay días con recorridos.");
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

// Admin sin usuario elegido → vuelve al selector de Actividad.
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
    if (titulo) titulo.textContent = nombrePortador ? `Recorridos de ${nombrePortador}` : "Recorridos del usuario";
    if (sub) {
      sub.textContent = "Misma vista que Mis recorridos del portador: días, distancia, mapa y mediciones.";
    }
    document.title = `${titulo?.textContent || "Recorridos"} | QuAire`;
    if (filtroAyuda) {
      filtroAyuda.textContent = "Elige un día para ver el recorrido de este usuario.";
    }
  }

  document.body.hidden = false;
  crearMapa();

  const resultadoDias = await logicaProxy.obtenerDiasRecorridos(optsUsuario);
  if (!resultadoDias.ok) {
    mostrar(estado, resultadoDias.mensaje || "No se han podido cargar los días de recorridos.");
  } else {
    diasDisponibles = resultadoDias.dias;
    diasSet = new Set(resultadoDias.dias);
  }

  if (!diasDisponibles.length) {
    filtroAyuda.textContent = modoAdmin
      ? "Este usuario todavía no tiene días con recorridos."
      : "Todavía no hay días con recorridos registrados.";
    vacioTexto.textContent = modoAdmin
      ? "Este usuario todavía no tiene recorridos registrados."
      : "Todavía no hay recorridos registrados.";
    vacio.hidden = false;
    mesVisible = [new Date().getFullYear(), new Date().getMonth()];
    pintarCalendario();
    pintarResumen({ distancia_total_m: 0, tramos: [], mediciones: [], desde: "", hasta: "" });
  } else {
    const masReciente = diasDisponibles[0];
    const masAntiguo = diasDisponibles[diasDisponibles.length - 1];
    inputDia.min = masAntiguo;
    inputDia.max = masReciente;
    establecerDia(masReciente);
    filtroAyuda.textContent = `Hay ${diasDisponibles.length} día(s) con recorridos. Los días marcados en el calendario tienen ruta.`;
    await cargar();
  }
}
