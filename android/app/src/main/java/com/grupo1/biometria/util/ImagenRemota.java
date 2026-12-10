package com.grupo1.biometria.util;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Carga la foto de perfil desde la API (`/perfiles/...`) sin librerías externas.
 *
 * La descarga va en un hilo de fondo y la vista se actualiza en el principal.
 */
public final class ImagenRemota {

    private static final ExecutorService HILO = Executors.newSingleThreadExecutor();
    private static final Handler PRINCIPAL = new Handler(Looper.getMainLooper());

    private ImagenRemota() {
    }

    /**
     * --------------------
     * url, vista, alFallo --> cargar() -->
     * --------------------
     *
     * Si la descarga falla se llama a `alFallo` (puede ser null).
     */
    public static void cargar(String url, ImageView vista, Runnable alFallo) {
        if (url == null || url.isEmpty() || vista == null) {
            if (alFallo != null) {
                alFallo.run();
            }
            return;
        }
        HILO.execute(() -> {
            Bitmap bitmap = null;
            HttpURLConnection conexion = null;
            try {
                conexion = (HttpURLConnection) new URL(url).openConnection();
                conexion.setConnectTimeout(8000);
                conexion.setReadTimeout(8000);
                conexion.setRequestProperty("Accept", "image/*");
                try (InputStream entrada = conexion.getInputStream()) {
                    bitmap = BitmapFactory.decodeStream(entrada);
                }
            } catch (Exception e) {
                bitmap = null;
            } finally {
                if (conexion != null) {
                    conexion.disconnect();
                }
            }
            final Bitmap resultado = bitmap;
            PRINCIPAL.post(() -> {
                if (resultado != null) {
                    vista.setImageBitmap(resultado);
                } else if (alFallo != null) {
                    alFallo.run();
                }
            });
        });
    }
}
