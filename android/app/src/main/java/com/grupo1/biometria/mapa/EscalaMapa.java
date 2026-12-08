package com.grupo1.biometria.mapa;

/**
 * --------------------
 * CD: EscalaMapa = ( latitud: R, zoom: R, metros: R --> pixeles: R )
 * CC: 30 m de referencia sobre Web Mercator (256 px por tesela); no depende
 *     del tamaño de pantalla ni de la densidad del dispositivo.
 * GR: Clase pura y sin estado: segura entre hilos.
 * --------------------
 */
public final class EscalaMapa {
    public static final double METROS_REFERENCIA = 30d;
    public static final double RADIO_TIERRA_M = 6378137d;

    private EscalaMapa() {
    }

    /** -------------------- latitud: R, zoom: R, metros: R --> pixeles: R -------------------- */
    public static double pixeles(double latitud, double zoom, double metros) {
        double radianes = Math.toRadians(Math.max(-85d, Math.min(85d, latitud)));
        double metrosPorPixel = Math.cos(radianes) * 2d * Math.PI * RADIO_TIERRA_M / (256d * Math.pow(2d, zoom));
        return Math.max(1d, metros / metrosPorPixel);
    }

    /** -------------------- latitud: R, zoom: R --> pixeles: R -------------------- */
    public static double pixelesReferencia(double latitud, double zoom) {
        return pixeles(latitud, zoom, METROS_REFERENCIA);
    }
}
