package com.grupo1.biometria.mapa;

/**
 * --------------------
 * CD: Escala = ( metros_a_pixeles(lat, zoom, metros) --> pixeles: R )
 * CC: Conversión metros↔píxeles de la proyección Web Mercator de osmdroid.
 *     Sirve para que los halos del mapa de calor y el círculo de precisión
 *     respondan a distancias reales, no a tamaños de pantalla (H15-T3).
 * GR: Función pura; segura entre hilos.
 * --------------------
 */
public final class Escala {

    /** Circunferencia terrestre en metros (Web Mercator). */
    private static final double CIRCUNFERENCIA = 40075016.686;

    private Escala() {
    }

    /** -------------------- lat, zoom --> metros_por_pixel: R -------------------- */
    public static double metrosPorPixel(double latitud, double zoom) {
        double latitudLimitada = Math.max(-85.05112878, Math.min(85.05112878, latitud));
        return (CIRCUNFERENCIA * Math.cos(Math.toRadians(latitudLimitada)))
                / (256.0 * Math.pow(2.0, zoom));
    }

    /** -------------------- lat, zoom, metros --> pixeles: R -------------------- */
    public static float metrosAPixeles(double latitud, double zoom, double metros) {
        double porPixel = metrosPorPixel(latitud, zoom);
        if (porPixel <= 0) {
            return 0f;
        }
        return (float) (metros / porPixel);
    }
}
