package com.grupo1.biometria.mapa;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * H15-T3: el halo del mapa de calor parte de metros reales sobre el terreno
 * (40 m) y aplica un factor visual para que se lea a zoom de ciudad.
 */
public class CalorOverlayTest {

    private static final double LAT = 38.97;   // Gandia
    private static final float DENSIDAD = 3f;  // típico XXHDPI

    @Test
    public void elRadioSigueAlZoomEnMetrosReales() {
        float zoomLejos = CalorOverlay.radioPixeles(LAT, 12, DENSIDAD);
        float zoomCerca = CalorOverlay.radioPixeles(LAT, 18, DENSIDAD);
        assertTrue("El halo debe crecer al acercar el zoom", zoomCerca > zoomLejos);
    }

    @Test
    public void elRadioAplicaElFactorVisualCuandoNoSeAcota() {
        // A zoom 18 la conversión supera el mínimo, así que debe coincidir
        // con 40 m reales en píxeles multiplicados por el factor visual.
        float esperado = Escala.metrosAPixeles(LAT, 18, CalorOverlay.RADIO_METROS)
                * CalorOverlay.FACTOR_HALO_VISUAL;
        assertEquals(esperado, CalorOverlay.radioPixeles(LAT, 18, DENSIDAD), 0.01f);
    }

    @Test
    public void elHaloNoDesapareceAlAlejarElMapa() {
        float lejos = CalorOverlay.radioPixeles(LAT, 10, DENSIDAD);
        assertTrue("Debe quedar un mínimo visible", lejos >= 6f * DENSIDAD);
    }
}
