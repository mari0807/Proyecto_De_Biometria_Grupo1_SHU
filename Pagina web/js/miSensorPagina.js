import { logicaProxy } from "./logicaProxy.js";
import { actualizarLogoInicio } from "./perfilUi.js";

const params = new URLSearchParams(location.search);
const idUsuarioAdmin = Number(params.get("id_usuario") || 0) || null;
const modoAdmin = params.get("desde") === "admin" && idUsuarioAdmin;
const nombrePortador = String(params.get("nombre") || "").trim();
const volverUrl = modoAdmin ? "admin.html#actividad" : "user.html";
const optsUsuario = modoAdmin ? { idUsuario: idUsuarioAdmin } : {};

const estado = document.querySelector("#sensor-estado");
const vacio = document.querySelector("#sensor-vacio");
const vacioTexto = document.querySelector("#sensor-vacio-texto");
const contenido = document.querySelector("#sensor-contenido");
const nombre = document.querySelector("#sensor-nombre");
const vinculo = document.querySelector("#sensor-vinculo");
const enchufado = document.querySelector("#sensor-enchufado");
const midiendo = document.querySelector("#sensor-midiendo");
const ultima = document.querySelector("#sensor-ultima");
const valor = document.querySelector("#sensor-valor");
const detalle = document.querySelector("#sensor-detalle");
const fecha = document.querySelector("#sensor-fecha");
const sinMedicion = document.querySelector("#sensor-sin-medicion");
const btnActualizar = document.querySelector("#btn-actualizar-sensor");

function mostrar(nodo, texto, ok = false) {
  if (!nodo) return;
  nodo.hidden = !texto;
  if (!texto) return;
  nodo.className = `form-message ${ok ? "ok" : "error"}`;
  nodo.textContent = texto;
}

function formatearFecha(fechaHora) {
  const texto = String(fechaHora ?? "");
  const coincide = texto.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
  if (!coincide) return texto || "—";
  const [, anio, mes, dia, hora, minuto] = coincide;
  return `${dia}/${mes}/${anio} ${hora}:${minuto} UTC`;
}

function pintar(sensor) {
  if (!sensor) {
    contenido.hidden = true;
    vacio.hidden = false;
    vacioTexto.textContent = modoAdmin
      ? "Este usuario no tiene ningún sensor vinculado."
      : "No tienes ningún sensor vinculado a tu cuenta.";
    return;
  }

  vacio.hidden = true;
  contenido.hidden = false;
  nombre.textContent = sensor.nombre || `Sensor #${sensor.id_nodo}`;
  vinculo.textContent = sensor.vinculado ? "Sensor vinculado a la cuenta" : "No vinculado";

  enchufado.textContent = sensor.enchufado ? "Enchufado / en línea" : "Apagado o sin conexión";
  enchufado.className = `sensor-pill${sensor.enchufado ? "" : " off"}`;

  const hayMedicion = Boolean(sensor.ultima_medicion);
  midiendo.textContent = hayMedicion && sensor.enchufado
    ? "Midiendo / con datos recientes"
    : hayMedicion
      ? "Última medición conocida"
      : "Sin mediciones";
  midiendo.className = "sensor-pill muted";

  if (!hayMedicion) {
    ultima.hidden = true;
    sinMedicion.hidden = false;
    return;
  }

  ultima.hidden = false;
  sinMedicion.hidden = true;
  const m = sensor.ultima_medicion;
  valor.textContent = `${m.valor} ${m.unidad || ""}`.trim();
  valor.style.color = m.color || "#145a91";
  detalle.textContent = `${m.contaminante || "Contaminante"} · ${m.categoria || "sin_datos"}`;
  fecha.textContent = `Registrada: ${formatearFecha(m.fecha_hora)}`;
}

async function cargar() {
  mostrar(estado, "Consultando sensor…", true);
  const resultado = await logicaProxy.obtenerMiSensor(optsUsuario);
  if (!resultado.ok) {
    mostrar(estado, resultado.mensaje || "No se ha podido consultar el sensor.");
    contenido.hidden = true;
    vacio.hidden = true;
    return;
  }
  mostrar(estado, "");
  pintar(resultado.sensor);
}

btnActualizar?.addEventListener("click", () => cargar());

const tokenLocal = logicaProxy.sesionActual()?.token || "";
const sesion = await logicaProxy.comprobarSesion(tokenLocal);
const rol = String(sesion.usuario?.rol || "").toLowerCase();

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
    if (titulo) titulo.textContent = nombrePortador ? `Sensor de ${nombrePortador}` : "Estado del sensor";
    if (sub) sub.textContent = "Estado y última medición del sensor del portador.";
    document.title = `${titulo?.textContent || "Sensor"} | QuAire`;
  }

  document.body.hidden = false;
  await cargar();
}
