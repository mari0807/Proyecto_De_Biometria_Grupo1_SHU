package com.grupo1.biometria.data;

import android.os.Handler;
import android.os.Looper;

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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * --------------------
 * CD: ClientePerfil = ( actualizar(datos, password, passwordNueva, foto, quitar) --> usuario:Usuario )
 * CC: Contrato de `PUT /api/perfil` (ApiAuth.php): exige la contraseña actual y
 *     devuelve el usuario actualizado. Mismos campos que `perfilPagina.js`.
 * GR: Un hilo de red; los callbacks se entregan en el hilo principal.
 * --------------------
 */
public final class ClientePerfil {

    public interface PerfilCallback {
        void onExito(Usuario usuario, String mensaje);

        void onError(String mensaje, boolean noAutorizado);
    }

    public interface MensajeCallback {
        void onExito(String mensaje);

        void onError(String mensaje, boolean noAutorizado);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;
    private final Supplier<String> token;

    /** -------------------- urlBase: Text, token: () --> token:Text|NULL -------------------- */
    public ClientePerfil(String urlBase, Supplier<String> token) {
        this.urlBase = urlBase == null ? "" : urlBase.trim().replaceAll("/+$", "");
        this.token = token;
    }

    /**
     * --------------------
     * datos, password, passwordNueva, fotoBase64, quitarFoto, callback --> PUT /api/perfil
     * --------------------
     *
     * `fotoBase64` vacío y `quitarFoto` false = dejar la foto como está.
     */
    public void actualizar(String nombre, String apellidos, String email,
                           String password, String passwordNueva,
                           String fotoBase64, boolean quitarFoto,
                           PerfilCallback callback) {
        executor.execute(() -> {
            try {
                JSONObject cuerpo = new JSONObject()
                        .put("nombre", nombre)
                        .put("apellidos", apellidos)
                        .put("email", email)
                        .put("password", password)
                        .put("password_nueva", passwordNueva == null ? "" : passwordNueva)
                        .put("foto_base64", fotoBase64 == null ? "" : fotoBase64)
                        .put("quitar_foto", quitarFoto);

                String texto = peticion("PUT", urlBase + "/api/perfil", cuerpo.toString());
                JSONObject json = new JSONObject(texto);
                if (!json.optBoolean("ok", false)) {
                    throw new HttpException(400, json.optString("mensaje",
                            "No se ha podido actualizar el perfil."));
                }
                JSONObject objeto = json.optJSONObject("usuario");
                Usuario usuario = objeto == null ? null : Usuario.desdeJson(objeto.toString());
                if (usuario == null) {
                    throw new HttpException(400, "El servidor no devolvió el usuario actualizado.");
                }
                String mensaje = json.optString("mensaje", "Perfil actualizado correctamente.");
                principal.post(() -> callback.onExito(usuario, mensaje));
            } catch (HttpException e) {
                // OJO: el backend responde 401 tanto por "sesión inválida" como
                // por "contraseña actual incorrecta" (ApiAuth::estado). Por eso
                // solo se cierra sesión cuando el mensaje lo indica; si no, se
                // muestra el error y se mantiene la sesión, igual que la web.
                boolean sesionInvalida = e.codigo == 401 && esSesionInvalida(e.getMessage());
                principal.post(() -> callback.onError(e.getMessage(), sesionInvalida));
            } catch (Exception e) {
                principal.post(() -> callback.onError(
                        "No se ha podido conectar con el servidor ("
                                + e.getClass().getSimpleName() + ").", false));
            }
        });
    }

    /** -------------------- password --> DELETE /api/cuenta -------------------- */
    public void borrarCuenta(String password, MensajeCallback callback) {
        executor.execute(() -> {
            try {
                JSONObject cuerpo = new JSONObject().put("password", password);
                String texto = peticion("DELETE", urlBase + "/api/cuenta", cuerpo.toString());
                JSONObject json = new JSONObject(texto);
                if (!json.optBoolean("ok", false)) {
                    throw new HttpException(400, json.optString("mensaje",
                            "No se ha podido borrar la cuenta."));
                }
                String mensaje = json.optString("mensaje", "Cuenta eliminada correctamente.");
                principal.post(() -> callback.onExito(mensaje));
            } catch (HttpException e) {
                boolean sesionInvalida = e.codigo == 401 && esSesionInvalida(e.getMessage());
                principal.post(() -> callback.onError(e.getMessage(), sesionInvalida));
            } catch (Exception e) {
                principal.post(() -> callback.onError(
                        "No se ha podido conectar con el servidor ("
                                + e.getClass().getSimpleName() + ").", false));
            }
        });
    }

    /** -------------------- () --> () -------------------- */
    public void cerrar() {
        executor.shutdownNow();
    }

    /** -------------------- metodo, url, cuerpo --> json: Text -------------------- */
    private String peticion(String metodo, String url, String cuerpo) throws Exception {
        HttpURLConnection conexion = null;
        try {
            conexion = (HttpURLConnection) new URL(url).openConnection();
            conexion.setRequestMethod(metodo);
            conexion.setConnectTimeout(20000);
            conexion.setReadTimeout(20000);
            conexion.setRequestProperty("Accept", "application/json");

            // Todas las cabeceras ANTES de abrir el flujo de salida.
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
                throw new HttpException(codigo, mensajeDe(respuesta, "Error " + codigo + " del servidor."));
            }
            return respuesta;
        } finally {
            if (conexion != null) {
                conexion.disconnect();
            }
        }
    }

    /** -------------------- json, porDefecto --> mensaje: Text -------------------- */
    private static String mensajeDe(String json, String porDefecto) {
        try {
            return new JSONObject(json).optString("mensaje", porDefecto);
        } catch (JSONException e) {
            return porDefecto;
        }
    }

    /** -------------------- mensaje: Text --> sesion_invalida: B -------------------- */
    private static boolean esSesionInvalida(String mensaje) {
        if (mensaje == null) {
            return false;
        }
        String texto = mensaje.toLowerCase(java.util.Locale.ROOT);
        return texto.contains("sesión no es válida")
                || texto.contains("sesion no es valida")
                || texto.contains("cuenta no está activa")
                || texto.contains("cuenta no esta activa");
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

    private static final class HttpException extends Exception {
        private static final long serialVersionUID = 1L;

        private final int codigo;

        HttpException(int codigo, String mensaje) {
            super(mensaje);
            this.codigo = codigo;
        }
    }
}
