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
 * CD: UbicacionOverlay = ( punto: GeoPoint? --> capa: Overlay )
 * CC: Punto azul con anillo blanco para la posición del usuario (H26).
 * GR: Estado copiado en el hilo de la UI; sin cálculos de red.
 * --------------------
 */
public final class UbicacionOverlay extends Overlay {
    private final Paint relleno = new Paint();
    private final Paint borde = new Paint();
    private final float radio;
    private final float grosor;
    private GeoPoint punto;

    /** -------------------- contexto --> UbicacionOverlay -------------------- */
    public UbicacionOverlay(Context contexto) {
        float densidad = contexto.getResources().getDisplayMetrics().density;
        radio = 9f * densidad;
        grosor = 3f * densidad;
        relleno.setAntiAlias(true);
        relleno.setStyle(Paint.Style.FILL);
        relleno.setColor(Color.parseColor("#155B91"));
        borde.setAntiAlias(true);
        borde.setStyle(Paint.Style.STROKE);
        borde.setStrokeWidth(grosor);
        borde.setColor(Color.WHITE);
    }

    /** -------------------- punto: GeoPoint? --> () -------------------- */
    public void setPunto(GeoPoint punto) {
        this.punto = punto;
    }

    /** -------------------- () --> punto: GeoPoint? -------------------- */
    public GeoPoint getPunto() {
        return punto;
    }

    /** -------------------- canvas, mapa, sombra --> () -------------------- */
    @Override
    public void draw(Canvas canvas, MapView mapa, boolean shadow) {
        if (shadow || punto == null || mapa.getProjection() == null) {
            return;
        }
        android.graphics.Point pixel = mapa.getProjection().toPixels(punto, null);
        canvas.drawCircle(pixel.x, pixel.y, radio, relleno);
        canvas.drawCircle(pixel.x, pixel.y, radio, borde);
    }
}
