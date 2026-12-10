package com.grupo1.biometria.data;

import android.os.Handler;
import android.os.Looper;

import com.grupo1.biometria.sensor.MedicionPendiente;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * H2/H5: envía una medición BLE al servidor (POST /api/mediciones).
 */
public final class ClienteMediciones {
    public interface Callback {
        void onExito(int idMedicion, String mensaje);

        void onError(String mensaje, boolean noAutorizado);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;
    private final Supplier<String> token;

    public ClienteMediciones(String urlBase, Supplier<String> token) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
        this.token = token;
    }

    public void enviar(MedicionPendiente medicion, Callback callback) {
        executor.execute(() -> {
            try {
                JSONObject cuerpo = new JSONObject()
                        .put("uuid", medicion.uuid)
                        .put("major", medicion.major)
                        .put("minor", medicion.minor)
                        .put("fecha_hora", medicion.fechaHora)
                        .put("latitud", medicion.latitud)
                        .put("longitud", medicion.longitud);

                String texto = peticion(urlBase + "/api/mediciones", cuerpo.toString());
                JSONObject json = new JSONObject(texto);
                if (!json.optBoolean("ok", false)) {
                    throw new HttpException(400,
                            json.optString("mensaje", "No se ha podido guardar la medición."));
                }
                JSONObject datos = json.optJSONObject("medicion");
                int id = datos == null ? 0 : datos.optInt("id_medicion", 0);
                String mensaje = json.optString("mensaje", "Medición registrada.");
                principal.post(() -> callback.onExito(id, mensaje));
            } catch (HttpException e) {
                principal.post(() -> callback.onError(e.getMessage(), e.codigo == 401 || e.codigo == 403));
            } catch (Exception e) {
                principal.post(() -> callback.onError(
                        "No se ha podido conectar con el servidor.", false));
            }
        });
    }

    public void cerrar() {
        executor.shutdownNow();
    }

    private String peticion(String url, String cuerpo) throws Exception {
        HttpURLConnection conexion = null;
        try {
            conexion = (HttpURLConnection) new URL(url).openConnection();
            conexion.setRequestMethod("POST");
            conexion.setConnectTimeout(10000);
            conexion.setReadTimeout(10000);
            conexion.setRequestProperty("Accept", "application/json");
            conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            String autorizacion = token == null ? "" : token.get();
            if (autorizacion != null && !autorizacion.trim().isEmpty()) {
                conexion.setRequestProperty("Authorization", "Bearer " + autorizacion.trim());
            }
            conexion.setDoOutput(true);
            java.io.OutputStream salida = conexion.getOutputStream();
            salida.write(cuerpo.getBytes(StandardCharsets.UTF_8));
            salida.flush();
            salida.close();

            int codigo = conexion.getResponseCode();
            InputStream flujo = codigo >= 400 ? conexion.getErrorStream() : conexion.getInputStream();
            String texto = leer(flujo);
            if (codigo == 401) {
                throw new HttpException(401, "Sesión caducada.");
            }
            if (codigo == 403) {
                throw new HttpException(403, "El sensor no está vinculado a tu cuenta.");
            }
            if (codigo >= 400) {
                String mensaje = "Error " + codigo + " del servidor.";
                try {
                    String servidor = new JSONObject(texto).optString("mensaje", "");
                    if (!servidor.isEmpty()) {
                        mensaje = servidor;
                    }
                } catch (Exception ignored) {
                }
                throw new HttpException(codigo, mensaje);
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

    private static final class HttpException extends Exception {
        private static final long serialVersionUID = 1L;
        private final int codigo;

        HttpException(int codigo, String mensaje) {
            super(mensaje);
            this.codigo = codigo;
        }
    }
}
