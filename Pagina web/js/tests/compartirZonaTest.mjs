/**
 * Tests puros de enlaces compartibles de H38 (Node).
 * Ejecutar: node "Pagina web/js/tests/compartirZonaTest.mjs"
 */
import { construirEnlace, parsearEnlace } from "../compartirZona.js";

let fallos = 0;

function afirmar(condicion, mensaje) {
  if (condicion) {
    console.log(`OK  ${mensaje}`);
    return;
  }
  fallos += 1;
  console.error(`FALLO  ${mensaje}`);
}

const base = "https://rsanrod1.upv.edu.es/user.html";
const enlaceNodo = construirEnlace({
  base,
  idNodo: 7,
  lat: 38.974812345,
  lon: -0.165512345,
  zoom: 15.5,
});
afirmar(
  enlaceNodo === `${base}?id_nodo=7&lat=38.97481&lon=-0.16551&zoom=15.5`,
  "construirEnlace genera id_nodo y vista redondeada sin exponer valores"
);

const enlaceEstacion = construirEnlace({
  base: "http://localhost/user.html/",
  idEstacion: 3,
  idNodo: 7,
  lat: 39.479,
  lon: -0.369,
  zoom: 16,
});
afirmar(
  enlaceEstacion === "http://localhost/user.html?id_estacion=3&lat=39.479&lon=-0.369&zoom=16",
  "construirEnlace prioriza id_estacion y normaliza la barra final"
);

afirmar(construirEnlace({ base: "" }) === "", "construirEnlace sin base devuelve vacío");
afirmar(
  construirEnlace({ base, idNodo: 0, idEstacion: -1, lat: 91, lon: -181, zoom: 99 }) === base,
  "construirEnlace descarta identificadores y coordenadas fuera de rango"
);
afirmar(
  construirEnlace({ base, idNodo: 7, lat: 38.97 }) === `${base}?id_nodo=7`,
  "construirEnlace no añade zoom sin par de coordenadas"
);

const idaNodo = parsearEnlace(enlaceNodo.slice(base.length));
afirmar(
  idaNodo.valido && idaNodo.vista && idaNodo.zona.tipo === "nodo" && idaNodo.zona.id === 7
  && idaNodo.lat === 38.97481 && idaNodo.lon === -0.16551 && idaNodo.zoom === 15.5,
  "parsearEnlace recupera nodo y vista"
);
const idaEstacion = parsearEnlace("?id_estacion=3&id_nodo=7&lat=39.479&lon=-0.369");
afirmar(idaEstacion.zona.tipo === "estacion" && idaEstacion.zona.id === 3, "parsearEnlace prioriza estación");
afirmar(parsearEnlace("?id_nodo=x&lat=abc&lon=&zoom=99").valido === false, "parsearEnlace ignora parámetros inválidos");
afirmar(parsearEnlace("?lat=38.97&lon=-0.16").valido === true && parsearEnlace("?lat=38.97&lon=-0.16").zona === null,
  "parsearEnlace acepta vista sin zona");
afirmar(parsearEnlace("").valido === false, "parsearEnlace sin parámetros no abre nada");

if (fallos > 0) {
  console.error(`\n${fallos} fallo(s)`);
  process.exit(1);
}
console.log("\nTodos los tests de compartirZona OK");
