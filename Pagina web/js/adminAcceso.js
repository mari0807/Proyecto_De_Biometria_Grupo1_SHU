import { logicaProxy } from "./logicaProxy.js?v=15";
import { montarMenuPerfil, actualizarLogoInicio } from "./perfilUi.js";
import { montarGestionUsuarios } from "./adminUsuarios.js";
import "./adminIncidencias.js";
import "./adminComunicaciones.js";
import { montarActividadUsuarios } from "./adminActividad.js";
import { montarEstadoNodos } from "./adminNodos.js?v=2";
import { montarPanelAdmin } from "./adminPanel.js?v=10";

const menuPerfil = montarMenuPerfil({
  onCerrarSesion: async () => {
    await logicaProxy.cerrarSesion(logicaProxy.sesionActual()?.token || "");
    location.replace("user.html");
  },
});

const tokenLocal = logicaProxy.sesionActual()?.token || "";
const sesion = await logicaProxy.comprobarSesion(tokenLocal);
if (!sesion.ok) {
  await logicaProxy.cerrarSesion(tokenLocal);
  location.replace("user.html#login");
} else if (sesion.usuario.rol !== "admin") {
  location.replace("user.html");
} else {
  menuPerfil.pintar(sesion.usuario);
  actualizarLogoInicio(sesion.usuario);
  montarGestionUsuarios();
  montarActividadUsuarios();
  montarEstadoNodos();
  montarPanelAdmin();
  document.body.hidden = false;
}


