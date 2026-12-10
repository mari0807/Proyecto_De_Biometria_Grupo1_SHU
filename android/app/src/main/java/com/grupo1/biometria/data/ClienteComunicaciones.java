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
 * CD: ClienteComunicaciones = ( listar(), ver(id), crear(asunto, cuerpo),
 *                               enviar(id, cuerpo), quitar(id) )
 * CC: H31. Contrato de `ApiComunicaciones.php` (diseño de develop):
 *     `hilos`, `id_hilo`, `cuerpo`, estado `abierto`/`cerrado`, y DELETE para
 *     quitar el hilo de la bandeja (COMUNICACION_OCULTA).
 * GR: Un hilo de red; los callbacks se entregan en el hilo principal.
 * --------------------
 */
public final class ClienteComunicaciones {

    public interface ListaCallback {
        void onExito(List<Conversacion> conversaciones);

        void onError(String mensaje, boolean noAutorizado);
    }

    public interface HiloCallback {
        void onExito(Conversacion conversacion, List<Mensaje> mensajes);

        void onError(String mensaje, boolean noAutorizado);
    }

    public interface AccionCallback {
        void onExito(String mensaje);

        void onError(String mensaje, boolean noAutorizado);
    }

    public interface CrearCallback {
        void onExito(int idHilo, String mensaje);

        void onError(String mensaje, boolean noAutorizado);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;
    private final Supplier<String> token;

    /** -------------------- urlBase, token --> ClienteComunicaciones -------------------- */
    public ClienteComunicaciones(String urlBase, Supplier<String> token) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
        this.token = token;
    }

    /** -------------------- callback --> GET /api/comunicaciones -------------------- */
    public void listar(ListaCallback callback) {
        ejecutar("GET", "/api/comunicaciones", null, texto -> {
            JSONArray array = new JSONObject(texto).optJSONArray("hilos");
            List<Conversacion> lista = new ArrayList<>();
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    lista.add(conversacion(array.getJSONObject(i)));
                }
            }
            principal.post(() -> callback.onExito(lista));
        }, callback::onError);
    }

    /** -------------------- id: N, callback --> GET /api/comunicaciones/{id} -------------------- */
    public void ver(int id, HiloCallback callback) {
        ejecutar("GET", "/api/comunicaciones/" + id, null, texto -> {
            JSONObject json = new JSONObject(texto);
            JSONObject objeto = json.optJSONObject("hilo");
            if (objeto == null) {
                throw new Fallo(json.optString("mensaje", "No se ha encontrado la comunicación."));
            }
            Conversacion conversacion = conversacion(objeto);
            List<Mensaje> mensajes = new ArrayList<>();
            JSONArray array = json.optJSONArray("mensajes");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.getJSONObject(i);
                    mensajes.add(new Mensaje(
                            item.optInt("id_mensaje"),
                            item.optInt("id_autor"),
                            item.optString("autor_nombre", ""),
                            item.optString("autor_rol", ""),
                            item.optString("cuerpo", ""),
                            item.optString("creado_en", "")
                    ));
                }
            }
            principal.post(() -> callback.onExito(conversacion, mensajes));
        }, callback::onError);
    }

    /** -------------------- asunto, cuerpo, callback --> POST /api/comunicaciones -------------------- */
    public void crear(String asunto, String cuerpo, CrearCallback callback) {
        String datos = json("asunto", asunto, "cuerpo", cuerpo, "alcance", "usuario");
        ejecutar("POST", "/api/comunicaciones", datos, texto -> {
            JSONObject json = new JSONObject(texto);
            JSONObject hilo = json.optJSONObject("hilo");
            int id = hilo == null ? 0 : hilo.optInt("id_hilo", 0);
            String mensajeOk = json.optString("mensaje", "Consulta enviada.");
            principal.post(() -> callback.onExito(id, mensajeOk));
        }, callback::onError);
    }

    /** -------------------- id, cuerpo, callback --> POST /api/comunicaciones/{id}/mensajes -------------------- */
    public void enviar(int id, String cuerpo, AccionCallback callback) {
        ejecutar("POST", "/api/comunicaciones/" + id + "/mensajes",
                json("cuerpo", cuerpo), respuestaAccion(callback), callback::onError);
    }

    /** -------------------- id, callback --> DELETE /api/comunicaciones/{id} -------------------- */
    public void quitar(int id, AccionCallback callback) {
        ejecutar("DELETE", "/api/comunicaciones/" + id, null,
                respuestaAccion(callback), callback::onError);
    }

    /** -------------------- () --> () -------------------- */
    public void cerrar() {
        executor.shutdownNow();
    }

    /** -------------------- objeto json --> conversacion: Conversacion -------------------- */
    private static Conversacion conversacion(JSONObject item) {
        return new Conversacion(
                item.optInt("id_hilo"),
                item.optString("asunto", ""),
                item.optString("estado", "abierto"),
                item.optInt("id_usuario"),
                item.optInt("id_creador"),
                item.optString("alcance", "usuario"),
                item.optString("creado_en", ""),
                item.optString("actualizado_en", ""),
                item.optString("autor_nombre", ""),
                item.optString("ultimo_extracto", "")
        );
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

    /** -------------------- pares clave/valor --> json: Text -------------------- */
    private static String json(String... pares) {
        try {
            JSONObject objeto = new JSONObject();
            for (int i = 0; i < pares.length; i += 2) {
                objeto.put(pares[i], pares[i + 1]);
            }
            return objeto.toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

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
