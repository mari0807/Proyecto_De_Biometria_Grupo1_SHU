package com.grupo1.biometria.mapa;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * --------------------
 * CD: BuscadorUbicacion = ( buscar(Text, Callback) --> [ Resultado ] )
 * CC: Nominatim (OSM) `GET /search?format=jsonv2&q=...`, mismo proveedor que la web.
 * GR: Un único hilo de red; los callbacks se entregan siempre en el hilo principal.
 * --------------------
 */
public final class BuscadorUbicacion {

    public interface Callback {
        /**
         * --------------------
         * resultados: [ Resultado ] --> onExito() -->
         * --------------------
         */
        void onExito(List<Resultado> resultados);
        /**
         * --------------------
         * mensaje: Text --> onError() -->
         * --------------------
         */
        void onError(String mensaje);
    }

    public static final class Resultado {
        public final String nombre;
        public final double latitud;
        public final double longitud;
        public final double zoom;

        Resultado(String nombre, double latitud, double longitud, double zoom) {
            this.nombre = nombre;
            this.latitud = latitud;
            this.longitud = longitud;
            this.zoom = zoom;
        }

        @Override
        public String toString() {
            return nombre;
        }
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());

    /**
     * --------------------
     * texto: Text, callback: Callback -->
     *   buscar() -->
     * --------------------
     * Geocodifica con Nominatim en hilo de red y entrega el resultado en el hilo principal.
     */
    public void buscar(String texto, Callback callback) {
        final String q = texto == null ? "" : texto.trim();
        if (q.length() < 3) {
            callback.onError("Escribe al menos 3 caracteres para buscar una ubicación.");
            return;
        }
        executor.execute(() -> {
            HttpURLConnection conexion = null;
            try {
                String url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&addressdetails=0&q="
                        + URLEncoder.encode(q, "UTF-8");
                conexion = (HttpURLConnection) new URL(url).openConnection();
                conexion.setRequestMethod("GET");
                conexion.setConnectTimeout(10000);
                conexion.setReadTimeout(10000);
                conexion.setRequestProperty("Accept", "application/json");
                conexion.setRequestProperty("User-Agent", "QueAireMapa/1.0 (Android)");
                conexion.setRequestProperty("Accept-Language", "es");

                int codigo = conexion.getResponseCode();
                if (codigo < 200 || codigo >= 300) {
                    throw new RuntimeException("HTTP " + codigo);
                }

                BufferedReader lector = new BufferedReader(
                        new InputStreamReader(conexion.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String linea;
                while ((linea = lector.readLine()) != null) {
                    sb.append(linea);
                }
                lector.close();

                JSONArray datos = new JSONArray(sb.toString());
                List<Resultado> resultados = new ArrayList<>();
                for (int i = 0; i < datos.length(); i++) {
                    JSONObject d = datos.optJSONObject(i);
                    if (d == null) continue;
                    double lat = parseDouble(d, "lat");
                    double lon = parseDouble(d, "lon");
                    if (Double.isNaN(lat) || Double.isNaN(lon)) continue;
                    int placeRank = d.optInt("place_rank", 0);
                    double zoom = placeRank >= 20 ? 16 : placeRank >= 14 ? 14 : 12;
                    String nombre = d.optString("display_name", q);
                    resultados.add(new Resultado(nombre, lat, lon, zoom));
                }

                principal.post(() -> callback.onExito(resultados));
            } catch (Exception e) {
                principal.post(() -> callback.onError("No se ha podido buscar la ubicación. Comprueba la conexión e inténtalo de nuevo."));
            } finally {
                if (conexion != null) conexion.disconnect();
            }
        });
    }

    /**
     * --------------------
     * obj: JSONObject, key: Text --> parseDouble() --> R
     * --------------------
     */
    private static double parseDouble(JSONObject obj, String key) {
        try {
            Object v = obj.opt(key);
            if (v instanceof Number) return ((Number) v).doubleValue();
            if (v instanceof String) return Double.parseDouble((String) v);
        } catch (Exception ignored) {
        }
        return Double.NaN;
    }

    /**
     * --------------------
     * () --> cerrar() -->
     * --------------------
     */
    public void cerrar() {
        executor.shutdownNow();
    }
}
