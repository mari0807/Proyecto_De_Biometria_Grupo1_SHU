package com.grupo1.biometria.data;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * --------------------
 * CD: ClienteInformes = ( obtenerInforme(filtros) --> InformeResultado )
 * CC: Contrato de ApiInformes.php: GET /api/informes con Bearer del admin.
 * GR: Hilo de red + callback en hilo principal.
 * --------------------
 */
public final class ClienteInformes {
    public interface Callback {
        void onExito(InformeResultado resultado);
        void onError(String mensaje, boolean noAutorizado);
    }

    public interface MensajeCallback {
        void onExito(String mensaje);
        void onError(String mensaje, boolean noAutorizado);
    }

    private interface Tarea { void ejecutar() throws Exception; }
    private interface Fallo { void aceptar(String mensaje, boolean noAutorizado); }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;
    private final Supplier<String> token;

    public ClienteInformes(String urlBase, Supplier<String> token) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
        this.token = token;
    }

    /** -------------------- filtros --> GET /api/informes -------------------- */
    public void obtenerInforme(double lat, double lon, double radioKm, String desde, String hasta, Callback callback) {
        ejecutar(() -> {
            String qs = "lat=" + enc(lat) + "&lon=" + enc(lon) + "&radio_km=" + enc(radioKm)
                    + "&desde=" + enc(desde) + "&hasta=" + enc(hasta);
            String texto = peticion("GET", urlBase + "/api/informes?" + qs);
            InformeResultado r = parsear(texto);
            principal.post(() -> callback.onExito(r));
        }, callback::onError);
    }

    /** -------------------- id_medicion --> DELETE /api/informes/mediciones/{id} -------------------- */
    public void eliminarMedicion(int idMedicion, MensajeCallback callback) {
        ejecutar(() -> {
            String texto = peticion("DELETE",
                    urlBase + "/api/informes/mediciones/" + idMedicion);
            String mensaje = "Medición eliminada correctamente.";
            try {
                String servidor = new JSONObject(texto == null ? "{}" : texto).optString("mensaje", "");
                if (!servidor.isEmpty()) mensaje = servidor;
            } catch (Exception ignored) {
                // Se mantiene el mensaje por defecto.
            }
            String finalMensaje = mensaje;
            principal.post(() -> callback.onExito(finalMensaje));
        }, callback::onError);
    }

    private String enc(Object v) throws Exception {
        return URLEncoder.encode(String.valueOf(v == null ? "" : v), "UTF-8");
    }

    private InformeResultado parsear(String texto) throws Exception {
        JSONObject json = new JSONObject(texto == null || texto.isEmpty() ? "{}" : texto);
        boolean ok = json.optBoolean("ok", false);
        String mensaje = json.optString("mensaje", "");
        JSONObject resumen = json.optJSONObject("resumen");
        int total = resumen != null ? resumen.optInt("total", 0) : 0;
        Double medio = resumen == null || resumen.isNull("valor_medio") ? null : resumen.optDouble("valor_medio");
        Double min = resumen == null || resumen.isNull("valor_min") ? null : resumen.optDouble("valor_min");
        Double max = resumen == null || resumen.isNull("valor_max") ? null : resumen.optDouble("valor_max");

        List<MedicionInforme> lista = new ArrayList<>();
        JSONArray arr = json.optJSONArray("mediciones");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.optJSONObject(i);
                if (m == null) continue;
                lista.add(new MedicionInforme(
                        m.optInt("id_medicion", 0),
                        m.optInt("id_nodo", 0),
                        m.optString("nombre_nodo", ""),
                        m.optString("contaminante", ""),
                        m.optString("unidad", ""),
                        m.optDouble("valor", 0),
                        m.optString("categoria", ""),
                        m.optString("color", ""),
                        m.optString("fecha_hora", ""),
                        m.optDouble("latitud", 0),
                        m.optDouble("longitud", 0),
                        m.optDouble("distancia_m", 0)
                ));
            }
        }
        return new InformeResultado(ok, mensaje, total, medio, min, max, lista);
    }

    private void ejecutar(Tarea tarea, Fallo fallo) {
        executor.execute(() -> {
            try {
                tarea.ejecutar();
            } catch (NoAutorizado e) {
                principal.post(() -> fallo.aceptar("Sesion caducada. Vuelve a iniciar sesion.", true));
            } catch (Prohibido e) {
                principal.post(() -> fallo.aceptar("No tienes permisos de administrador.", true));
            } catch (Exception e) {
                principal.post(() -> fallo.aceptar("No se ha podido conectar con el servidor.", false));
            }
        });
    }

    private String peticion(String metodo, String urlTexto) throws Exception {
        HttpURLConnection conexion = (HttpURLConnection) new URL(urlTexto).openConnection();
        conexion.setRequestMethod(metodo);
        conexion.setRequestProperty("Accept", "application/json");
        String tk = token == null ? "" : token.get();
        if (tk != null && !tk.trim().isEmpty()) {
            conexion.setRequestProperty("Authorization", "Bearer " + tk.trim());
        }
        conexion.setConnectTimeout(10000);
        conexion.setReadTimeout(10000);

        int codigo = conexion.getResponseCode();
        String cuerpo = leer(codigo >= 400 ? conexion.getErrorStream() : conexion.getInputStream());
        if (codigo == 401) throw new NoAutorizado();
        if (codigo == 403) throw new Prohibido();
        if (codigo >= 400) {
            // intentar mensaje del servidor
            try {
                String msg = new JSONObject(cuerpo).optString("mensaje", "");
                if (!msg.isEmpty()) throw new Exception(msg);
            } catch (NoAutorizado | Prohibido e) { throw e; }
            catch (Exception ignored) { }
            throw new Exception("Error HTTP " + codigo);
        }
        return cuerpo;
    }

    private String leer(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String linea;
            while ((linea = br.readLine()) != null) sb.append(linea);
            return sb.toString();
        }
    }

    private static final class NoAutorizado extends Exception {}
    private static final class Prohibido extends Exception {}
}
