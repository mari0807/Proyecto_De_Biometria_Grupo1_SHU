package com.grupo1.biometria.data;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Cliente del panel de sensores (H27): listar, crear, editar y desactivar
 * nodos, y consultar el catálogo de contaminantes.
 */
public final class ClienteNodosAdmin {
    public interface ListadoCallback {
        void onExito(List<NodoAdmin> nodos);

        void onError(String mensaje, boolean noAutorizado);
    }

    public interface ContaminantesCallback {
        void onExito(List<Contaminante> contaminantes);

        void onError(String mensaje, boolean noAutorizado);
    }

    public interface MensajeCallback {
        void onExito(String mensaje);

        void onError(String mensaje, boolean noAutorizado);
    }

    private interface Tarea {
        void ejecutar() throws Exception;
    }

    private interface Fallo {
        void aceptar(String mensaje, boolean noAutorizado);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;
    private final Supplier<String> token;

    public ClienteNodosAdmin(String urlBase, Supplier<String> token) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
        this.token = token;
    }

    public void listar(ListadoCallback callback) {
        ejecutar(() -> {
            String texto = peticion("GET", urlBase + "/api/nodos", null);
            validar(texto, "No se ha podido cargar la lista de sensores.");
            List<NodoAdmin> nodos = NodosAdminJson.nodos(texto);
            principal.post(() -> callback.onExito(nodos));
        }, callback::onError);
    }

    public void contaminantes(ContaminantesCallback callback) {
        ejecutar(() -> {
            String texto = peticion("GET", urlBase + "/api/nodos/contaminantes", null);
            validar(texto, "No se ha podido cargar el catálogo de contaminantes.");
            List<Contaminante> lista = NodosAdminJson.contaminantes(texto);
            principal.post(() -> callback.onExito(lista));
        }, callback::onError);
    }

    public void crear(String uuid, int major, String nombre, int idContaminante,
                      Integer idUsuario, String estado, boolean activo, MensajeCallback callback) {
        ejecutar(() -> {
            String cuerpo = new JSONObject()
                    .put("uuid", uuid)
                    .put("major", major)
                    .put("nombre", nombre)
                    .put("id_contaminante", idContaminante)
                    .put("id_usuario", idUsuario == null ? JSONObject.NULL : idUsuario)
                    .put("estado", estado)
                    .put("activo", activo)
                    .toString();
            String texto = peticion("POST", urlBase + "/api/nodos", cuerpo);
            validar(texto, "No se ha podido crear el sensor.");
            String mensaje = NodosAdminJson.mensaje(texto, "Sensor creado correctamente.");
            principal.post(() -> callback.onExito(mensaje));
        }, callback::onError);
    }

    public void actualizar(int idNodo, String nombre, int idContaminante, Integer idUsuario,
                           String estado, boolean activo, MensajeCallback callback) {
        ejecutar(() -> {
            String cuerpo = new JSONObject()
                    .put("nombre", nombre)
                    .put("id_contaminante", idContaminante)
                    .put("id_usuario", idUsuario == null ? JSONObject.NULL : idUsuario)
                    .put("estado", estado)
                    .put("activo", activo)
                    .toString();
            String texto = peticion("PUT", urlBase + "/api/nodos/" + idNodo, cuerpo);
            validar(texto, "No se ha podido guardar el sensor.");
            String mensaje = NodosAdminJson.mensaje(texto, "Sensor actualizado correctamente.");
            principal.post(() -> callback.onExito(mensaje));
        }, callback::onError);
    }

    public void desactivar(int idNodo, MensajeCallback callback) {
        ejecutar(() -> {
            String texto = peticion("DELETE", urlBase + "/api/nodos/" + idNodo, null);
            validar(texto, "No se ha podido desactivar el sensor.");
            String mensaje = NodosAdminJson.mensaje(texto, "Sensor desactivado correctamente.");
            principal.post(() -> callback.onExito(mensaje));
        }, callback::onError);
    }

    public void cerrar() {
        executor.shutdownNow();
    }

    private static void validar(String texto, String porDefecto) throws HttpException {
        if (!NodosAdminJson.ok(texto)) {
            throw new HttpException(400, NodosAdminJson.mensaje(texto, porDefecto));
        }
    }

    private String peticion(String metodo, String url, String cuerpo) throws Exception {
        HttpURLConnection conexion = null;
        try {
            conexion = (HttpURLConnection) new URL(url).openConnection();
            conexion.setRequestMethod(metodo);
            conexion.setConnectTimeout(10000);
            conexion.setReadTimeout(10000);
            conexion.setRequestProperty("Accept", "application/json");
            String autorizacion = token == null ? "" : token.get();
            if (autorizacion != null && !autorizacion.trim().isEmpty()) {
                conexion.setRequestProperty("Authorization", "Bearer " + autorizacion.trim());
            }
            if (cuerpo != null) {
                conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conexion.setDoOutput(true);
                java.io.OutputStream salida = conexion.getOutputStream();
                salida.write(cuerpo.getBytes(StandardCharsets.UTF_8));
                salida.flush();
                salida.close();
            }

            int codigo = conexion.getResponseCode();
            InputStream flujo = codigo >= 400 ? conexion.getErrorStream() : conexion.getInputStream();
            String texto = leer(flujo);
            if (codigo == 401) {
                throw new HttpException(401, "Sesión caducada. Vuelve a iniciar sesión.");
            }
            if (codigo == 403) {
                throw new HttpException(403, "No tienes permisos de administrador.");
            }
            if (codigo >= 400) {
                throw new HttpException(codigo, NodosAdminJson.mensaje(texto, "Error " + codigo + " del servidor."));
            }
            return texto;
        } finally {
            if (conexion != null) {
                conexion.disconnect();
            }
        }
    }

    private static String leer(InputStream flujo) throws IOException {
        if (flujo == null) {
            return "";
        }
        BufferedReader lector = new BufferedReader(new InputStreamReader(flujo, StandardCharsets.UTF_8));
        StringBuilder contenido = new StringBuilder();
        String linea;
        while ((linea = lector.readLine()) != null) {
            contenido.append(linea);
        }
        lector.close();
        return contenido.toString();
    }

    private void ejecutar(Tarea tarea, Fallo fallo) {
        executor.execute(() -> {
            try {
                tarea.ejecutar();
            } catch (HttpException e) {
                principal.post(() -> fallo.aceptar(e.getMessage(), e.codigo == 401 || e.codigo == 403));
            } catch (Exception e) {
                principal.post(() -> fallo.aceptar("No se ha podido conectar con el servidor.", false));
            }
        });
    }

    private static final class HttpException extends Exception {
        private static final long serialVersionUID = 1L;
        private final int codigo;

        HttpException(int codigo, String mensaje) {
            super(mensaje);
            this.codigo = codigo;
        }
    }
}
