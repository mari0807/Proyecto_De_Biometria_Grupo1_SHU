/* --------------------
 * CD: filtrosMapa = ( [ Punto ] x Capas --> [ Punto ] ), Filtros --> consulta
 * CC: Catálogo local de CONTAMINANTE/UMBRAL (bd/plesk/seed.sql:48-81), réplica
 *     de validación de ApiMapa.php y de los switches de H32 en web y app.
 * GR: Módulo puro, sin estado ni red; seguro entre llamadas y entornos.
 * -------------------- */

export const CONTAMINANTES = ["CO2", "PM2.5", "NO2", "O3"];
export const ORIGENES = ["ambos", "portador", "oficial"];
export const CATEGORIAS = ["buena", "moderada", "mala", "muy_mala", "sin_datos"];
export const ANTIGUEDADES = { todo: 0, "24h": 24, "7d": 168, "30d": 720 };
export const CAPAS_POR_DEFECTO = { calor: true, marcadores: true, estaciones: true };

/** -------------------- () --> Filtros -------------------- */
export function filtrosVacios() {
  return { contaminante: "", origen: "ambos", categoria: "", antiguedad: "todo" };
}

/** -------------------- horas: N, agora: N --> UTC: Text -------------------- */
export function utcDesde(horas, ahora = Date.now()) {
  return new Date(ahora - horas * 3600000).toISOString().slice(0, 19).replace("T", " ");
}

/** -------------------- Filtros, N --> Text -------------------- */
export function construirConsulta(filtros = {}, ahora = Date.now()) {
  const params = new URLSearchParams();
  const contaminante = String(filtros.contaminante || "").trim();
  const origen = String(filtros.origen || "ambos").trim();
  const categoria = String(filtros.categoria || "").trim();
  const antiguedad = String(filtros.antiguedad || "todo").trim();

  if (contaminante && CONTAMINANTES.some((c) => c.toLowerCase() === contaminante.toLowerCase())) {
    params.set("contaminante", contaminante);
  }
  if (ORIGENES.includes(origen) && origen !== "ambos") {
    params.set("origen", origen);
  }
  if (CATEGORIAS.includes(categoria)) {
    params.set("categoria", categoria);
  }
  const horas = ANTIGUEDADES[antiguedad];
  if (horas) {
    params.set("desde", utcDesde(horas, ahora));
  }
  return params.toString();
}

/** -------------------- punto: Punto --> esOficial: B -------------------- */
export function esOficial(punto) {
  return Boolean(punto) && punto.origen === "oficial";
}

/** -------------------- puntos: [ Punto ], capas: Capas --> (calor, marcadores, visibles) -------------------- */
export function separarCapas(puntos, capas = CAPAS_POR_DEFECTO) {
  const lista = Array.isArray(puntos) ? puntos : [];
  const calor = capas.calor ? lista : [];
  const marcadores = lista.filter((punto) =>
    (capas.marcadores && !esOficial(punto)) || (capas.estaciones && esOficial(punto)));
  const visibles = Array.from(new Set([...calor, ...marcadores]));
  return { calor, marcadores, visibles };
}
