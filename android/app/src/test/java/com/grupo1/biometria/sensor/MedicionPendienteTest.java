package com.grupo1.biometria.sensor;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class MedicionPendienteTest {
    @Test
    public void serializaYRecuperaConUbicacion() throws Exception {
        MedicionPendiente original = new MedicionPendiente(
                "45505347-2d47-5449-202d-4f3320202020",
                1, 250, "2026-12-11 10:00:00", 38.99646, -0.16603);

        JSONObject json = original.aJson();
        MedicionPendiente copia = MedicionPendiente.desdeJson(json);

        assertEquals(original.uuid, copia.uuid);
        assertEquals(original.major, copia.major);
        assertEquals(original.minor, copia.minor);
        assertEquals(original.fechaHora, copia.fechaHora);
        assertEquals(original.latitud, copia.latitud);
        assertEquals(original.longitud, copia.longitud);
    }

    @Test
    public void admiteMedicionesEsperandoGps() throws Exception {
        MedicionPendiente original = new MedicionPendiente(
                "45505347-2d47-5449-202d-4f3320202020",
                1, 100, "2026-12-11 10:00:00", null, null);

        MedicionPendiente copia = MedicionPendiente.desdeJson(original.aJson());

        assertNull(copia.latitud);
        assertNull(copia.longitud);
    }
}
