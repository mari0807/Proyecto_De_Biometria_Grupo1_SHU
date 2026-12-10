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
 * CC: H15-T3. El halo de cada nodo cubre un radio real de {@link #RADIO_METROS}
 *     sobre el terreno (20-50 m de referencia), convertido a p├¡xeles seg├║n el
 *     zoom con {@link Escala}. As├¡ el dibujo no se deforma al cambiar de
 *     dispositivo ni al ampliar, y sigue vi├®ndose en todos los niveles de zoom.
 * GR: La lista se copia al asignarla; el dibujo ocurre solo en el hilo de la UI.
 * --------------------
 */
public final class CalorOverlay extends Overlay {

    /** Radio de influencia de cada nodo, en metros reales (H15-T3: 20-50 m). */
    public static final double RADIO_METROS = 40.0;

    /**
     * Suelo en dp: a zoom de ciudad 40 m ocupan ~2 px y el halo desaparecer├¡a.
     * A partir de zoom ~17 el radio ya es exactamente {@link #RADIO_METROS}.
     */
    private static final float RADIO_MINIMO_DP = 18f;

    private final float densidad;
    private final Paint pintura = new Paint();
    private List<PuntoMapa> puntos = new ArrayList<>();

    /** -------------------- contexto --> CalorOverlay -------------------- */
    public CalorOverlay(Context contexto) {
        densidad = contexto.getResources().getDisplayMetrics().density;
        pintura.setAntiAlias(true);
    }

    /** -------------------- puntos: [ PuntoMapa ] --> () -------------------- */
    public void setPuntos(List<PuntoMapa> puntos) {
        this.puntos = puntos == null ? new ArrayList<>() : new ArrayList<>(puntos);
    }

    /**
     * --------------------
     * lat: R, zoom: R, densidad: R --> radio: R
     * --------------------
     *
     * Radio en p├¡xeles que representan {@link #RADIO_METROS} metros reales a la
     * latitud y zoom actuales. Se acota por abajo para no desaparecer.
     */
    public static float radioPixeles(double latitud, double zoom, float densidad) {
        float calculado = Escala.metrosAPixeles(latitud, zoom, RADIO_METROS);
        return Math.max(calculado, RADIO_MINIMO_DP * densidad);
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

            float radio = radioPixeles(punto.getLatitud(), zoom, densidad);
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
