package com.grupo1.biometria.sensor;

import java.util.Locale;

/**
 * --------------------
 * CD: IBeaconParser = ( manufacturerData: [B] --> Datos | NULL )
 * CC: H19. Datos de fabricante Apple (0x004C) con el formato iBeacon:
 *     02 15 + UUID(16) + major(2) + minor(2) + txPower(1).
 * GR: Sin estado; se puede probar con JUnit sin Android.
 * --------------------
 */
public final class IBeaconParser {
    public static final int APPLE_MANUFACTURER_ID = 0x004C;

    private IBeaconParser() {
    }

    /** -------------------- datos: [B] --> beacon: Datos|NULL -------------------- */
    public static Datos parse(byte[] datos) {
        if (datos == null || datos.length < 23) {
            return null;
        }
        if ((datos[0] & 0xFF) != 0x02 || (datos[1] & 0xFF) != 0x15) {
            return null;
        }

        int[] uuid = new int[16];
        for (int i = 0; i < uuid.length; i++) {
            uuid[i] = datos[2 + i] & 0xFF;
        }
        String textoUuid = String.format(
                Locale.US,
                "%02x%02x%02x%02x-%02x%02x-%02x%02x-%02x%02x-%02x%02x%02x%02x%02x%02x",
                uuid[0], uuid[1], uuid[2], uuid[3],
                uuid[4], uuid[5], uuid[6], uuid[7],
                uuid[8], uuid[9], uuid[10], uuid[11],
                uuid[12], uuid[13], uuid[14], uuid[15]);

        int major = ((datos[18] & 0xFF) << 8) | (datos[19] & 0xFF);
        int minor = ((datos[20] & 0xFF) << 8) | (datos[21] & 0xFF);

        return new Datos(textoUuid, major, minor);
    }

    /** Identidad de un beacon iBeacon. */
    public static final class Datos {
        public final String uuid;
        public final int major;
        public final int minor;

        Datos(String uuid, int major, int minor) {
            this.uuid = uuid;
            this.major = major;
            this.minor = minor;
        }
    }
}
