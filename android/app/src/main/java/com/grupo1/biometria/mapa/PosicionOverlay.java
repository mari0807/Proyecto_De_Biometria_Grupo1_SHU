package com.grupo1.biometria.mapa;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;

/**
 * --------------------
 * CD: PosicionOverlay = ( lat: R, lon: R, precision: R --> capa: Overlay )
 * CC: H26-T1. Punto azul con halo, aro blanco y círculo de precisión en metros.
 *     El tamaño se define en dp, así se ve igual en cualquier pantalla.
 * GR: El dibujo ocurre solo en el hilo de la UI.
 * --------------------
 */
public final class PosicionOverlay extends Overlay {

    private static final int AZUL = Color.parseColor("#1A73E8");

    /** Radio del punto en dp (antes 10 px fijos: casi invisible en XXHDPI). */
    private static final float RADIO_DP = 6f;

    private final float densidad;
    private final Paint halo = new Paint();
    private final Paint relleno = new Paint();
    private final Paint borde = new Paint();
    private final Paint precision = new Paint();

    private GeoPoint punto;
    private float precisionMetros;

    /** -------------------- contexto --> PosicionOverlay -------------------- */
    public PosicionOverlay(Context contexto) {
        densidad = contexto.getResources().getDisplayMetrics().density;

        halo.setAntiAlias(true);
        halo.setStyle(Paint.Style.FILL);
        halo.setColor(Color.argb(38, 26, 115, 232));

        relleno.setAntiAlias(true);
        relleno.setStyle(Paint.Style.FILL);
        relleno.setColor(AZUL);

        borde.setAntiAlias(true);
        borde.setStyle(Paint.Style.STROKE);
        borde.setStrokeWidth(2.5f * densidad);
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

        // Círculo de precisión (metros reales) bajo el punto.
        if (precisionMetros > 0) {
            float radioPrecision = Escala.metrosAPixeles(punto.getLatitude(),
                    mapa.getZoomLevelDouble(), precisionMetros);
            if (radioPrecision > 4f && radioPrecision < 4000f) {
                canvas.drawCircle(pixel.x, pixel.y, radioPrecision, precision);
            }
        }

        float radio = RADIO_DP * densidad;
        canvas.drawCircle(pixel.x, pixel.y, radio * 1.8f, halo);
        canvas.drawCircle(pixel.x, pixel.y, radio, relleno);
        canvas.drawCircle(pixel.x, pixel.y, radio, borde);
    }
}
