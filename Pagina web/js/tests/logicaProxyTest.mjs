/**
 * Tests críticos de LogicaProxy (Node).
 * Ejecutar: node "Pagina web/js/tests/logicaProxyTest.mjs"
 */
import { crearLogicaProxy } from "../logicaProxy.js";

let fallos = 0;

function afirmar(condicion, mensaje) {
  if (condicion) {
    console.log(`OK  ${mensaje}`);
    return;
  }
  fallos += 1;
  console.error(`FALLO  ${mensaje}`);
}

function memoria() {
  const datos = new Map();
  return {
    getItem(clave) {
      return datos.has(clave) ? datos.get(clave) : null;
    },
    setItem(clave, valor) {
      datos.set(clave, String(valor));
    },
    removeItem(clave) {
      datos.delete(clave);
    },
  };
}

function fetchFalso(respuestas) {
  const llamadas = [];
  const impl = async (url, opciones = {}) => {
    llamadas.push({ url, opciones });
    const clave = `${opciones.method || "GET"} ${url}`;
    const respuesta = respuestas[clave] ?? respuestas["*"] ?? { ok: false, mensaje: "no mock" };
    return {
      ok: respuesta.ok !== false,
      async json() {
        return typeof respuesta === "function" ? respuesta(url, opciones) : respuesta;
      },
    };
  };
  impl.llamadas = llamadas;
  return impl;
}

const almacen = memoria();
const fetchImpl = fetchFalso({
  "POST http://localhost/api/login": {
    ok: true,
    mensaje: "Sesión iniciada.",
    token: "tok.abc.def",
    usuario: { id_usuario: 1, nombre: "Ana", apellidos: "Pérez", email: "ana@correo.com", rol: "usuario", foto: "/perfiles/u_1.png" },
  },
  "GET http://localhost/api/sesion": {
    ok: true,
    mensaje: "Sesión válida.",
    usuario: { id_usuario: 1, nombre: "Ana", apellidos: "Pérez", email: "ana@correo.com", rol: "usuario", foto: "/perfiles/u_1.png" },
  },
  "POST http://localhost/api/logout": { ok: true, mensaje: "Sesión cerrada." },
});

const proxy = crearLogicaProxy({
  fetchImpl,
  almacenamiento: almacen,
  apiBase: "http://localhost",
  ahora: () => Date.now(),
});

afirmar(proxy.urlRecurso("/perfiles/u_1.png") === "http://localhost/perfiles/u_1.png", "urlRecurso antepone apiBase");
afirmar(proxy.urlRecurso("http://cdn/x.png") === "http://cdn/x.png", "urlRecurso no altera URLs absolutas");

const login = await proxy.iniciarSesion("ana@correo.com", "Test1234!");
afirmar(login.ok === true && login.token === "tok.abc.def", "iniciarSesion guarda ResultadoAuth ok");
afirmar(proxy.sesionActual()?.email === "ana@correo.com", "sesionActual refleja el login");

const sesion = await proxy.comprobarSesion(login.token);
afirmar(sesion.ok === true && sesion.token === login.token, "comprobarSesion(token) valida con Bearer");
afirmar(
  fetchImpl.llamadas.some((l) => l.url.endsWith("/api/sesion") && l.opciones.headers?.Authorization === "Bearer tok.abc.def"),
  "comprobarSesion envía Authorization con el token recibido"
);

const cerrado = await proxy.cerrarSesion(login.token);
afirmar(cerrado === true, "cerrarSesion(token) devuelve verdadero");
afirmar(proxy.sesionActual() === null, "cerrarSesion borra la credencial local");

const fetchBuscar = fetchFalso({
  "*": (url) => {
    if (String(url).includes("nominatim.openstreetmap.org/search")) {
      return [
        { display_name: "Gandia, Valencia, España", lat: "38.9667", lon: "-0.1833", place_rank: 20 },
        { display_name: "Gandia Playa", lat: "39.0090", lon: "-0.1660", place_rank: 14 },
      ];
    }
    return {};
  },
});
const proxyBuscar = crearLogicaProxy({
  fetchImpl: fetchBuscar,
  almacenamiento: memoria(),
  almacenamientoPersistente: memoria(),
  apiBase: "http://localhost",
});
const corto = await proxyBuscar.buscarUbicacionMapa("Ga");
afirmar(corto.ok === false && corto.resultados.length === 0, "buscarUbicacionMapa rechaza texto corto");
const busqueda = await proxyBuscar.buscarUbicacionMapa("Gandia");
afirmar(busqueda.ok === true && busqueda.resultados.length === 2, "buscarUbicacionMapa devuelve resultados normalizados");
afirmar(busqueda.resultados[0].zoom === 16 && busqueda.resultados[1].zoom === 14, "buscarUbicacionMapa calcula zoom por place_rank");
afirmar(
  fetchBuscar.llamadas.some((l) => String(l.url).includes("/search?format=jsonv2") && String(l.url).includes("q=Gandia")),
  "buscarUbicacionMapa consulta Nominatim con la query codificada"
);

afirmar(
  fetchImpl.llamadas.some((l) => l.url.endsWith("/api/logout") && l.opciones.headers?.Authorization === "Bearer tok.abc.def"),
  "cerrarSesion avisa al API con el token"
);

const sinToken = await proxy.comprobarSesion("");
afirmar(sinToken.ok === false && sinToken.mensaje === "No hay sesión.", "comprobarSesion('') sin fetch si no hay token");

const guia = proxy.guiaCalidad();
afirmar(guia.categorias.length === 5 && guia.perfiles.length === 3, "guiaCalidad expone 5 categorías y 3 perfiles");
afirmar(
  guia.explicacion.calibrado.includes("0,3") && guia.explicacion.oficiales.includes("no se les aplica"),
  "guiaCalidad explica la EMA y que las oficiales no se suavizan"
);
const consejoGeneral = proxy.consejoCalidad("mala", "general");
const consejoRespiratorio = proxy.consejoCalidad("mala", "respiratorio");
afirmar(consejoGeneral.etiqueta === "Mala" && consejoGeneral.consejo !== consejoRespiratorio.consejo, "consejoCalidad adapta el mensaje al perfil");
afirmar(proxy.consejoCalidad("desconocida", "desconocido").etiqueta === "Sin datos", "consejoCalidad cae a sin_datos/general");

const fetchFiltros = fetchFalso({
  "*": {
    ok: true,
    mensaje: "Puntos del mapa cargados.",
    token: "tok.abc.def",
    usuario: { id_usuario: 1, nombre: "Ana", apellidos: "Pérez", email: "ana@correo.com", rol: "usuario" },
    puntos: [{ id_nodo: 1 }],
  },
});
const proxyFiltros = crearLogicaProxy({
  fetchImpl: fetchFiltros,
  almacenamiento: memoria(),
  apiBase: "http://localhost",
  ahora: () => Date.now(),
});
await proxyFiltros.iniciarSesion("ana@correo.com", "Test1234!");
const puntosFiltrados = await proxyFiltros.obtenerPuntosMapa({
  contaminante: "CO2",
  origen: "portador",
  categoria: "mala",
  antiguedad: "24h",
});
const llamadaMapa = fetchFiltros.llamadas.find((l) => String(l.url).includes("/api/mapa?"));
const urlMapa = new URL(llamadaMapa?.url);
afirmar(
  puntosFiltrados.ok === true
  && urlMapa.searchParams.get("contaminante") === "CO2"
  && urlMapa.searchParams.get("origen") === "portador"
  && urlMapa.searchParams.get("categoria") === "mala"
  && /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(urlMapa.searchParams.get("desde") || "")
  && llamadaMapa.opciones.headers?.Authorization === "Bearer tok.abc.def",
  "obtenerPuntosMapa envía los filtros en la query con Authorization"
);
await proxyFiltros.obtenerPuntosMapa();
afirmar(
  fetchFiltros.llamadas.filter((l) => String(l.url).startsWith("http://localhost/api/mapa")).length === 2,
  "obtenerPuntosMapa sin filtros mantiene /api/mapa sin query"
);

if (fallos > 0) {
  console.error(`\n${fallos} fallo(s)`);
  process.exit(1);
}
console.log("\nTodos los tests de LogicaProxy OK");
