package com.grupo1.biometria.data;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * --------------------
 * CD: ClienteNotificaciones = ( listar(), marcarLeida(id), borrarTodas(),
 *                               crearIncidencia(asunto, mensaje) )
 * CC: H30. Contrato de ApiAuth.php (`/api/notificaciones`, `/api/incidencias`).
 * GR: Un hilo de red; los callbacks se entregan en el hilo principal.
 * --------------------
 */
public final class ClienteNotificaciones {

    public interface ListadoCallback {
        void onExito(List<Notificacion> notificaciones, int sinLeer);

        void onError(String mensaje, boolean noAutorizado);
    }

    public interface AccionCallback {
        void onExito(String mensaje);

        void onError(String mensaje, boolean noAutorizado);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;
    private final Supplier<String> token;

    /** -------------------- urlBase: Text, token: () --> token:Text|NULL -------------------- */
    public ClienteNotificaciones(String urlBase, Supplier<String> token) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
        this.token = token;
    }

    /** -------------------- callback --> GET /api/notificaciones -------------------- */
    public void listar(ListadoCallback callback) {
        ejecutar("GET", "/api/notificaciones", null, new RespuestaCallback() {
            @Override
            public void onTexto(String texto) throws Exception {
                JSONObject json = new JSONObject(texto);
                if (!json.optBoolean("ok", false)) {
                    throw new Fallo(json.optString("mensaje", "No se han podido cargar los avisos."));
                }
                List<Notificacion> lista = new ArrayList<>();
                JSONArray array = json.optJSONArray("notificaciones");
                if (array != null) {
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject item = array.getJSONObject(i);
                        lista.add(new Notificacion(
                                item.optInt("id_notificacion"),
                                item.optString("tipo", "sistema"),
                                item.optString("titulo", ""),
                                item.optString("mensaje", ""),
                                item.optInt("id_referencia", 0),
                                item.optBoolean("leida", false),
                                item.optString("fecha_creacion", "")
                        ));
                    }
                }
                principal.post(() -> callback.onExito(lista, json.optInt("sin_leer", 0)));
            }
        }, callback::onError);
    }

    /** -------------------- id: N, callback --> POST /api/notificaciones/{id}/leida -------------------- */
    public void marcarLeida(int id, AccionCallback callback) {
        ejecutar("POST", "/api/notificaciones/" + id + "/leida", null,
                respuestaAccion(callback), callback::onError);
    }

    /** -------------------- callback --> DELETE /api/notificaciones -------------------- */
    public void borrarTodas(AccionCallback callback) {
        ejecutar("DELETE", "/api/notificaciones", null,
                respuestaAccion(callback), callback::onError);
    }

    /** -------------------- asunto, mensaje, callback --> POST /api/incidencias -------------------- */
    public void crearIncidencia(String asunto, String mensaje, AccionCallback callback) {
        String cuerpo;
        try {
            cuerpo = new JSONObject().put("asunto", asunto).put("mensaje", mensaje).toString();
        } catch (JSONException e) {
            callback.onError("No se ha podido preparar la incidencia.", false);
            return;
        }
        ejecutar("POST", "/api/incidencias", cuerpo, respuestaAccion(callback), callback::onError);
    }

    /** -------------------- () --> () -------------------- */
    public void cerrar() {
        executor.shutdownNow();
    }

    /** -------------------- callback --> respuesta que solo devuelve mensaje -------------------- */
    private RespuestaCallback respuestaAccion(AccionCallback callback) {
        return texto -> {
            JSONObject json = new JSONObject(texto);
            if (!json.optBoolean("ok", false)) {
                throw new Fallo(json.optString("mensaje", "No se ha podido completar la acción."));
            }
            String mensaje = json.optString("mensaje", "Hecho.");
            principal.post(() -> callback.onExito(mensaje));
        };
    }

    private interface RespuestaCallback {
        void onTexto(String texto) throws Exception;
    }

    private interface FalloCallback {
        void onError(String mensaje, boolean noAutorizado);
    }

    /** -------------------- metodo, ruta, cuerpo, exito, fallo --> () -------------------- */
    private void ejecutar(String metodo, String ruta, String cuerpo,
                          RespuestaCallback exito, FalloCallback fallo) {
        executor.execute(() -> {
            try {
                String texto = peticion(metodo, urlBase + ruta, cuerpo);
                exito.onTexto(texto);
            } catch (Fallo e) {
                principal.post(() -> fallo.onError(e.getMessage(), false));
            } catch (HttpException e) {
                principal.post(() -> fallo.onError(e.getMessage(), e.codigo == 401));
            } catch (Exception e) {
                principal.post(() -> fallo.onError(
                        "No se ha podido conectar con el servidor ("
                                + e.getClass().getSimpleName() + ").", false));
            }
        });
    }

    /** -------------------- metodo, url, cuerpo --> json: Text -------------------- */
    private String peticion(String metodo, String url, String cuerpo) throws Exception {
        HttpURLConnection conexion = null;
        try {
            conexion = (HttpURLConnection) new URL(url).openConnection();
            conexion.setRequestMethod(metodo);
            conexion.setConnectTimeout(15000);
            conexion.setReadTimeout(15000);
            conexion.setRequestProperty("Accept", "application/json");

            // Cabeceras antes de abrir el flujo de salida.
            String autorizacion = token.get();
            if (autorizacion != null && !autorizacion.isEmpty()) {
                conexion.setRequestProperty("Authorization", "Bearer " + autorizacion);
            }
            if (cuerpo != null) {
                conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conexion.setDoOutput(true);
                try (OutputStream salida = conexion.getOutputStream()) {
                    salida.write(cuerpo.getBytes(StandardCharsets.UTF_8));
                }
            }

            int codigo = conexion.getResponseCode();
            InputStream flujo = codigo >= 400 ? conexion.getErrorStream() : conexion.getInputStream();
            String respuesta = leer(flujo);
            if (codigo != 200) {
                String mensaje = "Error " + codigo + " del servidor.";
                try {
                    mensaje = new JSONObject(respuesta).optString("mensaje", mensaje);
                } catch (JSONException ignorada) {
                    // Respuesta no JSON: se queda el mensaje genérico.
                }
                throw new HttpException(codigo, mensaje);
            }
            return respuesta;
        } finally {
            if (conexion != null) {
                conexion.disconnect();
            }
        }
    }

    /** -------------------- flujo --> texto: Text -------------------- */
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

    /** Error de negocio devuelto por la API (ok=false). */
    private static final class Fallo extends Exception {
        private static final long serialVersionUID = 1L;

        Fallo(String mensaje) {
            super(mensaje);
        }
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
