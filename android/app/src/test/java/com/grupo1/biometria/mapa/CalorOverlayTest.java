package com.grupo1.biometria.mapa;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * H15-T3: el halo del mapa de calor representa metros reales sobre el terreno
 * y debe escalar con el zoom; no puede quedarse con un tamaño fijo en píxeles.
 */
public class CalorOverlayTest {

    private static final double LAT = 38.97;   // Gandia

    @Test
    public void elRadioSigueAlZoomEnMetrosReales() {
        float zoomLejos = CalorOverlay.radioPixeles(LAT, 12);
        float zoomCerca = CalorOverlay.radioPixeles(LAT, 18);
        assertTrue("El halo debe crecer al acercar el zoom", zoomCerca > zoomLejos);
        assertTrue(
                "Al alejar 6 niveles el halo debe reducirse mucho más que un tamaño fijo",
                zoomCerca > zoomLejos * 10f
        );
    }

    @Test
    public void elRadioCorrespondeAlRadioReal() {
        float esperado = Escala.metrosAPixeles(LAT, 18, CalorOverlay.RADIO_METROS);
        assertEquals(esperado, CalorOverlay.radioPixeles(LAT, 18), 0.01f);
    }

    @Test
    public void elHaloSigueSiendoPositivoAlAlejarElMapa() {
        float lejos = CalorOverlay.radioPixeles(LAT, 10);
        assertTrue("Debe conservar la escala real, aunque sea pequeño", lejos > 0f);
    }
}
