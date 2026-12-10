package com.grupo1.biometria.mapa;

import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class EscalaTest {

    @Test
    public void alAcercarElZoomBajanLosMetrosPorPixel() {
        double lejos = Escala.metrosPorPixel(38.97, 13);
        double cerca = Escala.metrosPorPixel(38.97, 18);
        assertTrue("A más zoom, menos metros por píxel", cerca < lejos);
    }

    @Test
    public void losMetrosRealesOcupanMasPixelesAlAcercar() {
        float conZoomBajo = Escala.metrosAPixeles(38.97, 13, 50);
        float conZoomAlto = Escala.metrosAPixeles(38.97, 18, 50);
        assertTrue("50 m deben ocupar más píxeles con más zoom", conZoomAlto > conZoomBajo);
    }

    @Test
    public void cincuentaMetrosSonUnHaloRazonable() {
        // A zoom 17 en Gandia, 50 m deben ser unas decenas de píxeles (no 0 ni miles).
        float pixeles = Escala.metrosAPixeles(38.97, 17, 50);
        assertTrue("50 m a zoom 17: " + pixeles, pixeles > 5 && pixeles < 500);
    }

    @Test
    public void treintaMetrosDeReferenciaDanUnRadioVisible() {
        float zoom13 = Escala.metrosAPixeles(38.9748, 13, 30);
        float zoom17 = Escala.metrosAPixeles(38.9748, 17, 30);
        assertTrue("30 m a zoom 13: " + zoom13, zoom13 > 1.9 && zoom13 < 2.1);
        assertTrue("30 m a zoom 17: " + zoom17, zoom17 > 31 && zoom17 < 34);
        assertTrue(zoom17 > zoom13);
    }

    @Test
    public void enElEcuadorHayMenosMetrosPorPixelQueEnLosPolos() {
        double ecuador = Escala.metrosPorPixel(0, 15);
        double gandia = Escala.metrosPorPixel(38.97, 15);
        assertTrue("La escala depende de la latitud", gandia < ecuador);
    }
}
