package com.grupo1.biometria.mapa;

import android.os.Handler;
import android.os.Looper;

import com.grupo1.biometria.mapa.model.RecorridoRespuesta;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * --------------------
 * CD: ClienteRecorridos = ( dias() --> [ Text ], recorrido(desde,hasta) --> RecorridoRespuesta )
 * CC: Contrato de ApiRecorridos.php con cabecera Bearer.
 * GR: Un unico hilo de red; callbacks en hilo principal.
 * --------------------
 */
public final class ClienteRecorridos {
    public interface DiasCallback {
        void onExito(List<String> dias);

        void onError(String mensaje, boolean noAutorizado);
    }

    public interface RecorridoCallback {
        void onExito(RecorridoRespuesta respuesta);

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
    private final Integer idUsuario;

    /** -------------------- urlBase: Text, token: () --> token:Text|NULL -------------------- */
    public ClienteRecorridos(String urlBase, Supplier<String> token) {
        this(urlBase, token, null);
    }

    /** Variante de administrador: consulta el historial de otro usuario. */
    public ClienteRecorridos(String urlBase, Supplier<String> token, Integer idUsuario) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
        this.token = token;
        this.idUsuario = idUsuario;
    }

    /** -------------------- callback --> GET /api/recorridos/dias -------------------- */
    public void dias(DiasCallback callback) {
        ejecutar(() -> {
            String url = urlBase + "/api/recorridos/dias";
            if (idUsuario != null && idUsuario > 0) {
                url += "?id_usuario=" + idUsuario;
            }
            String texto = peticion(url);
            validarRespuesta(texto, "No se han podido cargar los días.");
            List<String> dias = RecorridosJson.dias(texto);
            principal.post(() -> callback.onExito(dias));
        }, callback::onError);
    }

    /** -------------------- desde:Text?, hasta:Text?, callback --> GET /api/recorridos -------------------- */
    public void recorrido(String desde, String hasta, RecorridoCallback callback) {
        ejecutar(() -> {
            String url = urlBase + "/api/recorridos";
            StringBuilder query = new StringBuilder();
            agregarQuery(query, "desde", desde);
            agregarQuery(query, "hasta", hasta);
            if (idUsuario != null && idUsuario > 0) {
                agregarQuery(query, "id_usuario", String.valueOf(idUsuario));
            }
            if (query.length() > 0) {
                url = url + "?" + query;
            }
            String texto = peticion(url);
            validarRespuesta(texto, "No se han podido cargar los recorridos.");
            RecorridoRespuesta respuesta = RecorridosJson.respuesta(texto);
            principal.post(() -> callback.onExito(respuesta));
        }, callback::onError);
    }

    /** -------------------- () --> () -------------------- */
    public void cerrar() {
        executor.shutdownNow();
    }

    /** -------------------- texto: Text, porDefecto: Text --> () -------------------- */
    private static void validarRespuesta(String texto, String porDefecto) throws HttpException {
        if (!RecorridosJson.ok(texto)) {
            throw new HttpException(400, RecorridosJson.mensaje(texto, porDefecto));
        }
    }

    /** -------------------- query, clave:Text, valor:Text? --> () -------------------- */
    private static void agregarQuery(StringBuilder query, String clave, String valor) throws Exception {
        if (valor == null || valor.trim().isEmpty()) {
            return;
        }
        if (query.length() > 0) {
            query.append('&');
        }
        query.append(URLEncoder.encode(clave, "UTF-8"));
        query.append('=');
        query.append(URLEncoder.encode(valor.trim(), "UTF-8"));
    }

    /** -------------------- url:Text --> json:Text -------------------- */
    private String peticion(String url) throws Exception {
        HttpURLConnection conexion = null;
        try {
            conexion = (HttpURLConnection) new URL(url).openConnection();
            conexion.setRequestMethod("GET");
            conexion.setConnectTimeout(10000);
            conexion.setReadTimeout(10000);
            conexion.setRequestProperty("Accept", "application/json");
            String autorizacion = token.get();
            if (autorizacion != null && !autorizacion.isEmpty()) {
                conexion.setRequestProperty("Authorization", "Bearer " + autorizacion);
            }

            int codigo = conexion.getResponseCode();
            InputStream flujo = codigo >= 400 ? conexion.getErrorStream() : conexion.getInputStream();
            String respuesta = leer(flujo);
            if (codigo != 200) {
                throw new HttpException(codigo, RecorridosJson.mensaje(respuesta, "Error " + codigo + " del servidor."));
            }
            return respuesta;
        } finally {
            if (conexion != null) {
                conexion.disconnect();
            }
        }
    }

    /** -------------------- flujo:InputStream|NULL --> texto: Text -------------------- */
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

    /** -------------------- tarea, fallo --> () -------------------- */
    private void ejecutar(Tarea tarea, Fallo fallo) {
        executor.execute(() -> {
            try {
                tarea.ejecutar();
            } catch (HttpException e) {
                notificar(fallo, e.getMessage(), e.codigo == 401);
            } catch (Exception e) {
                android.util.Log.e("ClienteRecorridos", "Fallo inesperado en la peticion", e);
                notificar(fallo, "No se ha podido conectar con el servidor ("
                        + e.getClass().getSimpleName() + ").", false);
            }
        });
    }

    /** -------------------- fallo, mensaje: Text, noAutorizado:B --> () -------------------- */
    private void notificar(Fallo fallo, String mensaje, boolean noAutorizado) {
        principal.post(() -> fallo.aceptar(mensaje, noAutorizado));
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
