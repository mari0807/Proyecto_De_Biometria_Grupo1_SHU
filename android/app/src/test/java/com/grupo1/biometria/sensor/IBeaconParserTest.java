package com.grupo1.biometria.sensor;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class IBeaconParserTest {
    private static byte[] beaconMari(int major, int minor) {
        byte[] datos = new byte[23];
        datos[0] = 0x02;
        datos[1] = 0x15;
        int[] uuid = {
                0x45, 0x50, 0x53, 0x47,
                0x2D, 0x47,
                0x54, 0x49,
                0x20, 0x2D,
                0x4F, 0x33, 0x20, 0x20, 0x20, 0x20
        };
        for (int i = 0; i < uuid.length; i++) {
            datos[2 + i] = (byte) uuid[i];
        }
        datos[18] = (byte) ((major >> 8) & 0xFF);
        datos[19] = (byte) (major & 0xFF);
        datos[20] = (byte) ((minor >> 8) & 0xFF);
        datos[21] = (byte) (minor & 0xFF);
        datos[22] = (byte) 0xC5;
        return datos;
    }

    @Test
    public void parseaElBeaconDelProyecto() {
        IBeaconParser.Datos datos = IBeaconParser.parse(beaconMari(1, 250));

        assertEquals("45505347-2d47-5449-202d-4f3320202020", datos.uuid);
        assertEquals(1, datos.major);
        assertEquals(250, datos.minor);
    }

    @Test
    public void rechazaDatosQueNoSonIBeacon() {
        byte[] datos = beaconMari(1, 1);
        datos[0] = 0x01;

        assertNull(IBeaconParser.parse(datos));
        assertNull(IBeaconParser.parse(null));
        assertNull(IBeaconParser.parse(new byte[]{0x02, 0x15}));
    }

    @Test
    public void elMinorNoFormaParteDeLaIdentidad() {
        SensorBle primero = new SensorBle("45505347-2d47-5449-202d-4f3320202020", 1, 100, "", "AA", -60);
        SensorBle segundo = new SensorBle("45505347-2d47-5449-202d-4f3320202020", 1, 300, "", "AA", -70);

        assertEquals(primero.clave(), segundo.clave());
    }
}
