/**
 * --------------------
 * CD: ( Texto --> EnlaceZona ), ( EnlaceZona --> Texto )
 * CC: Parámetros de enlace `?id_nodo=`, `?id_estacion=` y `?lat=&lon=&zoom=` de H38;
 *     receptor autenticado en `user.html` y mismos límites que `/api/mapa/zona/{id}`.
 * GR: Módulo puro, sin estado ni red; no expone valores de mediciones (RNF-09).
 * --------------------
 */

const ID_MAXIMO = 2147483647;
const ZOOM_MINIMO = 1;
const ZOOM_MAXIMO = 20;

function enteroPositivo(valor) {
  const texto = String(valor ?? "").trim();
  if (!/^\d+$/.test(texto)) return null;
  const numero = Number(texto);
  return numero > 0 && numero <= ID_MAXIMO ? numero : null;
}

function numeroEnRango(valor, minimo, maximo) {
  const texto = String(valor ?? "").trim();
  if (texto === "") return null;
  const numero = Number(texto);
  return Number.isFinite(numero) && numero >= minimo && numero <= maximo ? numero : null;
}

/*
 * --------------------
 * busqueda: Text --> EnlaceZona
 * --------------------
 */
export function parsearEnlace(busqueda = "") {
  const texto = String(busqueda || "");
  const consulta = texto.startsWith("?") ? texto.slice(1) : texto;
  const params = new URLSearchParams(consulta);
  const idNodo = enteroPositivo(params.get("id_nodo"));
  const idEstacion = enteroPositivo(params.get("id_estacion"));
  const lat = numeroEnRango(params.get("lat"), -90, 90);
  const lon = numeroEnRango(params.get("lon"), -180, 180);
  const zoom = numeroEnRango(params.get("zoom"), ZOOM_MINIMO, ZOOM_MAXIMO);
  const zona = idEstacion !== null
    ? { tipo: "estacion", id: idEstacion }
    : idNodo !== null
      ? { tipo: "nodo", id: idNodo }
      : null;
  const vista = lat !== null && lon !== null;
  return {
    zona,
    lat,
    lon,
    zoom,
    vista,
    valido: zona !== null || vista,
  };
}

/*
 * --------------------
 * { base, idNodo, idEstacion, lat, lon, zoom } --> enlace: Text
 * --------------------
 */
export function construirEnlace({ base, idNodo, idEstacion, lat, lon, zoom } = {}) {
  const destino = String(base ?? "").trim().replace(/\/+$/, "");
  if (!destino) return "";

  const params = new URLSearchParams();
  const estacion = enteroPositivo(idEstacion);
  const nodo = enteroPositivo(idNodo);
  if (estacion !== null) {
    params.set("id_estacion", String(estacion));
  } else if (nodo !== null) {
    params.set("id_nodo", String(nodo));
  }

  const latitud = numeroEnRango(lat, -90, 90);
  const longitud = numeroEnRango(lon, -180, 180);
  if (latitud !== null && longitud !== null) {
    params.set("lat", String(Number(latitud.toFixed(5))));
    params.set("lon", String(Number(longitud.toFixed(5))));
    const nivel = numeroEnRango(zoom, ZOOM_MINIMO, ZOOM_MAXIMO);
    if (nivel !== null) params.set("zoom", String(Number(nivel.toFixed(2))));
  }

  const consulta = params.toString();
  return consulta ? `${destino}?${consulta}` : destino;
}
