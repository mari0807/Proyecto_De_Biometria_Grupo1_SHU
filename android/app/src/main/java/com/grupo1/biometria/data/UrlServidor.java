package com.grupo1.biometria.data;

import android.content.Context;

import com.grupo1.biometria.BuildConfig;

/**
 * URL base fija de la API, definida en `build.gradle` (`BuildConfig.API_BASE`).
 *
 * La app ya no permite cambiarla desde la pantalla de login: todos los
 * usuarios apuntan al backend de producción.
 */
public final class UrlServidor {

    private UrlServidor() {
    }

    /**
     * --------------------
     * --> url() --> base: Text
     * --------------------
     */
    public static String url(Context contexto) {
        return BuildConfig.API_BASE;
    }
}
