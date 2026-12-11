package com.grupo1.biometria.sensor;

import java.util.Locale;

/**
 * --------------------
 * CD: SensorBle = ( uuid: Text, major: N, minor: N, nombre: Text?,
 *                   direccion: Text, rssi: N )
 * CC: H19. Beacon encontrado por el escáner, antes de vincularlo en el servidor.
 * --------------------
 */
public final class SensorBle {
    private final String uuid;
    private final int major;
    private final int minor;
    private final String nombre;
    private final String direccion;
    private final int rssi;

    public SensorBle(String uuid, int major, int minor, String nombre, String direccion, int rssi) {
        this.uuid = uuid == null ? "" : uuid.toLowerCase(Locale.US);
        this.major = major;
        this.minor = minor;
        this.nombre = nombre == null ? "" : nombre.trim();
        this.direccion = direccion == null ? "" : direccion.trim();
        this.rssi = rssi;
    }

    public String getUuid() {
        return uuid;
    }

    public int getMajor() {
        return major;
    }

    public int getMinor() {
        return minor;
    }

    public String getDireccion() {
        return direccion;
    }

    public int getRssi() {
        return rssi;
    }

    /** Clave de identidad (uuid + major); el minor es la medición. */
    public String clave() {
        return uuid + "|" + major;
    }

    /** Texto para el diálogo de selección. */
    public String etiqueta() {
        String base = nombre.isEmpty()
                ? (direccion.isEmpty() ? "Sensor QuéAire" : direccion)
                : nombre;
        return base + " · major " + major + " · " + rssi + " dBm";
    }
}
