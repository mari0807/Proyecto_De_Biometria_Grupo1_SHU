package com.grupo1.biometria.mapa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EscalaMapaTest {

    private static final double LATITUD_GANDIA = 38.9748;

    @Test
    public void referenciaEsDeTreintaMetros() {
        assertEquals(30d, EscalaMapa.METROS_REFERENCIA, 0.0001);
        double zoom13 = EscalaMapa.pixelesReferencia(LATITUD_GANDIA, 13);
        double zoom17 = EscalaMapa.pixelesReferencia(LATITUD_GANDIA, 17);
        assertTrue(zoom13 > 1.9 && zoom13 < 2.1);
        assertTrue(zoom17 > 31 && zoom17 < 34);
        assertTrue(zoom17 > zoom13);
    }

    @Test
    public void escalaCreceConElZoomYLaLatitud() {
        assertTrue(EscalaMapa.pixelesReferencia(LATITUD_GANDIA, 16)
                > EscalaMapa.pixelesReferencia(LATITUD_GANDIA, 15));
        assertTrue(EscalaMapa.pixelesReferencia(60d, 16)
                > EscalaMapa.pixelesReferencia(0d, 16));
    }

    @Test
    public void hayUnPixelMinimoParaLosPuntosMasLejanos() {
        assertEquals(1d, EscalaMapa.pixeles(0d, 0d, 100000d), 0.0001);
    }
}
