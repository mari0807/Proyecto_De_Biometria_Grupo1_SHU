import { logicaProxy } from "./logicaProxy.js";

/**
 * Informes por zona y fecha (admin).
 * Permite seleccionar un punto + radio en mapa, filtrar por fechas,
 * ver mediciones en lista y diagrama, y descargar un PDF.
 */

const modal = document.querySelector("#modal-informes");
const mapaEl = document.querySelector("#informe-mapa");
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
const chkLista = document.querySelector("#informe-pdf-lista");
const chkDiagrama = document.querySelector("#informe-pdf-diagrama");

let mapa = null;
let marcador = null;
let circulo = null;
let punto = null; // {lat, lon}
let ultimo = null; // {filtros, resumen, mediciones}

function mostrar(el, texto, ok = false) {
 if (!el) return;
 el.hidden = !texto;
 if (!texto) return;
 el.className = `form-message ${ok ? "ok" : "error"}`;
 el.textContent = texto;
}

function escapar(texto) {
 return String(texto ?? "")
  .replaceAll("&", "&amp;")
  .replaceAll("<", "&lt;")
  .replaceAll(">", "&gt;")
  .replaceAll('"', "&quot;");
}

function ahoraLocalIso() {
 const d = new Date();
 const pad = (n) => String(n).padStart(2, "0");
 return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

function haceDiasLocalIso(dias) {
 const d = new Date();
 d.setDate(d.getDate() - dias);
 const pad = (n) => String(n).padStart(2, "0");
 return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T00:00`;
}

function formatearFechaHora(valor) {
 if (!valor) return "-";
 const d = new Date(String(valor).replace(" ", "T") + "Z");
 if (Number.isNaN(d.getTime())) return String(valor);
 return d.toLocaleString("es-ES", {
  year: "numeric", month: "2-digit", day: "2-digit",
  hour: "2-digit", minute: "2-digit", second: "2-digit",
 });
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
  coordsEl.textContent = `Centro: ${formatearCoord(punto.lat, punto.lon)} ? Radio: ${radioKm().toFixed(1)} km`;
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
  punto = { lat: e.latlng.lat, lon: e.latlng.lng };
  pintarZona();
 });

 // punto por defecto (Gandia) para que el usuario vea algo
 punto = { lat: 38.9667, lon: -0.1833 };
 pintarZona();
}

function nombreCategoria(cat) {
 const map = { buena: "Buena", moderada: "Moderada", mala: "Mala", muy_mala: "Muy mala", sin_datos: "Sin datos" };
 return map[cat] || cat || "Sin datos";
}

function colorCategoria(color, cat) {
 if (color) return color;
 const map = { buena: "#2f9e5f", moderada: "#e0a100", mala: "#e26571", muy_mala: "#c0392b" };
 return map[cat] || "#95A5A6";
}

function pintarResumen(resumen, filtros) {
 if (!resumenEl) return;
 if (!resumen) { resumenEl.innerHTML = ""; return; }
 const rango = filtros?.desde || filtros?.hasta
  ? `${filtros?.desde || "?"} a ${filtros?.hasta || "?"}`
  : "Sin límite de fechas";
 const medio = resumen.valor_medio === null ? "-" : Number(resumen.valor_medio).toFixed(2);
 const min = resumen.valor_min === null ? "-" : Number(resumen.valor_min).toFixed(2);
 const max = resumen.valor_max === null ? "-" : Number(resumen.valor_max).toFixed(2);
 resumenEl.innerHTML = `
  <div class="informe-stat"><span class="informe-stat-label">Mediciones</span><strong class="informe-stat-value">${resumen.total ?? 0}</strong></div>
  <div class="informe-stat"><span class="informe-stat-label">Valor medio</span><strong class="informe-stat-value">${medio}</strong></div>
  <div class="informe-stat"><span class="informe-stat-label">Mínimo</span><strong class="informe-stat-value">${min}</strong></div>
  <div class="informe-stat"><span class="informe-stat-label">Máximo</span><strong class="informe-stat-value">${max}</strong></div>
  <div class="informe-stat informe-stat-wide"><span class="informe-stat-label">Periodo</span><strong class="informe-stat-value small">${escapar(rango)}</strong></div>
 `;
}

function pintarTabla(mediciones) {
 if (!tbody) return;
 if (!mediciones || mediciones.length === 0) {
  tbody.innerHTML = '<tr><td colspan="7">No hay mediciones para los filtros seleccionados.</td></tr>';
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
    <td>${escapar(m.contaminante || "-")}</td>
    <td><b>${Number(m.valor).toFixed(2)}</b> <span class="informe-unidad">${escapar(m.unidad || "")}</span></td>
    <td><span class="informe-calidad"><i style="background:${escapar(color)}"></i>${escapar(cat)}</span></td>
    <td class="informe-coord-cell">${escapar(formatearCoord(m.latitud, m.longitud))}</td>
    <td>${Number(m.distancia_m).toFixed(0)} m</td>
   </tr>`;
 }).join("");
}

function pintarGrafico(mediciones) {
 if (!chart) return;
 const ctx = chart.getContext("2d");
 const W = chart.width = chart.clientWidth || 900;
 const H = chart.height = 180;
 ctx.clearRect(0, 0, W, H);

 const datos = [...(mediciones || [])]
  .filter((m) => m && m.fecha_hora != null && Number.isFinite(Number(m.valor)))
  .sort((a, b) => new Date(String(a.fecha_hora).replace(" ", "T") + "Z") - new Date(String(b.fecha_hora).replace(" ", "T") + "Z"));

 if (datos.length === 0) {
  if (chartVacio) chartVacio.hidden = false;
  ctx.fillStyle = "#7a8a96";
  ctx.font = "14px DM Sans, sans-serif";
  ctx.fillText("No hay datos para mostrar.", 20, 40);
  return;
 }
 if (chartVacio) chartVacio.hidden = true;

 const pad = { l: 52, r: 20, t: 20, b: 40 };
 const iw = W - pad.l - pad.r;
 const ih = H - pad.t - pad.b;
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

 // unidad
 const unidad = datos.find((d) => d.unidad)?.unidad || "";
 if (unidad) {
  ctx.fillStyle = "#5b6d79";
  ctx.font = "12px DM Sans, sans-serif";
  ctx.fillText(unidad, pad.l + 6, pad.t + 12);
 }
}

async function generar() {
 mostrar(msg, "");
 mostrar(msgPdf, "");
 if (!punto) {
  // fallback: centro por defecto (Gandia) si el mapa no llegó a inicializarse
  punto = { lat: 38.9667, lon: -0.1833 };
  if (coordsEl) coordsEl.textContent = `Centro: ${formatearCoord(punto.lat, punto.lon)} ? Radio: ${radioKm().toFixed(1)} km`;
 }
 const desde = desdeInput?.value || "";
 const hasta = hastaInput?.value || "";
 if (desde && hasta && desde > hasta) {
  mostrar(msg, "La fecha inicial no puede ser posterior a la final.");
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
  ultimo = { filtros: r.filtros, resumen: r.resumen, mediciones: r.mediciones || [] };
  if (resultado) resultado.hidden = false;
  pintarResumen(r.resumen, r.filtros);
  pintarTabla(r.mediciones || []);
  pintarGrafico(r.mediciones || []);
  mostrar(msg, r.mensaje || "Informe generado.", true);
 } catch {
  mostrar(msg, "No se ha podido generar el informe.");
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

  const jsPDF = window.jspdf?.jsPDF;
  if (!jsPDF) {
    // Fallback: imprimir (el navegador permite guardar como PDF)
    const win = window.open("", "_blank");
    if (!win) { mostrar(msgPdf, "Permite ventanas emergentes para descargar el PDF."); return; }
    const filas = meds.map((m) => `<tr><td>${escapar(formatearFechaHora(m.fecha_hora))}</td><td>${escapar(m.nombre_nodo||("Nodo "+m.id_nodo))}</td><td>${escapar(m.contaminante||"-")}</td><td>${Number(m.valor).toFixed(2)} ${escapar(m.unidad||"")}</td><td>${escapar(nombreCategoria(m.categoria))}</td><td>${escapar(formatearCoord(m.latitud,m.longitud))}</td><td>${Number(m.distancia_m).toFixed(0)} m</td></tr>`).join("");
    const chartImg = (incluirDiagrama && chart) ? chart.toDataURL("image/png") : "";
    win.document.write(`<!doctype html><html lang="es"><head><meta charset="utf-8"><title>Informe mediciones</title>
    <style>body{font-family:Arial,sans-serif;margin:24px;color:#1f2d3a}h1{color:#183a5a}table{width:100%;border-collapse:collapse;font-size:12px}th,td{border:1px solid #dbe7ee;padding:6px;text-align:left}th{background:#f2f8fb}.chart{max-width:100%;border:1px solid #dbe7ee}</style></head>
    <body><h1>Informe de mediciones por zona y fecha</h1><p>Centro: ${escapar(centro)} ? Radio: ${escapar(radio)} ? Periodo: ${escapar(rango)}</p><p>Total: ${resumen.total ?? meds.length} ? Media: ${medio} ? M?n: ${min} ? M?x: ${max}</p>
    ${incluirDiagrama && chartImg ? `<h2>Evoluci?n</h2><img class="chart" src="${chartImg}">` : ""}
    ${incluirLista ? `<h2>Listado</h2><table><thead><tr><th>Fecha y hora</th><th>Nodo</th><th>Contaminante</th><th>Valor</th><th>Calidad</th><th>Ubicaci?n</th><th>Distancia</th></tr></thead><tbody>${filas}</tbody></table>` : ""}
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
  doc.text(`Qu?Aire ? Generado el ${new Date().toLocaleString("es-ES")}`, margin, y);
  y += 7;

  // resumen
  const boxes = [
    ["Centro", centro],
    ["Radio", radio],
    ["Periodo", rango],
    ["Mediciones", String(resumen.total ?? meds.length)],
    ["Valor medio", medio],
    ["M?nimo", min],
    ["M?ximo", max],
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
    doc.text("Evoluci?n de mediciones", margin, y);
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
      m.contaminante || "-",
      `${Number(m.valor).toFixed(2)} ${m.unidad || ""}`,
      nombreCategoria(m.categoria),
      formatearCoord(m.latitud, m.longitud),
      `${Number(m.distancia_m).toFixed(0)} m`,
    ]);
    doc.autoTable({
      startY: y,
      head: [["Fecha y hora", "Nodo", "Contaminante", "Valor", "Calidad", "Ubicaci?n (lat, lon)", "Distancia"]],
      body: body.length ? body : [["Sin mediciones.", "", "", "", "", "", ""]],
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
 asegurarMapa();
 // Leaflet necesita recalcular tama?o cuando el contenedor estaba oculto
 setTimeout(() => {
  if (mapa) {
   mapa.invalidateSize();
   if (punto) mapa.setView([punto.lat, punto.lon], mapa.getZoom());
  }
 }, 60);
}

function iniciar() {
 // valores por defecto
 if (desdeInput && !desdeInput.value) desdeInput.value = haceDiasLocalIso(30);
 if (hastaInput && !hastaInput.value) hastaInput.value = ahoraLocalIso();

 radioInput?.addEventListener("input", () => syncRadio("range"));
 radioNum?.addEventListener("input", () => syncRadio("num"));
 btnGenerar?.addEventListener("click", () => { void generar(); });
 btnPdf?.addEventListener("click", construirPdf);

 modal?.querySelectorAll("[data-cerrar-informes]").forEach((el) => {
  el.addEventListener("click", cerrar);
 });

 document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && modal && !modal.hidden) cerrar();
 });
}

iniciar();
