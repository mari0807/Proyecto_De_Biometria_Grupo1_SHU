package com.grupo1.biometria.mapa;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import com.grupo1.biometria.mapa.model.PuntoMapa;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;

import java.util.ArrayList;
import java.util.List;

/**
 * --------------------
 * CD: CalorOverlay = ( puntos: [ PuntoMapa ] --> capa: Overlay )
 * CC: H15-T3. El halo de cada nodo representa un radio real de
 *     {@link #RADIO_METROS} sobre el terreno y se convierte a píxeles según el
 *     zoom con {@link Escala}. No hay tamaño fijo: al alejar el mapa el halo
 *     se reduce igual que la distancia real.
 * GR: La lista se copia al asignarla; el dibujo ocurre solo en el hilo de la UI.
 * --------------------
 */
public final class CalorOverlay extends Overlay {

    /** Radio de influencia de cada nodo, en metros reales (H15-T3: 20-50 m). */
    public static final double RADIO_METROS = 50.0;

    private final Paint pintura = new Paint();
    private List<PuntoMapa> puntos = new ArrayList<>();

    /** -------------------- contexto --> CalorOverlay -------------------- */
    public CalorOverlay(Context contexto) {
        pintura.setAntiAlias(true);
    }

    /** -------------------- puntos: [ PuntoMapa ] --> () -------------------- */
    public void setPuntos(List<PuntoMapa> puntos) {
        this.puntos = puntos == null ? new ArrayList<>() : new ArrayList<>(puntos);
    }

    /**
     * --------------------
     * lat: R, zoom: R --> radio: R
     * --------------------
     *
     * Radio en píxeles que representan {@link #RADIO_METROS} metros reales a la
     * latitud y zoom actuales. Escala siempre con el zoom: no hay suelo fijo.
     */
    public static float radioPixeles(double latitud, double zoom) {
        return Escala.metrosAPixeles(latitud, zoom, RADIO_METROS);
    }

    /** -------------------- canvas, mapa, sombra --> () -------------------- */
    @Override
    public void draw(Canvas canvas, MapView mapa, boolean shadow) {
        if (shadow || puntos.isEmpty() || mapa.getProjection() == null) {
            return;
        }
        double zoom = mapa.getZoomLevelDouble();
        for (PuntoMapa punto : puntos) {
            android.graphics.Point pixel = mapa.getProjection()
                    .toPixels(new GeoPoint(punto.getLatitud(), punto.getLongitud()), null);
            int color = seguro(punto.getColor());
            int rojo = Color.red(color);
            int verde = Color.green(color);
            int azul = Color.blue(color);
            int alfa = (int) Math.round(255 * Paleta.intensidad(punto.getCategoria()));

            float radio = radioPixeles(punto.getLatitud(), zoom);
            RadialGradient degradado = new RadialGradient(
                    pixel.x, pixel.y, radio,
                    new int[]{
                            Color.argb(alfa, rojo, verde, azul),
                            Color.argb(alfa / 2, rojo, verde, azul),
                            Color.argb(0, rojo, verde, azul)
                    },
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP
            );
            pintura.setShader(degradado);
            canvas.drawCircle(pixel.x, pixel.y, radio, pintura);
        }
        pintura.setShader(null);
    }

    /** -------------------- color: Text --> colorSeguro: N -------------------- */
    private static int seguro(String color) {
        try {
            return Color.parseColor(color);
        } catch (IllegalArgumentException e) {
            return Color.GRAY;
        }
    }
}
