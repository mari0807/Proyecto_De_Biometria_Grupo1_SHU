package com.grupo1.biometria.mapa;

import com.grupo1.biometria.mapa.model.ZonaDetalle;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * --------------------
 * CD: ( Text, ZonaDetalle --> enlace: Text )
 * CC: Parámetros de enlace `?id_nodo=`, `?id_estacion=` y `?lat=&lon=&zoom=` de H38;
 *     destino `user.html` del mismo servidor que `/api/mapa` (`UrlServidor`).
 * GR: Clase inmutable y pura, sin dependencias Android; solo comparte el enlace,
 *     nunca valores de mediciones (RNF-09).
 * --------------------
 */
public final class CompartirZona {
    private static final String RUTA = "/user.html";
    private static final String ZOOM = "16";

    private CompartirZona() {
    }

    /** -------------------- baseUrl: Text, zona: ZonaDetalle --> enlace: Text -------------------- */
    public static String enlace(String baseUrl, ZonaDetalle zona) {
        if (zona == null) return "";
        String base = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        if (base.isEmpty()) return "";

        StringBuilder consulta = new StringBuilder();
        if (zona.esOficial() && zona.getIdEstacion() > 0) {
            anadir(consulta, "id_estacion", String.valueOf(zona.getIdEstacion()));
        } else if (zona.getIdNodo() > 0) {
            anadir(consulta, "id_nodo", String.valueOf(zona.getIdNodo()));
        }

        if (coordenadasValidas(zona.getLatitud(), zona.getLongitud())) {
            anadir(consulta, "lat", String.format(Locale.US, "%.5f", zona.getLatitud()));
            anadir(consulta, "lon", String.format(Locale.US, "%.5f", zona.getLongitud()));
            anadir(consulta, "zoom", ZOOM);
        }
        return consulta.length() == 0 ? base + RUTA : base + RUTA + "?" + consulta;
    }

    /** -------------------- consulta, clave, valor: Text --> () -------------------- */
    private static void anadir(StringBuilder consulta, String clave, String valor) {
        if (consulta.length() > 0) consulta.append('&');
        consulta.append(clave).append('=').append(codificar(valor));
    }

    /** -------------------- texto: Text --> codificado: Text -------------------- */
    private static String codificar(String texto) {
        try {
            return URLEncoder.encode(texto, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return texto;
        }
    }

    /** -------------------- lat, lon: N --> validas: B -------------------- */
    private static boolean coordenadasValidas(double lat, double lon) {
        return Double.isFinite(lat) && Double.isFinite(lon)
                && lat >= -90.0 && lat <= 90.0 && lon >= -180.0 && lon <= 180.0;
    }
}
