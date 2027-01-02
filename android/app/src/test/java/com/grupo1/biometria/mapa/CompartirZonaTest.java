package com.grupo1.biometria.mapa;

import com.grupo1.biometria.mapa.model.ZonaDetalle;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CompartirZonaTest {
    @Test
    public void construyeEnlaceDeNodoConVista() {
        ZonaDetalle zona = new ZonaDetalle(7, "Campus UPV", "activo", "CO2", "ppm",
                38.974812, -0.165512, null, Collections.emptyList());

        String enlace = CompartirZona.enlace("https://rsanrod1.upv.edu.es/", zona);
        assertEquals("https://rsanrod1.upv.edu.es/user.html?id_nodo=7&lat=38.97481&lon=-0.16551&zoom=16", enlace);
    }

    @Test
    public void construyeEnlaceDeEstacionOficial() {
        ZonaDetalle zona = new ZonaDetalle(0, "oficial", 3, "Generalitat Valenciana",
                "Valencia - Viveros", "oficial", "O3", "ppb", 39.479, -0.369,
                null, Collections.emptyList());

        String enlace = CompartirZona.enlace("https://rsanrod1.upv.edu.es", zona);
        assertEquals("https://rsanrod1.upv.edu.es/user.html?id_estacion=3&lat=39.47900&lon=-0.36900&zoom=16", enlace);
    }

    @Test
    public void ignoraCoordenadasInvalidasYEntradasNulas() {
        ZonaDetalle sinCoordenadas = new ZonaDetalle(2, "Sin coords", "activo", "NO2", "ppb",
                999, 999, null, Collections.emptyList());
        assertEquals("https://rsanrod1.upv.edu.es/user.html?id_nodo=2",
                CompartirZona.enlace("https://rsanrod1.upv.edu.es", sinCoordenadas));
        assertEquals("", CompartirZona.enlace("https://rsanrod1.upv.edu.es", null));
        assertEquals("", CompartirZona.enlace("", sinCoordenadas));
        assertTrue(CompartirZona.enlace("https://rsanrod1.upv.edu.es", sinCoordenadas)
                .startsWith("https://rsanrod1.upv.edu.es/user.html?"));
    }
}
