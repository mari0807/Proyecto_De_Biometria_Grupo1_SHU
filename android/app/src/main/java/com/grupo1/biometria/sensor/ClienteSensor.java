package com.grupo1.biometria.sensor;

import android.os.Handler;
import android.os.Looper;

import com.grupo1.biometria.sensor.model.MiSensor;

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
import java.util.function.Supplier;

/**
 * --------------------
 * CD: ClienteSensor = ( consultar() --> MiSensor | NULL )
 * CC: Contrato de doc/H18_Android_MiSensor.md (`GET /api/mi-sensor` con
 *     cabecera Bearer). La URL base viene de UrlServidor y el token, de la
 *     sesión compartida (AuthRepositoryProvider.sesion()).
 * GR: Un único hilo de red; los callbacks se entregan en el hilo principal.
 * --------------------
 */
public final class ClienteSensor {
    public interface SensorCallback {
        void onExito(MiSensor sensor, String mensaje);

        void onError(String mensaje, boolean noAutorizado);
    }

    private interface Tarea {
        void ejecutar() throws Exception;
    }

    private interface Fallo {
        void aceptar(String mensaje, boolean noAutorizado);
    }

    public static final String RUTA_SENSOR = "/api/mi-sensor";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;
    private final Supplier<String> token;
    private final Integer idUsuario;

    /** -------------------- urlBase: Text, token: () --> token:Text|NULL -------------------- */
    public ClienteSensor(String urlBase, Supplier<String> token) {
        this(urlBase, token, null);
    }

    /** Variante de administrador: consulta el sensor de otro usuario. */
    public ClienteSensor(String urlBase, Supplier<String> token, Integer idUsuario) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
        this.token = token;
        this.idUsuario = idUsuario;
    }

    /** -------------------- callback --> GET /api/mi-sensor -------------------- */
    public void consultar(SensorCallback callback) {
        ejecutar(() -> {
            String url = urlBase + RUTA_SENSOR;
            if (idUsuario != null && idUsuario > 0) {
                url += "?id_usuario=" + idUsuario;
            }
            String texto = peticion("GET", url, null);
            validarRespuesta(texto, "No se ha podido consultar el sensor.");
            MiSensor sensor = SensorJson.sensor(texto);
            String mensaje = SensorJson.mensaje(texto, "");
            principal.post(() -> callback.onExito(sensor, mensaje));
        }, callback::onError);
    }

    /** -------------------- uuid, major, callback --> POST /api/mi-sensor/vincular -------------------- */
    public void vincular(String uuid, int major, SensorCallback callback) {
        ejecutar(() -> {
            String cuerpo = "{\"uuid\":\"" + escapar(uuid) + "\",\"major\":" + major + "}";
            String texto = peticion("POST", urlBase + RUTA_SENSOR + "/vincular", cuerpo);
            validarRespuesta(texto, "No se ha podido vincular el sensor.");
            MiSensor sensor = SensorJson.sensor(texto);
            String mensaje = SensorJson.mensaje(texto, "");
            principal.post(() -> callback.onExito(sensor, mensaje));
        }, callback::onError);
    }

    /** -------------------- callback --> DELETE /api/mi-sensor -------------------- */
    public void desvincular(SensorCallback callback) {
        ejecutar(() -> {
            String texto = peticion("DELETE", urlBase + RUTA_SENSOR, null);
            validarRespuesta(texto, "No se ha podido desvincular el sensor.");
            String mensaje = SensorJson.mensaje(texto, "");
            principal.post(() -> callback.onExito(null, mensaje));
        }, callback::onError);
    }

    /** -------------------- texto: Text --> json_escapado: Text -------------------- */
    private static String escapar(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** -------------------- () --> () -------------------- */
    public void cerrar() {
        executor.shutdownNow();
    }

    /** -------------------- texto: Text, porDefecto: Text --> () -------------------- */
    private static void validarRespuesta(String texto, String porDefecto) throws HttpException {
        if (!SensorJson.ok(texto)) {
            throw new HttpException(400, SensorJson.mensaje(texto, porDefecto));
        }
    }

    /** -------------------- metodo:Text, url:Text, cuerpo:Text|NULL --> json:Text -------------------- */
    private String peticion(String metodo, String url, String cuerpo) throws Exception {
        HttpURLConnection conexion = null;
        try {
            conexion = (HttpURLConnection) new URL(url).openConnection();
            conexion.setRequestMethod(metodo);
            conexion.setConnectTimeout(10000);
            conexion.setReadTimeout(10000);
            conexion.setRequestProperty("Accept", "application/json");
            String autorizacion = token.get();
            if (autorizacion != null && !autorizacion.isEmpty()) {
                conexion.setRequestProperty("Authorization", "Bearer " + autorizacion);
            }
            if (cuerpo != null) {
                conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conexion.setDoOutput(true);
                OutputStream salida = conexion.getOutputStream();
                salida.write(cuerpo.getBytes(StandardCharsets.UTF_8));
                salida.flush();
                salida.close();
            }

            int codigo = conexion.getResponseCode();
            InputStream flujo = codigo >= 400 ? conexion.getErrorStream() : conexion.getInputStream();
            String respuesta = leer(flujo);
            if (codigo != 200) {
                throw new HttpException(codigo, SensorJson.mensaje(respuesta, "Error " + codigo + " del servidor."));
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
                android.util.Log.e("ClienteSensor", "Fallo inesperado en la peticion", e);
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
