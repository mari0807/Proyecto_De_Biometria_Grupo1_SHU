package com.grupo1.biometria.sensor;

import com.grupo1.biometria.mapa.Paleta;
import com.grupo1.biometria.sensor.model.MiSensor;
import com.grupo1.biometria.sensor.model.UltimaMedicion;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SensorJsonTest {
    @Test
    public void parseaSensorEnchufadoConUltimaMedicion() throws Exception {
        String json = "{\"ok\":true,\"mensaje\":\"Sensor consultado correctamente.\","
                + "\"sensor\":{\"id_nodo\":12,\"nombre\":\"Sensor de casa\","
                + "\"vinculado\":true,\"enchufado\":true,\"ultima_medicion\":{"
                + "\"valor\":612.4,\"unidad\":\"ppm\",\"contaminante\":\"CO2\","
                + "\"fecha_hora\":\"2026-12-09 10:15:00\",\"categoria\":\"buena\","
                + "\"color\":\"#1E8449\"}}}";

        MiSensor sensor = SensorJson.sensor(json);
        assertNotNull(sensor);
        assertEquals(12, sensor.getIdNodo());
        assertEquals("Sensor de casa", sensor.getNombre());
        assertTrue(sensor.isVinculado());
        assertTrue(sensor.isEnchufado());
        assertNotNull(sensor.getUltimaMedicion());
        assertEquals(612.4, sensor.getUltimaMedicion().getValor(), 0.0001);
        assertEquals("ppm", sensor.getUltimaMedicion().getUnidad());
        assertEquals("CO2", sensor.getUltimaMedicion().getContaminante());
        assertEquals(Paleta.BUENA, sensor.getUltimaMedicion().getColor());
        assertTrue(SensorJson.ok(json));
    }

    @Test
    public void parseaSensorVinculadoSinMedicion() throws Exception {
        String json = "{\"ok\":true,\"sensor\":{\"id_nodo\":7,\"nombre\":\"Sensor del patio\","
                + "\"vinculado\":true,\"enchufado\":false,\"ultima_medicion\":null}}";

        MiSensor sensor = SensorJson.sensor(json);
        assertNotNull(sensor);
        assertTrue(sensor.isVinculado());
        assertFalse(sensor.isEnchufado());
        assertNull(sensor.getUltimaMedicion());
    }

    @Test
    public void devuelveNullCuandoNoHaySensorVinculado() throws Exception {
        String json = "{\"ok\":true,\"mensaje\":\"No tienes ningún sensor vinculado.\",\"sensor\":null}";

        assertNull(SensorJson.sensor(json));
        assertTrue(SensorJson.ok(json));
        assertEquals("No tienes ningún sensor vinculado.",
                SensorJson.mensaje(json, "Sin mensaje"));
    }

    @Test
    public void sensorPresenteSeConsideraVinculadoPorDefecto() throws Exception {
        String json = "{\"ok\":true,\"sensor\":{\"id_nodo\":3,\"enchufado\":true}}";

        MiSensor sensor = SensorJson.sensor(json);
        assertNotNull(sensor);
        assertTrue(sensor.isVinculado());
        assertTrue(sensor.isEnchufado());
        assertEquals("", sensor.getNombre());
    }

    @Test
    public void aplicaColorPorDefectoCuandoFaltaEnLaMedicion() throws Exception {
        String json = "{\"ok\":true,\"sensor\":{\"id_nodo\":1,\"nombre\":\"Sensor\","
                + "\"vinculado\":true,\"enchufado\":true,\"ultima_medicion\":{"
                + "\"valor\":20,\"unidad\":\"ppb\",\"contaminante\":\"NO2\","
                + "\"fecha_hora\":\"2026-12-09 10:15:00\",\"categoria\":\"mala\"}}}";

        UltimaMedicion medicion = SensorJson.sensor(json).getUltimaMedicion();
        assertEquals(Paleta.MALA, medicion.getColor());
    }

    @Test
    public void respetaOkFalseYMensajeDeError() {
        String json = "{\"ok\":false,\"mensaje\":\"La sesión no es válida.\"}";

        assertFalse(SensorJson.ok(json));
        assertEquals("La sesión no es válida.", SensorJson.mensaje(json, "error"));
        assertEquals("error", SensorJson.mensaje("{\"ok\":false}", "error"));
    }
}
