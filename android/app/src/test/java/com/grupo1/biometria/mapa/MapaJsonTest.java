package com.grupo1.biometria.mapa;

import com.grupo1.biometria.mapa.model.PuntoMapa;
import com.grupo1.biometria.mapa.model.ZonaDetalle;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MapaJsonTest {
    @Test
    public void parseaPuntosConColorDeLaApi() throws Exception {
        String json = "{\"ok\":true,\"puntos\":[{"
                + "\"id_nodo\":2,\"nombre\":\"Port de Gandia\","
                + "\"latitud\":38.9748,\"longitud\":-0.1655,"
                + "\"contaminante\":\"NO2\",\"unidad\":\"ppb\",\"valor\":180,"
                + "\"categoria\":\"mala\",\"color\":\"#E67E22\","
                + "\"fecha_hora\":\"2026-11-19 16:00:00\"}]}";

        List<PuntoMapa> puntos = MapaJson.puntos(json);
        assertEquals(1, puntos.size());
        assertEquals(2, puntos.get(0).getIdNodo());
        assertEquals("Port de Gandia", puntos.get(0).getNombre());
        assertEquals(38.9748, puntos.get(0).getLatitud(), 0.00001);
        assertEquals("#E67E22", puntos.get(0).getColor());
        assertTrue(MapaJson.ok(json));
    }

    @Test
    public void parseaEstacionOficial() throws Exception {
        String json = "{\"ok\":true,\"puntos\":[{"
                + "\"origen\":\"oficial\",\"id_estacion\":3,"
                + "\"nombre\":\"Valencia - Viveros\",\"fuente\":\"Generalitat Valenciana\","
                + "\"latitud\":39.479,\"longitud\":-0.369,"
                + "\"contaminante\":\"O3\",\"unidad\":\"ppb\",\"valor\":74,"
                + "\"categoria\":\"mala\",\"color\":\"#E67E22\","
                + "\"fecha_hora\":\"2026-12-10 16:00:00\"}]}";

        PuntoMapa punto = MapaJson.puntos(json).get(0);
        assertTrue(punto.esOficial());
        assertEquals(3, punto.getIdEstacion());
        assertEquals("Valencia - Viveros", punto.getNombre());
    }

    @Test
    public void parseaDetalleDeEstacionOficial() throws Exception {
        String json = "{\"ok\":true,\"zona\":{\"origen\":\"oficial\","
                + "\"id_estacion\":1,\"id_nodo\":0,\"fuente\":\"Generalitat Valenciana\","
                + "\"nombre\":\"Gandia - Av. de la Mar\",\"estado\":\"oficial\","
                + "\"contaminante\":\"NO2\",\"unidad\":\"ppb\","
                + "\"latitud\":38.9745,\"longitud\":-0.161,"
                + "\"actual\":{\"valor\":35,\"categoria\":\"moderada\",\"color\":\"#F1C40F\","
                + "\"fecha_hora\":\"2026-12-10 20:00:00\"},\"historial\":[]}}";

        ZonaDetalle zona = MapaJson.zona(json);
        assertTrue(zona.esOficial());
        assertEquals(1, zona.getIdEstacion());
        assertEquals("Generalitat Valenciana", zona.getFuente());
    }

    @Test
    public void aplicaFallbackCuandoNoHayColor() throws Exception {
        String json = "{\"ok\":true,\"puntos\":[{"
                + "\"id_nodo\":1,\"nombre\":\"Campus UPV\",\"latitud\":38.99646,"
                + "\"longitud\":-0.16603,\"contaminante\":\"CO2\",\"unidad\":\"ppm\","
                + "\"valor\":610,\"categoria\":\"buena\",\"color\":\"\","
                + "\"fecha_hora\":\"2026-11-19 16:00:00\"}]}";

        assertEquals("#1E8449", MapaJson.puntos(json).get(0).getColor());
    }

    @Test
    public void parseaZonaSinMediciones() throws Exception {
        String json = "{\"ok\":true,\"zona\":{\"id_nodo\":3,\"nombre\":\"Av. del Port\","
                + "\"estado\":\"activo\",\"contaminante\":\"PM2.5\",\"unidad\":\"µg/m³\","
                + "\"latitud\":38.9908,\"longitud\":-0.158,\"actual\":null,\"historial\":[]}}";

        ZonaDetalle zona = MapaJson.zona(json);
        assertEquals(3, zona.getIdNodo());
        assertNull(zona.getActual());
        assertTrue(zona.getHistorial().isEmpty());
    }

    @Test
    public void parseaHistorialYRespetaOkFalse() throws Exception {
        String json = "{\"ok\":true,\"zona\":{\"id_nodo\":1,\"nombre\":\"Campus UPV\","
                + "\"estado\":\"activo\",\"contaminante\":\"CO2\",\"unidad\":\"ppm\","
                + "\"latitud\":38.99646,\"longitud\":-0.16603,"
                + "\"actual\":{\"valor\":610,\"categoria\":\"buena\",\"color\":\"#2ECC71\","
                + "\"fecha_hora\":\"2026-11-19 16:00:00\"},"
                + "\"historial\":[{\"valor\":610,\"categoria\":\"buena\",\"color\":\"#2ECC71\","
                + "\"fecha_hora\":\"2026-11-19 16:00:00\"},"
                + "{\"valor\":1650,\"categoria\":\"mala\",\"color\":\"#E67E22\","
                + "\"fecha_hora\":\"2026-11-19 14:00:00\"}]}}";

        ZonaDetalle zona = MapaJson.zona(json);
        assertEquals(2, zona.getHistorial().size());
        assertEquals("#E67E22", zona.getHistorial().get(1).getColor());
        assertEquals("La sesión no es válida.",
                MapaJson.mensaje("{\"ok\":false,\"mensaje\":\"La sesión no es válida.\"}", "error"));
        assertFalse(MapaJson.ok("{\"ok\":false}"));
    }

    @Test
    public void filtrosMapaConstruyeConsultaSoloConValidos() {
        assertEquals("", FiltrosMapa.vacios().consulta());
        assertEquals("", new FiltrosMapa("SO2", "otro", "extrema", "99d").consulta());
        assertEquals("", new FiltrosMapa("", "ambos", "", "todo").consulta());
        FiltrosMapa filtros = new FiltrosMapa("PM2.5", "portador", "mala", "24h");
        assertEquals("contaminante=PM2.5&origen=portador&categoria=mala",
                filtros.consulta().replaceAll("&desde=[^&]+", ""));
        assertTrue(filtros.consulta().contains("&desde="));
        assertEquals("2026-11-18 12:00:00",
                FiltrosMapa.desdeUtc(24, 1795089600000L));
    }

    @Test
    public void filtrosMapaSeparaCapasPorProcedencia() {
        PuntoMapa portador = new PuntoMapa(1, "portador", 0, "Campus UPV", 38.99, -0.16,
                "CO2", "ppm", 610, "buena", "", "2026-11-19 12:00:00");
        PuntoMapa oficial = new PuntoMapa(0, "oficial", 3, "Valencia - Viveros", 39.479, -0.369,
                "O3", "ppb", 74, "mala", "", "2026-11-19 12:00:00");
        List<PuntoMapa> puntos = Arrays.asList(portador, oficial);

        assertFalse(FiltrosMapa.esOficial(portador));
        assertTrue(FiltrosMapa.esOficial(oficial));

        FiltrosMapa.ResultadoCapas defecto = FiltrosMapa.separarCapas(puntos, FiltrosMapa.capasPorDefecto());
        assertEquals(2, defecto.calor.size());
        assertEquals(2, defecto.marcadores.size());
        assertEquals(2, defecto.visibles.size());

        FiltrosMapa.ResultadoCapas sinMarcadores =
                FiltrosMapa.separarCapas(puntos, new FiltrosMapa.Capas(true, false, false));
        assertEquals(2, sinMarcadores.calor.size());
        assertTrue(sinMarcadores.marcadores.isEmpty());

        FiltrosMapa.ResultadoCapas soloOficiales =
                FiltrosMapa.separarCapas(puntos, new FiltrosMapa.Capas(false, false, true));
        assertTrue(soloOficiales.calor.isEmpty());
        assertEquals(1, soloOficiales.marcadores.size());
        assertTrue(FiltrosMapa.esOficial(soloOficiales.marcadores.get(0)));

        FiltrosMapa.ResultadoCapas apagado =
                FiltrosMapa.separarCapas(puntos, new FiltrosMapa.Capas(false, false, false));
        assertTrue(apagado.visibles.isEmpty());
    }
}
