/**
 * Tests puros de filtros y capas de H32 (Node).
 * Ejecutar: node "Pagina web/js/tests/filtrosMapaTest.mjs"
 */
import {
  CAPAS_POR_DEFECTO,
  CATEGORIAS,
  CONTAMINANTES,
  ORIGENES,
  ANTIGUEDADES,
  construirConsulta,
  esOficial,
  filtrosVacios,
  separarCapas,
  utcDesde,
} from "../filtrosMapa.js";

let fallos = 0;

function afirmar(condicion, mensaje) {
  if (condicion) {
    console.log(`OK  ${mensaje}`);
    return;
  }
  fallos += 1;
  console.error(`FALLO  ${mensaje}`);
}

afirmar(
  CONTAMINANTES.join(",") === "CO2,PM2.5,NO2,O3"
  && ORIGENES.join(",") === "ambos,portador,oficial"
  && CATEGORIAS.length === 5
  && Object.keys(ANTIGUEDADES).join(",") === "todo,24h,7d,30d",
  "filtrosMapa expone los catálogos locales de H32"
);
afirmar(construirConsulta(filtrosVacios()) === "", "sin filtros no añade consulta");

const ahora = Date.parse("2026-11-19T12:00:00Z");
afirmar(utcDesde(24, ahora) === "2026-11-18 12:00:00", "utcDesde calcula el corte en UTC");
const params = new URLSearchParams(construirConsulta({
  contaminante: "PM2.5",
  origen: "portador",
  categoria: "mala",
  antiguedad: "7d",
}, ahora));
afirmar(
  params.get("contaminante") === "PM2.5"
  && params.get("origen") === "portador"
  && params.get("categoria") === "mala"
  && params.get("desde") === "2026-11-12 12:00:00",
  "construirConsulta serializa todos los filtros con codificación"
);
afirmar(
  construirConsulta({ contaminante: "SO2", origen: "otro", categoria: "x", antiguedad: "99d" }, ahora) === "",
  "construirConsulta ignora valores fuera de catálogo"
);
afirmar(
  construirConsulta({ origen: "ambos", antiguedad: "todo" }, ahora) === "",
  "construirConsulta omite ambos/todo para conservar compatibilidad"
);

const portador = { id_nodo: 1, origen: "portador" };
const oficial = { id_estacion: 3, origen: "oficial" };
afirmar(esOficial(portador) === false && esOficial(oficial) === true, "esOficial distingue procedencia");

const todos = [portador, oficial];
const defecto = separarCapas(todos, CAPAS_POR_DEFECTO);
afirmar(defecto.calor.length === 2 && defecto.marcadores.length === 2 && defecto.visibles.length === 2,
  "por defecto calor y ambos tipos de marcadores están visibles");

const sinMarcadores = separarCapas(todos, { calor: true, marcadores: false, estaciones: false });
afirmar(sinMarcadores.calor.length === 2 && sinMarcadores.marcadores.length === 0 && sinMarcadores.visibles.length === 2,
  "apagar los marcadores deja solo la capa de calor");

const soloOficiales = separarCapas(todos, { calor: false, marcadores: false, estaciones: true });
afirmar(soloOficiales.calor.length === 0 && soloOficiales.marcadores.length === 1
  && soloOficiales.marcadores[0] === oficial,
  "la capa de estaciones oficiales es independiente de la de marcadores");

const vacio = separarCapas(todos, { calor: false, marcadores: false, estaciones: false });
afirmar(vacio.visibles.length === 0, "apagar las tres capas deja sin puntos visibles");

if (fallos > 0) {
  console.error(`\n${fallos} fallo(s)`);
  process.exit(1);
}
console.log("\nTodos los tests de filtrosMapa OK");
