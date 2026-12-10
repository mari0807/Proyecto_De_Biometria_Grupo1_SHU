package com.grupo1.biometria.data;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * --------------------
 * CD: ClienteCuenta = ( recuperar(email) --> mensaje:Text )
 * CC: Endpoints de cuenta que no requieren sesión, igual que usa la web:
 *     `POST /api/recuperar` (ApiAuth.php). El correo lo envía el servidor
 *     (config.php, correo_modo php/smtp); la app no manda correos nunca.
 * GR: Un hilo de red; los callbacks se entregan en el hilo principal.
 * --------------------
 */
public final class ClienteCuenta {

    public interface MensajeCallback {
        void onExito(String mensaje);

        void onError(String mensaje);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;

    /** -------------------- urlBase: Text --> ClienteCuenta -------------------- */
    public ClienteCuenta(String urlBase) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
    }

    /** -------------------- email, callback --> POST /api/recuperar -------------------- */
    public void solicitarRecuperacion(String email, MensajeCallback callback) {
        ejecutar("/api/recuperar", json("email", email), callback);
    }

    /** -------------------- token, password, callback --> POST /api/restablecer -------------------- */
    public void restablecer(String token, String password, MensajeCallback callback) {
        ejecutar("/api/restablecer", json("token", token, "password", password), callback);
    }

    /** -------------------- pares clave/valor --> cuerpo: Text -------------------- */
    private static String json(String... pares) {
        try {
            JSONObject objeto = new JSONObject();
            for (int i = 0; i < pares.length; i += 2) {
                objeto.put(pares[i], pares[i + 1]);
            }
            return objeto.toString();
        } catch (org.json.JSONException e) {
            // Claves literales: no puede fallar.
            throw new IllegalStateException(e);
        }
    }

    /** -------------------- () --> () -------------------- */
    public void cerrar() {
        executor.shutdownNow();
    }

    /** -------------------- ruta, cuerpo, callback --> POST -------------------- */
    private void ejecutar(String ruta, String cuerpo, MensajeCallback callback) {
        executor.execute(() -> {
            try {
                String texto = peticion(urlBase + ruta, cuerpo);
                JSONObject json = new JSONObject(texto);
                if (!json.optBoolean("ok", false)) {
                    String mensaje = json.optString("mensaje", "No se ha podido completar la operación.");
                    principal.post(() -> callback.onError(mensaje));
                    return;
                }
                String mensaje = json.optString("mensaje", "Operación completada.");
                principal.post(() -> callback.onExito(mensaje));
            } catch (Exception e) {
                principal.post(() -> callback.onError(
                        "No se ha podido conectar con el servidor ("
                                + e.getClass().getSimpleName() + ")."));
            }
        });
    }

    /** -------------------- url, cuerpo --> json: Text -------------------- */
    private static String peticion(String url, String cuerpo) throws IOException {
        HttpURLConnection conexion = (HttpURLConnection) new URL(url).openConnection();
        try {
            conexion.setRequestMethod("POST");
            conexion.setConnectTimeout(15000);
            conexion.setReadTimeout(15000);
            conexion.setRequestProperty("Accept", "application/json");
            conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conexion.setDoOutput(true);
            try (OutputStream salida = conexion.getOutputStream()) {
                salida.write(cuerpo.getBytes(StandardCharsets.UTF_8));
            }
            InputStream flujo = conexion.getResponseCode() >= 400
                    ? conexion.getErrorStream()
                    : conexion.getInputStream();
            return leer(flujo);
        } finally {
            conexion.disconnect();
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
}
