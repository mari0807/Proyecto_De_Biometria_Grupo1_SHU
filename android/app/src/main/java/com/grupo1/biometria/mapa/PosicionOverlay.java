package com.grupo1.biometria.mapa;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;

/**
 * --------------------
 * CD: PosicionOverlay = ( lat: R, lon: R, precision: R --> capa: Overlay )
 * CC: H26-T1. Punto azul con aro blanco y círculo de precisión en metros reales.
 * GR: El dibujo ocurre solo en el hilo de la UI.
 * --------------------
 */
public final class PosicionOverlay extends Overlay {

    private static final int AZUL = Color.parseColor("#1A73E8");

    private final Paint relleno = new Paint();
    private final Paint borde = new Paint();
    private final Paint precision = new Paint();

    private GeoPoint punto;
    private float precisionMetros;

    /** -------------------- () --> PosicionOverlay -------------------- */
    public PosicionOverlay() {
        relleno.setAntiAlias(true);
        relleno.setStyle(Paint.Style.FILL);
        relleno.setColor(AZUL);

        borde.setAntiAlias(true);
        borde.setStyle(Paint.Style.STROKE);
        borde.setStrokeWidth(4f);
        borde.setColor(Color.WHITE);

        precision.setAntiAlias(true);
        precision.setStyle(Paint.Style.FILL);
        precision.setColor(Color.argb(45, 26, 115, 232));
    }

    /** -------------------- lat, lon, metros --> set_ubicacion() -------------------- */
    public void setUbicacion(double latitud, double longitud, float precisionMetros) {
        this.punto = new GeoPoint(latitud, longitud);
        this.precisionMetros = precisionMetros;
    }

    /** -------------------- --> ubicacion: GeoPoint | NULL -------------------- */
    public GeoPoint getUbicacion() {
        return punto;
    }

    /** -------------------- canvas, mapa, sombra --> () -------------------- */
    @Override
    public void draw(Canvas canvas, MapView mapa, boolean shadow) {
        if (shadow || punto == null || mapa.getProjection() == null) {
            return;
        }
        android.graphics.Point pixel = mapa.getProjection().toPixels(punto, null);

        // Círculo de precisión (metros reales) y punto central.
        if (precisionMetros > 0) {
            float radio = Escala.metrosAPixeles(punto.getLatitude(),
                    mapa.getZoomLevelDouble(), precisionMetros);
            if (radio > 4f && radio < 4000f) {
                canvas.drawCircle(pixel.x, pixel.y, radio, precision);
            }
        }
        canvas.drawCircle(pixel.x, pixel.y, 10f, relleno);
        canvas.drawCircle(pixel.x, pixel.y, 10f, borde);
    }
}
