import { abrirGestionUsuarios } from "./adminUsuarios.js";
import { abrirGestionIncidencias } from "./adminIncidencias.js";
import { abrirGestionComunicaciones } from "./adminComunicaciones.js";
import { abrirActividadUsuarios } from "./adminActividad.js";
import { abrirEstadoNodos } from "./adminNodos.js?v=2";
import { abrirInformes } from "./adminInformes.js?v=16";

/**
 * Navegación del panel de administración.
 *
 * Resumen es la vista base; el resto de secciones del menú abren su ventana.
 */

const contenido = document.querySelector("main.content");
const modal = document.querySelector("#modal-seccion");
const modalTitulo = document.querySelector("#seccion-titulo");
const modalKicker = document.querySelector("#seccion-kicker");
const modalTexto = document.querySelector("#seccion-texto");
const enlacesSidebar = [...document.querySelectorAll(".sidebar [data-seccion]")];

const VISTAS = new Set(["resumen"]);

const MODALES = {
  recompensas: {
    kicker: "GESTIÓN ECONÓMICA",
    titulo: "Cobros y recompensas",
    texto: "Gestiona los cobros y las recompensas de la plataforma.",
  },
};

function cambiarHash(seccion) {
  if (location.hash === `#${seccion}`) return;
  history.replaceState(null, "", `#${seccion}`);
}

function scrollArriba() {
  const html = document.documentElement;
  const previo = html.style.scrollBehavior;
  html.style.scrollBehavior = "auto";
  window.scrollTo(0, 0);
  html.style.scrollBehavior = previo;
}

function marcarVista(vista) {
  enlacesSidebar.forEach((enlace) => {
    const activo = enlace.dataset.seccion === vista;
    enlace.classList.toggle("active", activo);
    if (activo) enlace.setAttribute("aria-current", "page");
    else enlace.removeAttribute("aria-current");
  });
}

function mostrarVista(vista) {
  if (!contenido) return;
  contenido.dataset.vista = vista;
  marcarVista(vista);
  scrollArriba();
  cambiarHash(vista);
}

function abrirModal(seccion) {
  const datos = MODALES[seccion];
  if (!datos || !modal) return;
  if (modalKicker) modalKicker.textContent = datos.kicker;
  if (modalTitulo) modalTitulo.textContent = datos.titulo;
  if (modalTexto) modalTexto.textContent = datos.texto;
  modal.hidden = false;
  modal.querySelector(".admin-modal-close")?.focus();
}

function cerrarModal() {
  if (!modal || modal.hidden) return;
  modal.hidden = true;
  const vista = contenido?.dataset.vista || "resumen";
  cambiarHash(vista);
}

function irA(seccion) {
  if (!seccion) return;
  if (VISTAS.has(seccion)) {
    mostrarVista(seccion);
    return;
  }
  if (seccion === "sensores") {
    if (contenido) contenido.dataset.vista = "resumen";
    marcarVista("sensores");
    scrollArriba();
    abrirEstadoNodos();
    return;
  }
  if (seccion === "usuarios") {
    abrirGestionUsuarios();
    return;
  }
  if (seccion === "incidencias") {
    const hiloPendiente = Number(
      new URLSearchParams(
        location.hash.includes("?") ? location.hash.slice(location.hash.indexOf("?") + 1) : ""
      ).get("hilo") || 0
    );
    cambiarHash(hiloPendiente > 0 ? `incidencias?hilo=${hiloPendiente}` : "incidencias");
    Promise.resolve(abrirGestionIncidencias()).catch(() => {
      const aviso = document.querySelector("#btn-gestionar-incidencias");
      if (aviso) {
        aviso.textContent = "Error al abrir. Recarga o sube adminIncidencias.js";
      }
    });
    return;
  }
  if (seccion === "comunicaciones") {
    cambiarHash("comunicaciones");
    Promise.resolve(abrirGestionComunicaciones()).catch(() => {
      const aviso = document.querySelector("#btn-gestionar-comunicaciones");
      if (aviso) {
        aviso.textContent = "Error al abrir. Recarga o sube adminComunicaciones.js";
      }
    });
    return;
  }
  if (seccion === "actividad") {
    cambiarHash("actividad");
    Promise.resolve(abrirActividadUsuarios()).catch(() => {});
    return;
  }
  if (seccion === "informes") {
    cambiarHash("informes");
    Promise.resolve(abrirInformes()).catch(() => {
      location.hash = "#resumen";
    });
    return;
  }
  abrirModal(seccion);
}

export function montarPanelAdmin() {
  document.querySelectorAll("[data-seccion]").forEach((elemento) => {
    elemento.addEventListener("click", (evento) => {
      evento.preventDefault();
      irA(elemento.dataset.seccion);
    });
  });

  document.querySelector("#btn-gestionar-incidencias")?.addEventListener("click", (evento) => {
    evento.preventDefault();
    irA("incidencias");
  });

  document.querySelector("#btn-gestionar-comunicaciones")?.addEventListener("click", (evento) => {
    evento.preventDefault();
    irA("comunicaciones");
  });

  modal?.querySelectorAll("[data-cerrar-seccion]").forEach((elemento) => {
    elemento.addEventListener("click", cerrarModal);
  });

  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape") cerrarModal();
  });

  const inicial = location.hash.replace(/^#/, "").split("?")[0];
  if (inicial) irA(inicial);
}


