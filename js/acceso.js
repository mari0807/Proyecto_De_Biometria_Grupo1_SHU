import { logicaProxy } from "./logicaProxy.js";
import { montarMenuPerfil, actualizarLogoInicio } from "./perfilUi.js";
import {
  validarPassword,
  htmlInfoPassword,
  montarInfoPassword,
  montarChecklistPassword,
  REQUISITOS,
} from "./password.js";

const formLogin = document.querySelector("#form-login");
const formRegistro = document.querySelector("#form-registro");
const formRecuperar = document.querySelector("#form-recuperar");
const infoRegistro = document.querySelector("#register-password-info");
const listaReqs = document.querySelector("#register-password-reqs");
const inputRegistroPassword = document.querySelector("#register-password");
const errorPasswordRegistro = document.querySelector("#register-password-error");
const errorPassword2Registro = document.querySelector("#register-password2-error");
const inputRegistroPassword2 = document.querySelector("#register-password2");
const checkTerminos = document.querySelector("#register-terminos");
const errorTerminos = document.querySelector("#register-terminos-error");
const modalTerminos = document.querySelector("#modal-terminos");
const mensajeLogin = document.querySelector("#login-message");
const mensajeRegistro = document.querySelector("#register-message");
const mensajeRecuperar = document.querySelector("#recuperar-message");
const authGuest = document.querySelector("#auth-guest");
const volverPanel = document.querySelector("#volver-panel");
function abrirTerminos() {
  if (modalTerminos) modalTerminos.hidden = false;
}

function cerrarTerminos() {
  if (modalTerminos) modalTerminos.hidden = true;
}

function mostrar(elemento, texto, ok) {
  if (!elemento) return;
  elemento.hidden = false;
  elemento.textContent = texto;
  elemento.classList.toggle("ok", ok);
  elemento.classList.toggle("error", !ok);
}

function ocultar(elemento) {
  if (!elemento) return;
  elemento.hidden = true;
  elemento.textContent = "";
}

function destinoTrasLogin(rol) {
  return rol === "admin" ? "admin.html" : "user.html";
}

function mostrarRegistroPendienteConfirmacion() {
  document.querySelector("#registro-exito")?.remove();
  const capa = document.createElement("div");
  capa.id = "registro-exito";
  capa.className = "registro-exito";
  capa.setAttribute("role", "status");
  capa.setAttribute("aria-live", "polite");
  capa.innerHTML = `
    <div class="registro-exito-card">
      <div class="registro-exito-check" aria-hidden="true">✉</div>
      <h2>Revisa tu correo</h2>
      <p>Te hemos enviado un enlace para confirmar tu cuenta. Hasta entonces no podrás iniciar sesión.</p>
      <button type="button" class="registro-exito-cta" id="registro-exito-login">Ir a iniciar sesión</button>
    </div>
  `;
  document.body.appendChild(capa);
  if (location.hash) {
    history.replaceState(null, "", `${location.pathname}${location.search}`);
  }
  document.querySelector("#registro-exito-login")?.addEventListener("click", () => {
    capa.remove();
    location.assign("user.html#login");
  });
}

const menuPerfil = montarMenuPerfil({
  onCerrarSesion: async () => {
    await logicaProxy.cerrarSesion(logicaProxy.sesionActual()?.token || "");
    pintarSesion(null);
    location.hash = "";
    location.reload();
  },
});

function pintarSesion(usuario) {
  const hay = Boolean(usuario);
  if (authGuest) authGuest.hidden = hay;
  if (volverPanel) volverPanel.hidden = !hay || usuario.rol !== "admin";
  menuPerfil.pintar(hay ? usuario : null);
  actualizarLogoInicio(hay ? usuario : null);
}

if (infoRegistro) {
  infoRegistro.innerHTML = htmlInfoPassword("register-password-tip");
  montarInfoPassword(infoRegistro);
}
if (listaReqs) {
  listaReqs.innerHTML = REQUISITOS.map((r) => `<li data-req="${r.id}">${r.texto}</li>`).join("");
  montarChecklistPassword(inputRegistroPassword, listaReqs);
}

formLogin?.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  const datos = new FormData(formLogin);
  const email = String(datos.get("email") || "").trim();
  const password = String(datos.get("password") || "");
  if (!email || !password) {
    mostrar(mensajeLogin, "Completa el correo y la contraseña.", false);
    return;
  }
  const mantener = Boolean(datos.get("mantener"));
  const boton = formLogin.querySelector("button[type=submit]");
  boton.disabled = true;
  const resultado = await logicaProxy.iniciarSesion(email, password, mantener);
  boton.disabled = false;
  if (resultado.obsoleta) return;
  if (!resultado.ok) {
    mostrar(mensajeLogin, resultado.mensaje, false);
    return;
  }
  location.assign(destinoTrasLogin(resultado.usuario.rol));
});

formRegistro?.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  const datos = new FormData(formRegistro);
  const nombre = String(datos.get("nombre") || "").trim();
  const apellidos = String(datos.get("apellidos") || "").trim();
  const email = String(datos.get("email") || "").trim();
  const idNodo = Number(datos.get("id_nodo") || 0);
  const password = String(datos.get("password") || "");
  const password2 = String(datos.get("password2") || "");
  if (!nombre || !apellidos || !email || !password || !password2) {
    mostrar(mensajeRegistro, "Completa los campos obligatorios.", false);
    return;
  }
  if (!Number.isInteger(idNodo) || idNodo < 1) {
    mostrar(mensajeRegistro, "Indica el ID del sensor que te han asignado.", false);
    return;
  }
  if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) {
    mostrar(mensajeRegistro, "El correo electrónico no tiene un formato correcto.", false);
    return;
  }
  const errorPassword = validarPassword(password);
  if (errorPassword) {
    mostrar(errorPasswordRegistro, errorPassword, false);
    ocultar(errorPassword2Registro);
    ocultar(mensajeRegistro);
    inputRegistroPassword?.focus();
    return;
  }
  ocultar(errorPasswordRegistro);
  if (password !== password2) {
    mostrar(errorPassword2Registro, "Las contraseñas no coinciden.", false);
    ocultar(mensajeRegistro);
    inputRegistroPassword2?.focus();
    return;
  }
  ocultar(errorPassword2Registro);
  if (!checkTerminos?.checked) {
    mostrar(errorTerminos, "Debes aceptar los términos de uso para continuar", false);
    ocultar(mensajeRegistro);
    return;
  }
  ocultar(errorTerminos);
  const boton = formRegistro.querySelector("button[type=submit]");
  boton.disabled = true;
  const resultado = await logicaProxy.registrar(nombre, apellidos, email, password, idNodo);
  if (resultado.obsoleta) {
    boton.disabled = false;
    return;
  }
  if (!resultado.ok) {
    boton.disabled = false;
    mostrar(mensajeRegistro, resultado.mensaje, false);
    return;
  }
  boton.disabled = false;
  formRegistro.reset();
  mostrarRegistroPendienteConfirmacion();
});

document.querySelector("#abrir-terminos")?.addEventListener("click", abrirTerminos);
document.querySelector("#aceptar-terminos")?.addEventListener("click", () => {
  if (checkTerminos) checkTerminos.checked = true;
  ocultar(errorTerminos);
  cerrarTerminos();
});
modalTerminos?.querySelectorAll("[data-cerrar-terminos]").forEach((el) => {
  el.addEventListener("click", cerrarTerminos);
});
checkTerminos?.addEventListener("change", () => {
  if (checkTerminos.checked) ocultar(errorTerminos);
});

formRecuperar?.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  const datos = new FormData(formRecuperar);
  const email = String(datos.get("email") || "").trim();
  if (!email) {
    mostrar(mensajeRecuperar, "Indica el correo de tu cuenta.", false);
    return;
  }
  const boton = formRecuperar.querySelector("button[type=submit]");
  boton.disabled = true;
  const resultado = await logicaProxy.solicitarRecuperacion(email);
  boton.disabled = false;
  if (resultado.obsoleta) return;
  mostrar(mensajeRecuperar, resultado.mensaje, resultado.ok);
});

pintarSesion(null);
const local = logicaProxy.sesionActual();
if (local) {
  pintarSesion(local);
  const remoto = await logicaProxy.comprobarSesion(local.token || "");
  if (remoto.obsoleta) {
    /* ignore */
  } else if (remoto.red) {
    pintarSesion(local);
  } else if (remoto.ok && remoto.usuario) {
    pintarSesion(remoto.usuario);
  } else {
    await logicaProxy.cerrarSesion(local.token || "");
    pintarSesion(null);
  }
}
