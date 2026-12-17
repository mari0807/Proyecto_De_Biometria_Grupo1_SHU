import { logicaProxy } from "./logicaProxy.js?v=15";

/**
 * Informes por zona y fecha (admin).
 * Permite seleccionar un punto + radio en mapa, filtrar por fechas,
 * ver mediciones en lista y diagrama, y descargar un PDF.
 */

const modal = document.querySelector("#modal-informes");
const mapaEl = document.querySelector("#informe-mapa");
const buscarInput = document.querySelector("#informe-buscar");
const buscarBtn = document.querySelector("#informe-buscar-btn");
const sugerenciasEl = document.querySelector("#informe-sugerencias");
const radioInput = document.querySelector("#informe-radio");
const radioNum = document.querySelector("#informe-radio-num");
const desdeInput = document.querySelector("#informe-desde");
const hastaInput = document.querySelector("#informe-hasta");
const coordsEl = document.querySelector("#informe-coords");
const btnGenerar = document.querySelector("#btn-generar-informe");
const btnPdf = document.querySelector("#btn-descargar-pdf");
const msg = document.querySelector("#informe-mensaje");
const msgPdf = document.querySelector("#informe-pdf-mensaje");
const resultado = document.querySelector("#informe-resultado");
const resumenEl = document.querySelector("#informe-resumen");
const tbody = document.querySelector("#informe-tbody");
const totalEl = document.querySelector("#informe-total");
const chart = document.querySelector("#informe-chart");
const chartVacio = document.querySelector("#informe-chart-vacio");
const selectContaminante = document.querySelector("#informe-contaminante");
const chkLista = document.querySelector("#informe-pdf-lista");
const chkDiagrama = document.querySelector("#informe-pdf-diagrama");

let mapa = null;
let marcador = null;
let circulo = null;
let capaMediciones = null;
let punto = null; // {lat, lon}
let ultimo = null; // {filtros, todas, resumen, mediciones}
let buscarTimer = null;
let buscarSeq = 0;
let previewTimer = null;
let previewSeq = 0;

function mostrar(el, texto, ok = false) {
 if (!el) return;
 el.hidden = !texto;
 if (!texto) return;
 el.className = `form-message ${ok ? "ok" : "error"}`;
 el.textContent = texto;
}

function contaminantesDisponibles(mediciones) {
 const vistos = new Map();
 (mediciones || []).forEach((m) => {
  const nombre = String(m.contaminante || "").trim();
  if (!nombre) return;
  if (!vistos.has(nombre)) {
   vistos.set(nombre, String(m.unidad || "").trim());
  }
 });
 return [...vistos.entries()].map(([nombre, unidad]) => ({ nombre, unidad }));
}

function actualizarSelectorContaminantes(mediciones, preferido = "") {
 if (!selectContaminante) return;
 const opciones = contaminantesDisponibles(mediciones);
 const anterior = preferido || selectContaminante.value;
 selectContaminante.innerHTML = opciones
  .map((c) => `<option value="${escapar(c.nombre)}">${escapar(c.nombre)}${c.unidad ? ` (${escapar(c.unidad)})` : ""}</option>`)
  .join("");
 const elegido = opciones.some((c) => c.nombre === anterior)
  ? anterior
  : (opciones[0]?.nombre || "");
 selectContaminante.value = elegido;
 selectContaminante.disabled = opciones.length === 0;
}

function medicionesFiltradas() {
 if (!ultimo) return [];
 const nombre = selectContaminante?.value || "";
 return (ultimo.todas || []).filter((m) => String(m.contaminante || "") === nombre);
}

function resumenMediciones(mediciones) {
 const valores = (mediciones || [])
  .map((m) => Number(m.valor))
  .filter((v) => Number.isFinite(v));
 return {
  total: mediciones.length,
  sensores: new Set(mediciones.map((m) => m.id_nodo)).size,
  usuarios: new Set(mediciones.map((m) => m.id_usuario).filter((id) => id != null)).size,
  valor_medio: valores.length
   ? Math.round((valores.reduce((a, b) => a + b, 0) / valores.length) * 100) / 100
   : null,
  valor_min: valores.length ? Math.min(...valores) : null,
  valor_max: valores.length ? Math.max(...valores) : null,
 };
}

function renderInforme({ ajustarVista = false } = {}) {
 if (!ultimo) return;
 const mediciones = medicionesFiltradas();
 const resumen = resumenMediciones(mediciones);
 ultimo.mediciones = mediciones;
 ultimo.resumen = resumen;
 pintarResumen(resumen, ultimo.filtros, mediciones);
 pintarTabla(mediciones);
 pintarGrafico(mediciones);
 pintarPuntosMedicion(mediciones, { ajustarVista });
 actualizarMensajeInforme();
}

function actualizarMensajeInforme() {
 if (!ultimo) return;
 const f = ultimo.filtros || {};
 const nombre = selectContaminante?.value || "";
 const total = (ultimo.mediciones || []).length;
 const rango = (f.desde || f.hasta) ? `del ${f.desde || "?"} al ${f.hasta || "?"}` : "del periodo seleccionado";
 mostrar(
  msg,
  total
   ? `Informe ${rango}: ${total} mediciones de ${nombre}.`
   : `Sin mediciones ${rango} de ${nombre}.`,
  total > 0
 );
}

function escapar(texto) {
 return String(texto ?? "")
  .replaceAll("&", "&amp;")
  .replaceAll("<", "&lt;")
  .replaceAll(">", "&gt;")
  .replaceAll('"', "&quot;");
}

function pad2(n) {
 return String(n).padStart(2, "0");
}

function hoyLocalIso() {
 const d = new Date();
 return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
}

function haceDiasLocalIso(dias) {
 const d = new Date();
 d.setDate(d.getDate() - dias);
 return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
}

function formatearFechaHora(valor) {
 if (!valor) return "-";
 // Mostrar la fecha/hora tal como está en BD (sin forzar UTC), para que coincida con el filtro.
 const m = String(valor).match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?/);
 if (!m) return String(valor);
 const [, anio, mes, dia, hora, minuto, segundo] = m;
 return `${dia}/${mes}/${anio} ${hora}:${minuto}:${segundo || "00"}`;
}

function limitarFechasAHoy() {
 const max = hoyLocalIso();
 if (desdeInput) {
  desdeInput.max = max;
  if (desdeInput.value && desdeInput.value > max) desdeInput.value = max;
 }
 if (hastaInput) {
  hastaInput.max = max;
  if (!hastaInput.value || hastaInput.value > max) hastaInput.value = max;
 }
 if (desdeInput && hastaInput && desdeInput.value && hastaInput.value && desdeInput.value > hastaInput.value) {
  desdeInput.value = hastaInput.value;
 }
}

/** Rango efectivo: días completos. Si hasta = hoy, corta en este momento. */
function rangoFiltroActual() {
 limitarFechasAHoy();
 const desdeDia = String(desdeInput?.value || "").trim();
 const hastaDia = String(hastaInput?.value || "").trim();
 const hoy = hoyLocalIso();
 const ahora = new Date();
 const hastaHora = hastaDia === hoy
  ? `${hastaDia}T${pad2(ahora.getHours())}:${pad2(ahora.getMinutes())}`
  : `${hastaDia}T23:59`;
 return {
  desdeDia,
  hastaDia,
  desde: desdeDia ? `${desdeDia}T00:00` : "",
  hasta: hastaDia ? hastaHora : "",
 };
}

function formatearCoord(lat, lon) {
 return `${Number(lat).toFixed(5)}, ${Number(lon).toFixed(5)}`;
}

function radioKm() {
 const n = Number(radioNum?.value ?? radioInput?.value ?? 2);
 if (!Number.isFinite(n) || n <= 0) return 2;
 return Math.min(50, Math.max(0.1, n));
}

function syncRadio(origen) {
 if (!radioInput || !radioNum) return;
 if (origen === "range") radioNum.value = radioInput.value;
 else radioInput.value = String(Math.min(20, Math.max(0.2, Number(radioNum.value) || 2)));
 pintarZona();
 programarPuntosMapa();
}

function pintarZona() {
 if (!mapa || !punto) return;
 const r = radioKm() * 1000;
 if (!marcador) {
  marcador = L.marker([punto.lat, punto.lon]).addTo(mapa);
 } else {
  marcador.setLatLng([punto.lat, punto.lon]);
 }
 if (!circulo) {
  circulo = L.circle([punto.lat, punto.lon], {
   radius: r,
   color: "#f2c200",
   weight: 2,
   fillColor: "#ffe066",
   fillOpacity: 0.25,
  }).addTo(mapa);
 } else {
  circulo.setLatLng([punto.lat, punto.lon]);
  circulo.setRadius(r);
 }
 if (coordsEl) {
  coordsEl.textContent = `Centro: ${formatearCoord(punto.lat, punto.lon)} | Radio: ${radioKm().toFixed(1)} km`;
 }
}

function fijarPunto(lat, lon, { volar = false, zoom = 14 } = {}) {
 punto = { lat: Number(lat), lon: Number(lon) };
 pintarZona();
 if (mapa && volar) {
  mapa.flyTo([punto.lat, punto.lon], zoom, { duration: 0.7 });
 } else if (mapa) {
  mapa.setView([punto.lat, punto.lon], mapa.getZoom());
 }
 programarPuntosMapa({ inmediato: true });
}

function limpiarPuntosMedicion() {
 if (capaMediciones) capaMediciones.clearLayers();
}

function pintarPuntosMedicion(mediciones, { ajustarVista = false } = {}) {
 if (!mapa || typeof L === "undefined") return;
 if (!capaMediciones) capaMediciones = L.layerGroup().addTo(mapa);
 capaMediciones.clearLayers();

 const validas = (mediciones || []).filter((m) =>
  Number.isFinite(Number(m?.latitud)) && Number.isFinite(Number(m?.longitud))
 );

 if (coordsEl && punto) {
  const base = `Centro: ${formatearCoord(punto.lat, punto.lon)} | Radio: ${radioKm().toFixed(1)} km`;
  coordsEl.textContent = `${base} | ${validas.length} mediciones en mapa`;
 }

 if (validas.length === 0) return;

 validas.forEach((m) => {
  const lat = Number(m.latitud);
  const lon = Number(m.longitud);
  const color = colorCategoria(m.color, m.categoria);
  const puntoMapa = L.circleMarker([lat, lon], {
   radius: 7,
   color: "#ffffff",
   weight: 1.5,
   fillColor: color,
   fillOpacity: 0.92,
  });
  puntoMapa.bindPopup(`
   <div class="informe-popup">
    <strong>${escapar(m.nombre_nodo || ("Sensor " + m.id_nodo))}</strong><br>
    ${escapar(m.nombre_usuario || "Sin usuario")}<br>
    ${escapar(formatearFechaHora(m.fecha_hora))}<br>
    ${escapar(m.contaminante || "-")}: <b>${Number(m.valor).toFixed(2)}</b> ${escapar(m.unidad || "")}<br>
    Calidad: <span style="color:${escapar(color)}">${escapar(nombreCategoria(m.categoria))}</span>
   </div>
  `);
  capaMediciones.addLayer(puntoMapa);
 });

 if (!ajustarVista || !circulo) return;
 try {
  const b = circulo.getBounds();
  if (b?.isValid?.()) mapa.fitBounds(b.pad(0.08), { animate: true, maxZoom: 15 });
 } catch {
  /* si no se puede ajustar la vista, se dejan los puntos tal cual */
 }
}

function programarPuntosMapa({ inmediato = false } = {}) {
 clearTimeout(previewTimer);
 if (inmediato) {
  void cargarPuntosMapa();
  return;
 }
 previewTimer = setTimeout(() => { void cargarPuntosMapa(); }, 350);
}

async function cargarPuntosMapa() {
 if (!punto || !mapa) return;
 const { desdeDia, hastaDia, desde, hasta } = rangoFiltroActual();
 if (desdeDia && hastaDia && desdeDia > hastaDia) {
  limpiarPuntosMedicion();
  if (coordsEl) {
   coordsEl.textContent = `Centro: ${formatearCoord(punto.lat, punto.lon)} | Radio: ${radioKm().toFixed(1)} km | Fechas inválidas`;
  }
  return;
 }

 const seq = ++previewSeq;
 const r = await logicaProxy.obtenerInformeZona({
  lat: punto.lat,
  lon: punto.lon,
  radioKm: radioKm(),
  desde,
  hasta,
 });
 if (seq !== previewSeq) return;
 if (!r.ok) {
  limpiarPuntosMedicion();
  if (coordsEl && punto) {
   coordsEl.textContent = `Centro: ${formatearCoord(punto.lat, punto.lon)} | Radio: ${radioKm().toFixed(1)} km | No se pudieron cargar puntos`;
  }
  return;
 }
 pintarPuntosMedicion(r.mediciones || [], { ajustarVista: false });
}

function ocultarSugerencias() {
 if (!sugerenciasEl) return;
 sugerenciasEl.hidden = true;
 sugerenciasEl.innerHTML = "";
}

function pintarSugerencias(items) {
 if (!sugerenciasEl) return;
 if (!items.length) {
  sugerenciasEl.innerHTML = '<li><button type="button" disabled>No se han encontrado lugares.</button></li>';
  sugerenciasEl.hidden = false;
  return;
 }
 sugerenciasEl.innerHTML = items.map((item, i) => `
  <li>
   <button type="button" data-sugerencia="${i}">${escapar(item.nombre)}</button>
  </li>
 `).join("");
 sugerenciasEl.hidden = false;
 sugerenciasEl.querySelectorAll("[data-sugerencia]").forEach((btn) => {
  btn.addEventListener("click", () => {
   const idx = Number(btn.getAttribute("data-sugerencia"));
   const elegido = items[idx];
   if (!elegido) return;
   if (buscarInput) buscarInput.value = elegido.nombre;
   ocultarSugerencias();
   fijarPunto(elegido.lat, elegido.lon, { volar: true, zoom: elegido.zoom });
  });
 });
}

async function buscarUbicacion(texto) {
 const q = String(texto || "").trim();
 if (q.length < 3) {
  ocultarSugerencias();
  mostrar(msg, "Escribe al menos 3 caracteres para buscar una ubicación.");
  return;
 }
 mostrar(msg, "");
 const seq = ++buscarSeq;
 if (buscarBtn) {
  buscarBtn.disabled = true;
  buscarBtn.textContent = "Buscando...";
 }
 try {
  const url = `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&addressdetails=0&q=${encodeURIComponent(q)}`;
  const res = await fetch(url, {
   headers: { Accept: "application/json" },
  });
  if (!res.ok) throw new Error("nominatim");
  const datos = await res.json();
  if (seq !== buscarSeq) return;
  const items = (Array.isArray(datos) ? datos : []).map((d) => {
   const lat = Number(d.lat);
   const lon = Number(d.lon);
   const zoom = Number(d.place_rank) >= 20 ? 16 : Number(d.place_rank) >= 14 ? 14 : 12;
   return {
    nombre: String(d.display_name || q),
    lat,
    lon,
    zoom,
   };
  }).filter((d) => Number.isFinite(d.lat) && Number.isFinite(d.lon));
  pintarSugerencias(items);
  if (items.length === 1) {
   if (buscarInput) buscarInput.value = items[0].nombre;
   ocultarSugerencias();
   fijarPunto(items[0].lat, items[0].lon, { volar: true, zoom: items[0].zoom });
  }
 } catch {
  if (seq !== buscarSeq) return;
  mostrar(msg, "No se ha podido buscar la ubicación. Prueba otra vez o marca el punto en el mapa.");
  ocultarSugerencias();
 } finally {
  if (buscarBtn) {
   buscarBtn.disabled = false;
   buscarBtn.textContent = "Buscar";
  }
 }
}

function asegurarMapa() {
 if (mapa || !mapaEl || typeof L === "undefined") return;
 mapa = L.map(mapaEl, { zoomControl: true }).setView([38.9667, -0.1833], 13);
 L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
  maxZoom: 19,
  attribution: "&copy; OpenStreetMap",
 }).addTo(mapa);

 mapa.on("click", (e) => {
  fijarPunto(e.latlng.lat, e.latlng.lng);
  ocultarSugerencias();
 });

 // punto por defecto (Gandia) para que el usuario vea algo
 fijarPunto(38.9667, -0.1833);
}

function nombreCategoria(cat) {
 const map = { buena: "Buena", moderada: "Moderada", mala: "Mala", muy_mala: "Muy mala", sin_datos: "Sin datos" };
 return map[cat] || cat || "Sin datos";
}

function colorCategoria(color, cat) {
 if (color) return color;
 const map = { buena: "#1E8449", moderada: "#e0a100", mala: "#e26571", muy_mala: "#c0392b" };
 return map[cat] || "#95A5A6";
}

function pintarResumen(resumen, filtros, mediciones = []) {
 if (!resumenEl) return;
 if (!resumen) { resumenEl.innerHTML = ""; return; }
 const rango = filtros?.desde || filtros?.hasta
  ? `${filtros?.desde || "?"} → ${filtros?.hasta || "?"}`
  : "Sin límite de fechas";
 const unidad = String(mediciones[0]?.unidad || "").trim();
 const sufijo = unidad ? ` ${unidad}` : "";
 const medio = resumen.valor_medio === null || resumen.valor_medio === undefined ? "-" : `${Number(resumen.valor_medio).toFixed(2)}${sufijo}`;
 const min = resumen.valor_min === null || resumen.valor_min === undefined ? "-" : `${Number(resumen.valor_min).toFixed(2)}${sufijo}`;
 const max = resumen.valor_max === null || resumen.valor_max === undefined ? "-" : `${Number(resumen.valor_max).toFixed(2)}${sufijo}`;
 resumenEl.innerHTML = `
  <div class="informe-stat"><span class="informe-stat-label">Mediciones</span><strong class="informe-stat-value">${resumen.total ?? 0}</strong></div>
  <div class="informe-stat"><span class="informe-stat-label">Sensores</span><strong class="informe-stat-value">${resumen.sensores ?? "-"}</strong></div>
  <div class="informe-stat"><span class="informe-stat-label">Usuarios</span><strong class="informe-stat-value">${resumen.usuarios ?? "-"}</strong></div>
  <div class="informe-stat"><span class="informe-stat-label">Valor medio</span><strong class="informe-stat-value">${medio}</strong></div>
  <div class="informe-stat"><span class="informe-stat-label">Mín / Máx</span><strong class="informe-stat-value small">${min} / ${max}</strong></div>
  <div class="informe-stat informe-stat-wide"><span class="informe-stat-label">Periodo</span><strong class="informe-stat-value small">${escapar(rango)}</strong></div>
 `;
}

function pintarTabla(mediciones) {
 if (!tbody) return;
 if (!mediciones || mediciones.length === 0) {
  tbody.innerHTML = '<tr><td colspan="9">No hay mediciones de ningún sensor en esa zona y periodo.</td></tr>';
  if (totalEl) totalEl.textContent = "0 mediciones";
  return;
 }
 if (totalEl) totalEl.textContent = `${mediciones.length} mediciones`;
 tbody.innerHTML = mediciones.map((m) => {
  const color = colorCategoria(m.color, m.categoria);
  const cat = nombreCategoria(m.categoria);
  return `
   <tr>
    <td>${escapar(formatearFechaHora(m.fecha_hora))}</td>
    <td><b class="node-id">${escapar(m.nombre_nodo || ("Nodo " + m.id_nodo))}</b></td>
    <td>${escapar(m.nombre_usuario || "Sin usuario")}</td>
    <td>${escapar(m.contaminante || "-")}</td>
    <td><b>${Number(m.valor).toFixed(2)}</b> <span class="informe-unidad">${escapar(m.unidad || "")}</span></td>
    <td><span class="informe-calidad"><i style="background:${escapar(color)}"></i>${escapar(cat)}</span></td>
    <td class="informe-coord-cell">${escapar(formatearCoord(m.latitud, m.longitud))}</td>
    <td>${Number(m.distancia_m).toFixed(0)} m</td>
    <td><button type="button" class="row-action danger" data-borrar-medicion="${escapar(m.id_medicion)}">Borrar</button></td>
   </tr>`;
 }).join("");
}

async function borrarMedicion(idMedicion) {
 if (!Number.isInteger(idMedicion) || idMedicion < 1) return;

 const resultado = await logicaProxy.eliminarMedicionAdmin(idMedicion);
 if (!resultado.ok) {
  mostrar(msg, resultado.mensaje || "No se ha podido borrar la medición.", false);
  return;
 }
 mostrar(msg, resultado.mensaje || "Medición eliminada.", true);
 if (!ultimo) return;

 const preferido = selectContaminante?.value || "";
 ultimo.todas = (ultimo.todas || []).filter(
  (m) => Number(m.id_medicion) !== idMedicion
 );
 actualizarSelectorContaminantes(ultimo.todas, preferido);
 renderInforme();
}

function pintarGrafico(mediciones) {
 if (!chart) return;
 const ctx = chart.getContext("2d");
 const W = chart.width = chart.clientWidth || 900;
 const H = chart.height = 180;
 ctx.clearRect(0, 0, W, H);

 const datos = [...(mediciones || [])]
  .filter((m) => m && m.fecha_hora != null && Number.isFinite(Number(m.valor)))
  .sort((a, b) => String(a.fecha_hora).localeCompare(String(b.fecha_hora)));

 if (datos.length === 0) {
  if (chartVacio) chartVacio.hidden = false;
  ctx.fillStyle = "#7a8a96";
  ctx.font = "14px DM Sans, sans-serif";
  ctx.fillText("No hay datos para mostrar.", 20, 40);
  return;
 }
 if (chartVacio) chartVacio.hidden = true;

 const pad = { l: 52, r: 20, t: 24, b: 40 };
 const iw = W - pad.l - pad.r;
 const ih = H - pad.t - pad.b;
 const contaminante = String(datos[0]?.contaminante || "").trim();
 const unidad = String(datos[0]?.unidad || "").trim();
 if (contaminante) {
  ctx.fillStyle = "#365264";
  ctx.font = "bold 12px DM Sans, sans-serif";
  ctx.fillText(`${contaminante}${unidad ? ` (${unidad})` : ""}`, pad.l, 14);
 }
 const valores = datos.map((d) => Number(d.valor));
 let min = Math.min(...valores);
 let max = Math.max(...valores);
 if (min === max) { min -= 1; max += 1; }
 const margen = (max - min) * 0.12 || 1;
 min -= margen; max += margen;

 const xFor = (i) => pad.l + (datos.length === 1 ? iw / 2 : (i / (datos.length - 1)) * iw);
 const yFor = (v) => pad.t + ih - ((v - min) / (max - min)) * ih;

 // grid
 ctx.strokeStyle = "#e3edf2";
 ctx.lineWidth = 1;
 ctx.fillStyle = "#6b7d89";
 ctx.font = "12px DM Sans, sans-serif";
 const ticks = 4;
 for (let i = 0; i <= ticks; i++) {
  const v = min + ((max - min) * i) / ticks;
  const y = yFor(v);
  ctx.beginPath();
  ctx.moveTo(pad.l, y);
  ctx.lineTo(W - pad.r, y);
  ctx.stroke();
  ctx.fillText(v.toFixed(1), 6, y + 4);
 }

 // eje X labels (max 6)
 const labelEvery = Math.max(1, Math.ceil(datos.length / 6));
 ctx.fillStyle = "#6b7d89";
 datos.forEach((d, i) => {
  if (i % labelEvery !== 0 && i !== datos.length - 1) return;
  const x = xFor(i);
  const label = formatearFechaHora(d.fecha_hora).slice(0, 16);
  ctx.save();
  ctx.translate(x, H - 6);
  ctx.textAlign = "center";
  ctx.fillText(label, 0, 0);
  ctx.restore();
 });

 // line
 ctx.beginPath();
 ctx.strokeStyle = "#2f93c8";
 ctx.lineWidth = 2;
 datos.forEach((d, i) => {
  const x = xFor(i);
  const y = yFor(Number(d.valor));
  if (i === 0) ctx.moveTo(x, y);
  else ctx.lineTo(x, y);
 });
 ctx.stroke();

 // points
 datos.forEach((d, i) => {
  const x = xFor(i);
  const y = yFor(Number(d.valor));
  ctx.beginPath();
  ctx.fillStyle = colorCategoria(d.color, d.categoria);
  ctx.strokeStyle = "#fff";
  ctx.lineWidth = 1.5;
  ctx.arc(x, y, 3.5, 0, Math.PI * 2);
  ctx.fill();
  ctx.stroke();
 });

}

async function generar() {
 mostrar(msg, "");
 mostrar(msgPdf, "");
 if (!punto) {
  // fallback: centro por defecto (Gandia) si el mapa no llegó a inicializarse
  fijarPunto(38.9667, -0.1833);
 }
 const { desdeDia, hastaDia, desde, hasta } = rangoFiltroActual();
 if (!desdeDia || !hastaDia) {
  mostrar(msg, "Elige el día desde y el día hasta.");
  return;
 }
 if (desdeDia > hastaDia) {
  mostrar(msg, "La fecha inicial no puede ser posterior a la final.");
  return;
 }
 if (hastaDia > hoyLocalIso()) {
  mostrar(msg, "No puedes elegir un día posterior a hoy.");
  return;
 }

 if (btnGenerar) { btnGenerar.disabled = true; btnGenerar.textContent = "Generando..."; }
 try {
  const r = await logicaProxy.obtenerInformeZona({
   lat: punto.lat,
   lon: punto.lon,
   radioKm: radioKm(),
   desde,
   hasta,
  });
  if (!r.ok) {
   mostrar(msg, r.mensaje || "No se ha podido generar el informe.");
   return;
  }
  // Seguridad: solo mediciones cuyo día cae dentro del rango elegido.
  const todas = (r.mediciones || []).filter((m) => {
   const dia = String(m.fecha_hora || "").slice(0, 10);
   return dia >= desdeDia && dia <= hastaDia;
  });
  const filtros = { ...(r.filtros || {}), desde: desdeDia, hasta: hastaDia, desde_hora: desde, hasta_hora: hasta };
  const preferido = selectContaminante?.value || "";
  ultimo = { filtros, todas, resumen: null, mediciones: [] };
  if (resultado) resultado.hidden = false;
  actualizarSelectorContaminantes(todas, preferido);
  renderInforme({ ajustarVista: true });
  resultado?.scrollIntoView({ behavior: "smooth", block: "start" });
 } catch (err) {
  const detalle = err && typeof err === "object" && "message" in err ? String(err.message) : "";
  mostrar(msg, detalle ? `No se ha podido generar el informe: ${detalle}` : "No se ha podido generar el informe.");
 } finally {
  if (btnGenerar) { btnGenerar.disabled = false; btnGenerar.textContent = "Generar informe"; }
 }
}

function descargarBlob(blob, nombre) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = nombre;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function construirPdf() {
  mostrar(msgPdf, "");
  if (!ultimo) {
    mostrar(msgPdf, "Primero genera un informe.");
    return;
  }
  const incluirLista = !!chkLista?.checked;
  const incluirDiagrama = !!chkDiagrama?.checked;
  if (!incluirLista && !incluirDiagrama) {
    mostrar(msgPdf, "Selecciona al menos la lista o el diagrama.");
    return;
  }

  const f = ultimo.filtros || {};
  const resumen = ultimo.resumen || {};
  const meds = ultimo.mediciones || [];
  const rango = (f.desde || f.hasta) ? `${f.desde || "?"} a ${f.hasta || "?"}` : "Sin l?mite de fechas";
  const centro = (f.latitud != null && f.longitud != null) ? `${Number(f.latitud).toFixed(5)}, ${Number(f.longitud).toFixed(5)}` : "-";
  const radio = f.radio_km != null ? `${Number(f.radio_km).toFixed(1)} km` : "-";
  const medio = resumen.valor_medio == null ? "-" : Number(resumen.valor_medio).toFixed(2);
  const min = resumen.valor_min == null ? "-" : Number(resumen.valor_min).toFixed(2);
  const max = resumen.valor_max == null ? "-" : Number(resumen.valor_max).toFixed(2);
  const cont = String(meds[0]?.contaminante || "").trim();
  const unidad = String(meds[0]?.unidad || "").trim();
  const etiquetaContaminante = cont ? `${cont}${unidad ? ` (${unidad})` : ""}` : "Sin contaminante";

  const jsPDF = window.jspdf?.jsPDF;
  if (!jsPDF) {
    // Fallback: imprimir (el navegador permite guardar como PDF)
    const win = window.open("", "_blank");
    if (!win) { mostrar(msgPdf, "Permite ventanas emergentes para descargar el PDF."); return; }
    const filas = meds.map((m) => `<tr><td>${escapar(formatearFechaHora(m.fecha_hora))}</td><td>${escapar(m.nombre_nodo||("Nodo "+m.id_nodo))}</td><td>${escapar(m.nombre_usuario||"Sin usuario")}</td><td>${escapar(m.contaminante||"-")}</td><td>${Number(m.valor).toFixed(2)} ${escapar(m.unidad||"")}</td><td>${escapar(nombreCategoria(m.categoria))}</td><td>${escapar(formatearCoord(m.latitud,m.longitud))}</td><td>${Number(m.distancia_m).toFixed(0)} m</td></tr>`).join("");
    const chartImg = (incluirDiagrama && chart) ? chart.toDataURL("image/png") : "";
    win.document.write(`<!doctype html><html lang="es"><head><meta charset="utf-8"><title>Informe mediciones</title>
    <style>body{font-family:Arial,sans-serif;margin:24px;color:#1f2d3a}h1{color:#183a5a}table{width:100%;border-collapse:collapse;font-size:12px}th,td{border:1px solid #dbe7ee;padding:6px;text-align:left}th{background:#f2f8fb}.chart{max-width:100%;border:1px solid #dbe7ee}</style></head>
    <body><h1>Informe de mediciones por zona y fecha</h1><p>Centro: ${escapar(centro)} | Radio: ${escapar(radio)} | Periodo: ${escapar(rango)} | Contaminante: ${escapar(etiquetaContaminante)}</p><p>Total: ${resumen.total ?? meds.length} | Sensores: ${resumen.sensores ?? "-"} | Usuarios: ${resumen.usuarios ?? "-"} | Media: ${medio} | Min: ${min} | Max: ${max}</p>
    ${incluirDiagrama && chartImg ? `<h2>Evolución · ${escapar(etiquetaContaminante)}</h2><img class="chart" src="${chartImg}">` : ""}
    ${incluirLista ? `<h2>Listado</h2><table><thead><tr><th>Fecha y hora</th><th>Sensor</th><th>Usuario</th><th>Contaminante</th><th>Valor</th><th>Calidad</th><th>Ubicación</th><th>Distancia</th></tr></thead><tbody>${filas}</tbody></table>` : ""}
    </body></html>`);
    win.document.close(); win.focus(); setTimeout(()=>win.print(),350);
    return;
  }

  const doc = new jsPDF({ orientation: "landscape", unit: "mm", format: "a4" });
  const pageW = doc.internal.pageSize.getWidth();
  const margin = 12;
  let y = 14;

  doc.setFont("helvetica", "bold");
  doc.setTextColor(24, 58, 90);
  doc.setFontSize(16);
  doc.text("Informe de mediciones por zona y fecha", margin, y);
  y += 7;
  doc.setFont("helvetica", "normal");
  doc.setFontSize(9);
  doc.setTextColor(90, 109, 122);
  doc.text(`QueAire - Generado el ${new Date().toLocaleString("es-ES")} - ${etiquetaContaminante}`, margin, y);
  y += 7;

  // resumen
  const boxes = [
    ["Centro", centro],
    ["Radio", radio],
    ["Periodo", rango],
    ["Mediciones", String(resumen.total ?? meds.length)],
    ["Valor medio", medio],
    ["Minimo", min],
    ["Maximo", max],
  ];
  const boxW = (pageW - margin * 2 - 6 * 3) / 7;
  boxes.forEach((b, i) => {
    const x = margin + i * (boxW + 3);
    doc.setDrawColor(216, 229, 236);
    doc.setFillColor(248, 251, 253);
    doc.roundedRect(x, y, boxW, 14, 1.5, 1.5, "FD");
    doc.setFontSize(7);
    doc.setTextColor(95, 116, 130);
    doc.text(b[0].toUpperCase(), x + 2, y + 4.5);
    doc.setFontSize(9);
    doc.setTextColor(31, 45, 58);
    const val = doc.splitTextToSize(String(b[1]), boxW - 4);
    doc.text(val.slice(0, 2), x + 2, y + 9.5);
  });
  y += 20;

  if (incluirDiagrama) {
    doc.setFont("helvetica", "bold");
    doc.setFontSize(11);
    doc.setTextColor(24, 58, 90);
    doc.text(`Evolucion - ${etiquetaContaminante}`, margin, y);
    y += 4;
    if (chart) {
      const img = chart.toDataURL("image/png");
      const imgW = pageW - margin * 2;
      const imgH = 55;
      doc.addImage(img, "PNG", margin, y, imgW, imgH, undefined, "FAST");
      y += imgH + 6;
    } else {
      y += 6;
    }
  }

  if (incluirLista) {
    doc.setFont("helvetica", "bold");
    doc.setFontSize(11);
    doc.setTextColor(24, 58, 90);
    doc.text("Listado de mediciones", margin, y);
    y += 2;
    const body = meds.map((m) => [
      formatearFechaHora(m.fecha_hora),
      m.nombre_nodo || ("Nodo " + m.id_nodo),
      m.nombre_usuario || "Sin usuario",
      m.contaminante || "-",
      `${Number(m.valor).toFixed(2)} ${m.unidad || ""}`,
      nombreCategoria(m.categoria),
      formatearCoord(m.latitud, m.longitud),
      `${Number(m.distancia_m).toFixed(0)} m`,
    ]);
    doc.autoTable({
      startY: y,
      head: [["Fecha y hora", "Sensor", "Usuario", "Contaminante", "Valor", "Calidad", "Ubicacion", "Distancia"]],
      body: body.length ? body : [["Sin mediciones.", "", "", "", "", "", "", ""]],
      margin: { left: margin, right: margin },
      styles: { fontSize: 7.5, cellPadding: 1.8, textColor: [31, 45, 58], lineColor: [219, 231, 238], lineWidth: 0.2 },
      headStyles: { fillColor: [242, 248, 251], textColor: [53, 85, 106], fontStyle: "bold", fontSize: 7 },
      alternateRowStyles: { fillColor: [251, 253, 255] },
    });
  }

  const nombre = `informe-mediciones-${(f.desde || "inicio")}-a-${(f.hasta || "fin")}.pdf`.replace(/[^a-zA-Z0-9._-]+/g, "_");
  doc.save(nombre);
  mostrar(msgPdf, "PDF descargado.", true);
}

function cerrar() {
 if (modal) modal.hidden = true;
 if (location.hash === "#informes") {
  location.hash = "#resumen";
 }
}

export async function abrirInformes() {
 if (!modal) return;
 modal.hidden = false;
 if (desdeInput && !desdeInput.value) desdeInput.value = haceDiasLocalIso(30);
 if (hastaInput && !hastaInput.value) hastaInput.value = hoyLocalIso();
 limitarFechasAHoy();
 asegurarMapa();
 // Leaflet necesita recalcular tamaño cuando el contenedor estaba oculto
 setTimeout(() => {
  if (mapa) {
   mapa.invalidateSize();
   if (punto) mapa.setView([punto.lat, punto.lon], mapa.getZoom());
  }
  programarPuntosMapa({ inmediato: true });
 }, 80);
}

function iniciar() {
 // valores por defecto (días completos)
 if (desdeInput && !desdeInput.value) desdeInput.value = haceDiasLocalIso(30);
 if (hastaInput && !hastaInput.value) hastaInput.value = hoyLocalIso();
 limitarFechasAHoy();

 tbody?.addEventListener("click", (evento) => {
  const boton = evento.target.closest("[data-borrar-medicion]");
  if (!boton) return;
  const idMedicion = Number(boton.dataset.borrarMedicion);
  if (!window.confirm("¿Borrar esta medición? No se puede deshacer.")) return;
  void borrarMedicion(idMedicion);
 });

 radioInput?.addEventListener("input", () => syncRadio("range"));
 radioNum?.addEventListener("input", () => syncRadio("num"));
 const onFecha = () => {
  limitarFechasAHoy();
  programarPuntosMapa();
 };
 desdeInput?.addEventListener("change", onFecha);
 hastaInput?.addEventListener("change", onFecha);
 desdeInput?.addEventListener("input", onFecha);
 hastaInput?.addEventListener("input", onFecha);
 btnGenerar?.addEventListener("click", () => { void generar(); });
 selectContaminante?.addEventListener("change", () => renderInforme());
 btnPdf?.addEventListener("click", construirPdf);
 buscarBtn?.addEventListener("click", () => { void buscarUbicacion(buscarInput?.value); });
 buscarInput?.addEventListener("keydown", (e) => {
  if (e.key === "Enter") {
   e.preventDefault();
   void buscarUbicacion(buscarInput.value);
  } else if (e.key === "Escape") {
   ocultarSugerencias();
  }
 });
 buscarInput?.addEventListener("input", () => {
  clearTimeout(buscarTimer);
  const valor = buscarInput.value.trim();
  if (valor.length < 3) {
   ocultarSugerencias();
   return;
  }
  buscarTimer = setTimeout(() => { void buscarUbicacion(valor); }, 450);
 });
 document.addEventListener("click", (e) => {
  if (!sugerenciasEl || sugerenciasEl.hidden) return;
  const t = e.target;
  if (t instanceof Node && (sugerenciasEl.contains(t) || buscarInput?.contains(t) || buscarBtn?.contains(t))) return;
  ocultarSugerencias();
 });

 modal?.querySelectorAll("[data-cerrar-informes]").forEach((el) => {
  el.addEventListener("click", cerrar);
 });

 document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && modal && !modal.hidden) cerrar();
 });
}

iniciar();
