import { logicaProxy } from "./logicaProxy.js";
import { distanciaMetros, pixelesInterpolacion, pixelesReferencia } from "./escalaMapa.js?v=4";
import { CAPAS_POR_DEFECTO, filtrosVacios, separarCapas } from "./filtrosMapa.js";
import { construirEnlace, parsearEnlace } from "./compartirZona.js";

const CENTRO_GANDIA = [38.9748, -0.1745];
const ZOOM_INICIAL = 13;
const ZOOM_UBICACION = 16;
const DISTANCIA_RECENTRAR_M = 50;
const RADIO_MARCADOR_MIN_PX = 6;
const RADIO_MARCADOR_MAX_PX = 28;
/** El halo sigue metros reales (escalaMapa); sin suelo grande en px o al alejar cubre países. */
const RADIO_CALOR_MIN_PX = 1;

const COLOR_POR_DEFECTO = {
  buena: "#1E8449",
  moderada: "#edae35",
  mala: "#e26571",
  muy_mala: "#c0392b",
  sin_datos: "#95A5A6",
};

const ETIQUETA_CATEGORIA = {
  buena: "Buena",
  moderada: "Moderada",
  mala: "Mala",
  muy_mala: "Muy mala",
  sin_datos: "Sin datos",
};

const SEVERIDAD = { buena: 0, moderada: 0.5, mala: 0.75, muy_mala: 1 };

const ESCALA_CALOR = [
  { s: 0, rgb: [30, 132, 73] },
  { s: 0.5, rgb: [237, 174, 53] },
  { s: 0.75, rgb: [230, 126, 34] },
  { s: 1, rgb: [192, 57, 43] },
];

function colorSeveridad(severidad) {
  const valor = Math.max(0, Math.min(1, severidad));
  for (let i = 1; i < ESCALA_CALOR.length; i += 1) {
    const desde = ESCALA_CALOR[i - 1];
    const hasta = ESCALA_CALOR[i];
    if (valor <= hasta.s) {
      const t = (valor - desde.s) / (hasta.s - desde.s || 1);
      return desde.rgb.map((c, k) => Math.round(c + (hasta.rgb[k] - c) * t));
    }
  }
  return ESCALA_CALOR[ESCALA_CALOR.length - 1].rgb;
}


const contenedor = document.querySelector("#mapa-canvas");
const estado = document.querySelector("#mapa-estado");
const actualizacion = document.querySelector("#mapa-actualizacion");
const panel = document.querySelector("#zona-detalle");
const puerta = document.querySelector("#mapa-acceso");
const seccionMapa = document.querySelector("#mapa");
const botonUbicacion = document.querySelector("#btn-ubicacion");
const buscarInput = document.querySelector("#mapa-buscar");
const buscarBtn = document.querySelector("#mapa-buscar-btn");
const sugerenciasEl = document.querySelector("#mapa-sugerencias");
const filtroContaminante = document.querySelector("#filtro-contaminante");
const filtroOrigen = document.querySelector("#filtro-origen");
const filtroCategoria = document.querySelector("#filtro-categoria");
const filtroAntiguedad = document.querySelector("#filtro-antiguedad");
const capaCalorCheck = document.querySelector("#capa-calor");
const capaMarcadoresCheck = document.querySelector("#capa-marcadores");
const capaEstacionesCheck = document.querySelector("#capa-estaciones");
const filtrosLimpiar = document.querySelector("#filtros-limpiar");

const sesion = logicaProxy.sesionActual();
const mapa =
  contenedor && globalThis.L && sesion
    ? globalThis.L.map(contenedor, { scrollWheelZoom: true }).setView(CENTRO_GANDIA, ZOOM_INICIAL)
    : null;

const ICONO_UBICACION =
  globalThis.L?.icon({
    iconUrl: "https://raw.githubusercontent.com/pointhi/leaflet-color-markers/master/img/marker-icon-2x-red.png",
    shadowUrl: "https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/images/marker-shadow.png",
    iconSize: [25, 41],
    iconAnchor: [12, 41],
    popupAnchor: [1, -34],
    shadowSize: [41, 41],
  }) ?? null;

let capaCalor = null;
let capaMarcadores = null;
let marcadorUbicacion = null;
let posicionUbicacion = null;
let observadorUbicacion = null;
let siguiendoUbicacion = false;
let buscarSeq = 0;
let perfilCalidad = "general";
let zonaActual = null;
let modoGuia = false;
let filtros = filtrosVacios();
let capas = { ...CAPAS_POR_DEFECTO };
let puntosCargados = [];
let cargarSeq = 0;
let leyendaControl = null;

if (!sesion) {
  seccionMapa?.classList.add("mapa-bloqueado");
} else {
  seccionMapa?.classList.remove("mapa-bloqueado");
  puerta?.setAttribute("hidden", "");
}

if (mapa) {
  globalThis.L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
    maxZoom: 19,
    attribution: "&copy; OpenStreetMap",
  }).addTo(mapa);

  mapa.on("moveend zoomend", () => {
    ajustarTamanoMarcadores();
    if (siguiendoUbicacion && posicionUbicacion && distanciaMetros(mapa.getCenter(), posicionUbicacion) > DISTANCIA_RECENTRAR_M) {
      centrarEnUbicacion();
    }
  });
}

function escapar(texto) {
  return String(texto ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function mostrarEstado(texto) {
  if (!estado) return;
  estado.hidden = !texto;
  estado.textContent = texto || "";
}

/*
 * --------------------
 * () --> ocultarSugerencias() -->
 * --------------------
 */
function ocultarSugerencias() {
  if (!sugerenciasEl) return;
  sugerenciasEl.hidden = true;
  sugerenciasEl.innerHTML = "";
}

/*
 * --------------------
 * items: [ { nombre, lat, lon, zoom } ] -->
 *   pintarSugerencias() -->
 * --------------------
 */
function pintarSugerencias(items) {
  if (!sugerenciasEl) return;
  if (!items.length) {
    sugerenciasEl.innerHTML = '<li><button type="button" disabled>No se han encontrado lugares.</button></li>';
    sugerenciasEl.hidden = false;
    return;
  }
  sugerenciasEl.innerHTML = items
    .map((item, i) => `<li><button type="button" data-sugerencia="${i}">${escapar(item.nombre)}</button></li>`)
    .join("");
  sugerenciasEl.hidden = false;
  sugerenciasEl.querySelectorAll("[data-sugerencia]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const idx = Number(btn.getAttribute("data-sugerencia"));
      const elegido = items[idx];
      if (!elegido) return;
      if (buscarInput) buscarInput.value = elegido.nombre;
      ocultarSugerencias();
      centrarEnBusqueda(elegido.lat, elegido.lon, elegido.zoom);
    });
  });
}

/*
 * --------------------
 * lat: R, lon: R, zoom: N -->
 *   centrarEnBusqueda() -->
 * --------------------
 */
function centrarEnBusqueda(lat, lon, zoom) {
  if (!mapa) return;
  // No romper H26: al buscar se pausa el auto-recentrado de seguimiento; "Centrarme" lo reactiva.
  siguiendoUbicacion = false;
  mapa.flyTo([lat, lon], zoom || ZOOM_UBICACION, { duration: 0.6 });
}

/*
 * --------------------
 * () --> ejecutarBusqueda() -->
 * --------------------
 * GUI: lee el input y delega la búsqueda en LogicaProxy (sin fetch directo).
 */
async function ejecutarBusqueda() {
  const texto = String(buscarInput?.value || "").trim();
  if (texto.length < 3) {
    ocultarSugerencias();
    mostrarEstado("Escribe al menos 3 caracteres para buscar una ubicación.");
    return;
  }

  mostrarEstado("");
  const seq = ++buscarSeq;
  if (buscarBtn) {
    buscarBtn.disabled = true;
    buscarBtn.textContent = "Buscando...";
  }

  const resultado = await logicaProxy.buscarUbicacionMapa(texto);
  if (seq !== buscarSeq) return;

  if (buscarBtn) {
    buscarBtn.disabled = false;
    buscarBtn.textContent = "Buscar";
  }

  if (!resultado.ok) {
    ocultarSugerencias();
    mostrarEstado(resultado.mensaje);
    return;
  }
  if (!resultado.resultados.length) {
    pintarSugerencias([]);
    return;
  }
  pintarSugerencias(resultado.resultados);
  if (resultado.resultados.length === 1) {
    const unico = resultado.resultados[0];
    if (buscarInput) buscarInput.value = unico.nombre;
    ocultarSugerencias();
    centrarEnBusqueda(unico.lat, unico.lon, unico.zoom);
  }
}

function centrarEnUbicacion() {
  if (!mapa || !posicionUbicacion) return;
  mapa.flyTo(posicionUbicacion, ZOOM_UBICACION, { duration: 0.6 });
}

function pintarUbicacion(posicion) {
  if (!mapa) return;
  posicionUbicacion = posicion;
  if (marcadorUbicacion) {
    marcadorUbicacion.setLatLng(posicion);
    return;
  }
  marcadorUbicacion = ICONO_UBICACION
    ? globalThis.L.marker(posicion, { icon: ICONO_UBICACION, zIndexOffset: 1000 })
    : globalThis.L.circleMarker(posicion, {
        radius: 9,
        color: "#ffffff",
        weight: 3,
        fillColor: "#d32f2f",
        fillOpacity: 1,
        pane: "markerPane",
      });
  marcadorUbicacion.bindTooltip("Tu ubicación actual");
  marcadorUbicacion.addTo(mapa);
}

function iniciarSeguimientoUbicacion() {
  if (!mapa || !navigator.geolocation || observadorUbicacion !== null) return;
  siguiendoUbicacion = true;
  observadorUbicacion = navigator.geolocation.watchPosition(
    (posicion) => {
      const punto = [Number(posicion.coords.latitude), Number(posicion.coords.longitude)];
      pintarUbicacion(punto);
      if (siguiendoUbicacion && !mapa.getBounds().pad(-0.1).contains(punto)) {
        centrarEnUbicacion();
      }
    },
    () => {
      siguiendoUbicacion = false;
    },
    { enableHighAccuracy: true, maximumAge: 10000, timeout: 15000 }
  );
}

function solicitarUbicacion() {
  if (!mapa || !navigator.geolocation) return;
  siguiendoUbicacion = true;
  if (observadorUbicacion !== null) {
    if (posicionUbicacion) centrarEnUbicacion();
    return;
  }
  iniciarSeguimientoUbicacion();
}

function formatearFecha(fechaHora) {
  const texto = String(fechaHora ?? "");
  const coincide = texto.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
  if (!coincide) return texto || "sin fecha";
  const [, anio, mes, dia, hora, minuto] = coincide;
  return `${dia}/${mes}/${anio} ${hora}:${minuto} UTC`;
}

function colorCategoria(puntos) {
  const colores = { ...COLOR_POR_DEFECTO };
  for (const punto of puntos) {
    if (punto.categoria && punto.color) colores[punto.categoria] = punto.color;
  }
  return colores;
}

/*
 * --------------------
 * () --> bloquePerfilesCalidad() --> Text
 * --------------------
 */
function bloquePerfilesCalidad() {
  const { perfiles } = logicaProxy.guiaCalidad();
  return `<div class="guia-perfiles" role="group" aria-label="Perfil para los consejos">
    ${perfiles
      .map(
        (p) =>
          `<button type="button" data-perfil="${escapar(p.clave)}" aria-pressed="${p.clave === perfilCalidad}">${escapar(p.etiqueta)}</button>`
      )
      .join("")}
  </div>`;
}

/*
 * --------------------
 * categoria: Text --> bloqueConsejoCalidad() --> Text
 * --------------------
 */
function bloqueConsejoCalidad(categoria) {
  const { consejo } = logicaProxy.consejoCalidad(categoria, perfilCalidad);
  const { explicacion } = logicaProxy.guiaCalidad();
  return `<div class="guia-consejo">
    <p class="label">Consejo según tu perfil</p>
    <p class="guia-consejo-texto">${escapar(consejo)}</p>
    ${bloquePerfilesCalidad()}
    <details class="guia-explicacion">
      <summary>¿Qué significan los colores y el valor calibrado?</summary>
      <p>${escapar(explicacion.bruto)}</p>
      <p>${escapar(explicacion.calibrado)}</p>
      <p>${escapar(explicacion.oficiales)}</p>
    </details>
    <a class="guia-enlace-manual" href="#manual">Abrir el manual de uso ↗</a>
  </div>`;
}

/*
 * --------------------
 * () --> pintarGuiaCalidad() -->
 * --------------------
 * Explica el índice completo desde la leyenda y permite elegir perfil.
 */
function pintarGuiaCalidad() {
  if (!panel) return;
  const { categorias, explicacion } = logicaProxy.guiaCalidad();
  const filas = categorias
    .map((c) => {
      const { consejo } = logicaProxy.consejoCalidad(c.clave, perfilCalidad);
      return `<li><strong>${escapar(c.etiqueta)}</strong><span>${escapar(c.descripcion)}</span><em>${escapar(consejo)}</em></li>`;
    })
    .join("");
  panel.innerHTML = `
    <small>ENTENDER EL ÍNDICE</small>
    <h2>Colores, consejos y calibración</h2>
    ${bloquePerfilesCalidad()}
    <ul class="guia-categorias">${filas}</ul>
    <details class="guia-explicacion" open>
      <summary>Valor bruto, valor calibrado (EMA) y estaciones oficiales</summary>
      <p>${escapar(explicacion.bruto)}</p>
      <p>${escapar(explicacion.calibrado)}</p>
      <p>${escapar(explicacion.oficiales)}</p>
    </details>
    <a class="guia-enlace-manual" href="#manual">Abrir el manual de uso ↗</a>`;
}

/*
 * --------------------
 * puntos: [ PuntoMapa ] --> pintarLeyenda() -->
 * --------------------
 */
function pintarLeyenda(puntos, hayOficiales = false) {
  if (!mapa) return;
  if (leyendaControl) mapa.removeControl(leyendaControl);
  const colores = colorCategoria(puntos);
  const leyenda = globalThis.L.control({ position: "bottomleft" });
  leyenda.onAdd = () => {
    const div = globalThis.L.DomUtil.create("div", "map-legend");
    div.setAttribute("aria-label", "Leyenda de calidad del aire");
    div.innerHTML =
      Object.keys(ETIQUETA_CATEGORIA)
        .map(
          (categoria) =>
            `<span><i style="background:${colores[categoria] || COLOR_POR_DEFECTO.sin_datos}"></i>${ETIQUETA_CATEGORIA[categoria]}</span>`
        )
        .join("") +
      (hayOficiales
        ? '<span class="legend-oficial"><i></i>Estación oficial</span>'
        : "") +
      '<button type="button" class="legend-guia">Entender los colores y consejos ↗</button>';
    div.querySelector(".legend-guia")?.addEventListener("click", () => {
      modoGuia = true;
      pintarGuiaCalidad();
    });
    globalThis.L.DomEvent.disableClickPropagation(div);
    return div;
  };
  leyenda.addTo(mapa);
  leyendaControl = leyenda;
}

function radioMarcador(latitud, zoom) {
  const calculado = pixelesReferencia(latitud, zoom);
  return Math.min(RADIO_MARCADOR_MAX_PX, Math.max(RADIO_MARCADOR_MIN_PX, calculado));
}

function radioCalor(latitud, zoom) {
  // 50 m reales: al alejar el zoom el halo se reduce con el territorio.
  return Math.max(RADIO_CALOR_MIN_PX, pixelesInterpolacion(latitud, zoom));
}

const CapaCalor = globalThis.L
  ? globalThis.L.Layer.extend({
      options: { opacidad: 0.72 },

      initialize(opciones) {
        globalThis.L.setOptions(this, opciones);
        this._puntos = [];
      },

      onAdd(mapa) {
        this._mapa = mapa;
        if (!mapa.getPane("calor")) {
          const pane = mapa.createPane("calor");
          pane.style.zIndex = 350;
          pane.style.pointerEvents = "none";
        }
        this._canvas = globalThis.L.DomUtil.create("canvas", "mapa-calor");
        this._ctx = this._canvas.getContext("2d");
        mapa.getPane("calor").appendChild(this._canvas);
        mapa.on("moveend zoomend resize viewreset", this.redibujar, this);
        this.redibujar();
      },

      onRemove(mapa) {
        mapa.off("moveend zoomend resize viewreset", this.redibujar, this);
        if (this._canvas) globalThis.L.DomUtil.remove(this._canvas);
      },

      setDatos(puntos) {
        this._puntos = Array.isArray(puntos) ? puntos : [];
        this.redibujar();
      },

      redibujar() {
        const mapa = this._mapa;
        if (!mapa || !this._canvas) return;

        const tam = mapa.getSize();
        const canvas = this._canvas;
        if (canvas.width !== tam.x || canvas.height !== tam.y) {
          canvas.width = tam.x;
          canvas.height = tam.y;
        }
        globalThis.L.DomUtil.setPosition(canvas, mapa.containerPointToLayerPoint([0, 0]));

        const ctx = this._ctx;
        ctx.clearRect(0, 0, canvas.width, canvas.height);
        if (this._puntos.length === 0) return;

        const zoom = mapa.getZoom();
        const opacidad = this.options.opacidad;
        // Halo suave por punto (luces de color según calidad).
        for (const p of this._puntos) {
          const lat = Number(p.latitud);
          const lon = Number(p.longitud);
          if (!Number.isFinite(lat) || !Number.isFinite(lon)) continue;
          const pt = mapa.latLngToContainerPoint([lat, lon]);
          const radio = radioCalor(lat, zoom);
          const [r, g, b] = colorSeveridad(SEVERIDAD[p.categoria] ?? 0.5);
          const grad = ctx.createRadialGradient(pt.x, pt.y, 0, pt.x, pt.y, radio);
          grad.addColorStop(0, `rgba(${r},${g},${b},${opacidad})`);
          grad.addColorStop(0.35, `rgba(${r},${g},${b},${(opacidad * 0.45).toFixed(3)})`);
          grad.addColorStop(1, `rgba(${r},${g},${b},0)`);
          ctx.fillStyle = grad;
          ctx.beginPath();
          ctx.arc(pt.x, pt.y, radio, 0, Math.PI * 2);
          ctx.fill();
        }
      },
    })
  : null;

/*
 * --------------------
 * puntosCalor: [ PuntoMapa ], puntosMarcadores: [ PuntoMapa ] --> pintarPuntos() -->
 * --------------------
 */
function pintarPuntos(puntosCalor = [], puntosMarcadores = []) {
  if (!mapa) return;
  if (capaCalor) mapa.removeLayer(capaCalor);
  if (capaMarcadores) mapa.removeLayer(capaMarcadores);
  capaCalor = null;
  capaMarcadores = null;

  if (puntosCalor.length > 0) {
    capaCalor = new CapaCalor();
    capaCalor.addTo(mapa);
    capaCalor.setDatos(puntosCalor);
  }

  if (puntosMarcadores.length === 0) return;
  capaMarcadores = globalThis.L.layerGroup().addTo(mapa);
  for (const punto of puntosMarcadores) {
    const latitud = Number(punto.latitud);
    const longitud = Number(punto.longitud);
    const oficial = punto.origen === "oficial";
    const marcador = globalThis.L.circleMarker([latitud, longitud], {
      radius: radioMarcador(latitud, mapa.getZoom()) * (oficial ? 1.2 : 1),
      color: oficial ? "#6c3bbf" : "#ffffff",
      weight: oficial ? 4 : 3,
      dashArray: oficial ? "3 2" : null,
      fillColor: punto.color || COLOR_POR_DEFECTO.sin_datos,
      fillOpacity: 1,
    });
    marcador._latitudPunto = latitud;
    marcador._oficial = oficial;
    marcador.bindTooltip(
      `<b>${escapar(punto.nombre)}</b><br>` +
        `<small>${oficial ? "Estación oficial" : "Sensor portador"}</small><br>` +
        `${escapar(punto.contaminante)}: ${escapar(punto.valor)} ${escapar(punto.unidad)}`
    );
    marcador.on("click", () =>
      oficial ? cargarEstacion(punto.id_estacion) : cargarZona(punto.id_nodo)
    );
    marcador.addTo(capaMarcadores);
  }
}

function ajustarTamanoMarcadores() {
  if (!mapa || !capaMarcadores) return;
  const zoom = mapa.getZoom();
  capaMarcadores.eachLayer((marcador) => {
    const lat = Number(marcador._latitudPunto ?? marcador.getLatLng()?.lat ?? CENTRO_GANDIA[0]);
    marcador.setRadius(radioMarcador(lat, zoom) * (marcador._oficial ? 1.2 : 1));
  });
}

function valorEje(valor) {
  return Math.abs(valor) >= 100 ? String(Math.round(valor)) : valor.toFixed(1);
}

function graficaEvolucion(historial, unidad) {
  const valores = historial.map((p) => Number(p.valor));
  const maximo = Math.max(...valores);
  const minimo = Math.min(...valores);
  const rango = maximo - minimo || 1;
  const minEje = minimo - rango * 0.1;
  const maxEje = maximo + rango * 0.1;
  const rangoEje = maxEje - minEje;
  const ancho = 360;
  const alto = 100;
  const paso = historial.length > 1 ? ancho / (historial.length - 1) : 0;
  const puntos = historial
    .map((p, i) => {
      const x = Math.round(i * paso);
      const y = Math.round(alto - 8 - ((Number(p.valor) - minEje) / rangoEje) * (alto - 20));
      return `${x} ${y}`;
    })
    .join(" ");
  const etiquetasY = [maxEje, (maxEje + minEje) / 2, minEje]
    .map((valor) => `<span>${valorEje(valor)}</span>`)
    .join("");

  return `
    <div class="trend">
      Evolución reciente
      <small>${escapar(unidad)}</small>
    </div>
    <div class="chart" role="img" aria-label="Gráfica de evolución de ${escapar(unidad)}">
      <div class="chart-cuerpo">
        <div class="chart-eje-y" aria-hidden="true">${etiquetasY}</div>
        <div class="chart-lienzo">
          <svg viewBox="0 0 ${ancho} ${alto}" preserveAspectRatio="none">
            <polygon points="0 ${alto} ${puntos} ${ancho} ${alto}" fill="#eaf4f8"></polygon>
            <polyline points="${puntos}" fill="none" stroke="#198db1" stroke-width="3"></polyline>
          </svg>
        </div>
      </div>
      <div class="chart-fechas">
        <span>${formatearFecha(historial[0].fecha_hora)}</span>
        <span>${formatearFecha(historial[historial.length - 1].fecha_hora)}</span>
      </div>
    </div>`;
}

function pintarZona(zona) {
  if (!panel) return;
  if (!zona) {
    zonaActual = null;
    modoGuia = false;
    panel.innerHTML = `
      <small>DETALLE DE LA ZONA</small>
      <h2>Selecciona una zona</h2>
      <p class="zone-hint">Pulsa un punto del mapa para ver sus valores y su evolución.</p>`;
    return;
  }

  const actual = zona.actual;
  const color = actual?.color || COLOR_POR_DEFECTO.sin_datos;
  const categoria = ETIQUETA_CATEGORIA[actual?.categoria] || "Sin datos";
  const ubicacion =
    zona.latitud !== null && zona.longitud !== null
      ? `${Number(zona.latitud).toFixed(5)}, ${Number(zona.longitud).toFixed(5)}`
      : "ubicación no disponible";

  const bloqueActual = actual
    ? `<div class="quality" style="border-color:${color}55;background:${color}14">
         <b style="color:${color}">●</b>
         <span>
           <strong>${escapar(categoria)}</strong>
           <small>${escapar(zona.contaminante)} · ${escapar(ubicacion)}</small>
         </span>
       </div>
       <p class="label">Contaminante principal</p>
       <div class="reading">
         <b>${escapar(zona.contaminante)}</b>
         <strong>${escapar(actual.valor)}<small>${escapar(zona.unidad)}</small></strong>
       </div>
       <p class="zone-hint">Medición: ${formatearFecha(actual.fecha_hora)}</p>`
    : `<p class="zone-hint">No hay mediciones disponibles para esta zona.</p>`;

  const bloqueGrafica =
    actual && zona.historial.length >= 2 ? graficaEvolucion(zona.historial, zona.unidad) : "";

  const origen =
    zona.origen === "oficial"
      ? `Estación oficial${zona.fuente ? ` · ${zona.fuente}` : ""}`
      : "Sensor portador";

  zonaActual = zona;
  modoGuia = false;
  panel.innerHTML = `
    <small>${escapar(zona.nombre)} · ${escapar(origen)}</small>
    <h2>${escapar(zona.contaminante)} · ${escapar(ubicacion)}</h2>
    ${bloqueActual}
    ${bloqueGrafica}
    ${bloqueConsejoCalidad(actual?.categoria)}
    <button type="button" class="zona-compartir" data-compartir>Compartir zona</button>`;
}

/*
 * --------------------
 * () --> compartirZonaActual() -->
 * --------------------
 */
function compartirZonaActual(boton) {
  if (!zonaActual) return;
  const oficial = zonaActual.origen === "oficial";
  const centro = mapa?.getCenter();
  const enlace = construirEnlace({
    base: `${location.origin}${location.pathname}`,
    idNodo: oficial ? undefined : zonaActual.id_nodo,
    idEstacion: oficial ? zonaActual.id_estacion : undefined,
    lat: centro?.lat ?? zonaActual.latitud,
    lon: centro?.lng ?? zonaActual.longitud,
    zoom: mapa?.getZoom(),
  });
  if (enlace) compartirEnlace(enlace, boton);
}

/*
 * --------------------
 * url: Text --> compartirEnlace() -->
 * --------------------
 */
async function compartirEnlace(url, boton) {
  const avisar = (texto) => {
    if (!boton) return;
    const anterior = boton.textContent;
    boton.textContent = texto;
    setTimeout(() => {
      if (boton.isConnected) boton.textContent = anterior;
    }, 2500);
  };
  if (navigator.share) {
    try {
      await navigator.share({ title: "QueAire", url });
      return;
    } catch (error) {
      if (error?.name === "AbortError") return;
    }
  }
  try {
    await navigator.clipboard.writeText(url);
    avisar("Enlace copiado");
  } catch {
    avisar("Copia el enlace manualmente");
    globalThis.prompt?.("Copia el enlace de la zona:", url);
  }
}

panel?.addEventListener("click", (e) => {
  const compartir = e.target.closest("[data-compartir]");
  if (compartir) {
    compartirZonaActual(compartir);
    return;
  }
  const boton = e.target.closest("[data-perfil]");
  if (!boton) return;
  perfilCalidad = boton.getAttribute("data-perfil") || "general";
  if (modoGuia) {
    pintarGuiaCalidad();
  } else if (zonaActual) {
    pintarZona(zonaActual);
  }
});

async function cargarZona(idNodo) {
  const resultado = await logicaProxy.obtenerDetalleZona(idNodo);
  if (!resultado.ok) {
    mostrarEstado(resultado.mensaje || "No se ha podido cargar la zona.");
    return;
  }
  pintarZona(resultado.zona);
}

async function cargarEstacion(idEstacion) {
  const resultado = await logicaProxy.obtenerDetalleEstacion(idEstacion);
  if (!resultado.ok) {
    mostrarEstado(resultado.mensaje || "No se ha podido cargar la estación.");
    return;
  }
  pintarZona(resultado.zona);
}

/*
 * --------------------
 * () --> leerFiltros() --> Filtros
 * --------------------
 */
function leerFiltros() {
  return {
    contaminante: filtroContaminante?.value || "",
    origen: filtroOrigen?.value || "ambos",
    categoria: filtroCategoria?.value || "",
    antiguedad: filtroAntiguedad?.value || "todo",
  };
}

/*
 * --------------------
 * () --> leerCapas() --> Capas
 * --------------------
 */
function leerCapas() {
  return {
    calor: Boolean(capaCalorCheck?.checked),
    marcadores: Boolean(capaMarcadoresCheck?.checked),
    estaciones: Boolean(capaEstacionesCheck?.checked),
  };
}

/*
 * --------------------
 * () --> sincronizarFiltros() -->
 * --------------------
 */
function sincronizarFiltros() {
  if (filtroContaminante) filtroContaminante.value = filtros.contaminante;
  if (filtroOrigen) filtroOrigen.value = filtros.origen;
  if (filtroCategoria) filtroCategoria.value = filtros.categoria;
  if (filtroAntiguedad) filtroAntiguedad.value = filtros.antiguedad;
  if (capaCalorCheck) capaCalorCheck.checked = capas.calor;
  if (capaMarcadoresCheck) capaMarcadoresCheck.checked = capas.marcadores;
  if (capaEstacionesCheck) capaEstacionesCheck.checked = capas.estaciones;
}

/*
 * --------------------
 * () --> repintarMapa() -->
 * --------------------
 */
function repintarMapa() {
  const { calor, marcadores, visibles } = separarCapas(puntosCargados, capas);
  pintarPuntos(calor, marcadores);
  pintarLeyenda(visibles, marcadores.some((punto) => punto.origen === "oficial"));
  if (visibles.length === 0) {
    mostrarEstado("Sin datos para los filtros elegidos");
    if (actualizacion) actualizacion.textContent = "● Sin datos";
    return;
  }
  mostrarEstado(null);
  const ultima = visibles
    .map((p) => p.fecha_hora)
    .sort()
    .pop();
  if (actualizacion) actualizacion.textContent = `● Última actualización: ${formatearFecha(ultima)}`;
}

/*
 * --------------------
 * () --> recargarPuntos() --> { ok, mensaje, puntos }
 * --------------------
 */
async function recargarPuntos() {
  if (!sesion || !mapa) return;
  const seq = ++cargarSeq;
  const resultado = await logicaProxy.obtenerPuntosMapa(filtros);
  if (seq !== cargarSeq) return;
  if (!resultado.ok) {
    mostrarEstado(resultado.mensaje || "Inicia sesión para ver el mapa en directo.");
    if (actualizacion) actualizacion.textContent = "● Sin datos";
    return;
  }
  puntosCargados = resultado.puntos;
  repintarMapa();
  iniciarSeguimientoUbicacion();
}

/*
 * --------------------
 * () --> aplicarEnlaceEntrante() -->
 * --------------------
 */
async function aplicarEnlaceEntrante() {
  const enlace = parsearEnlace(location.search);
  if (!enlace.valido) return;
  if (enlace.vista) {
    siguiendoUbicacion = false;
    mapa.setView([enlace.lat, enlace.lon], enlace.zoom ?? ZOOM_INICIAL, { animate: false });
  }
  if (enlace.zona?.tipo === "estacion") {
    await cargarEstacion(enlace.zona.id);
  } else if (enlace.zona?.tipo === "nodo") {
    await cargarZona(enlace.zona.id);
  }
}

async function iniciar() {
  if (!sesion) return;
  if (!mapa) {
    mostrarEstado("No se ha podido cargar el mapa interactivo.");
    return;
  }
  sincronizarFiltros();
  await recargarPuntos();
  await aplicarEnlaceEntrante();
}

botonUbicacion?.addEventListener("click", solicitarUbicacion);
buscarBtn?.addEventListener("click", ejecutarBusqueda);
buscarInput?.addEventListener("keydown", (e) => {
  if (e.key === "Enter") {
    e.preventDefault();
    ejecutarBusqueda();
  }
  if (e.key === "Escape") ocultarSugerencias();
});
buscarInput?.addEventListener("input", () => {
  if (String(buscarInput.value || "").trim().length < 3) {
    ocultarSugerencias();
  }
});
document.addEventListener("click", (e) => {
  if (sugerenciasEl && !sugerenciasEl.contains(e.target) && e.target !== buscarInput && e.target !== buscarBtn) {
    ocultarSugerencias();
  }
});

for (const selector of [filtroContaminante, filtroOrigen, filtroCategoria, filtroAntiguedad]) {
  selector?.addEventListener("change", () => {
    filtros = leerFiltros();
    recargarPuntos();
  });
}
for (const selector of [capaCalorCheck, capaMarcadoresCheck, capaEstacionesCheck]) {
  selector?.addEventListener("change", () => {
    capas = leerCapas();
    repintarMapa();
  });
}
filtrosLimpiar?.addEventListener("click", () => {
  filtros = filtrosVacios();
  capas = { ...CAPAS_POR_DEFECTO };
  sincronizarFiltros();
  recargarPuntos();
});

iniciar();



