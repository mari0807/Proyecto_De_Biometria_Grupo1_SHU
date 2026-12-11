package com.grupo1.biometria.sensor.model;

import java.io.Serializable;

/**
 * --------------------
 * CD: MiSensor = ( id_nodo: N, nombre: Text, vinculado: B, enchufado: B,
 *                  ultima_medicion: UltimaMedicion | NULL )
 * CC: `sensor: null` en /api/mi-sensor se representa como null en el cliente.
 * GR: Inmutable; el estado de conexión lo calcula el backend.
 * --------------------
 */
public final class MiSensor implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int idNodo;
    private final String uuid;
    private final int major;
    private final String nombre;
    private final boolean vinculado;
    private final boolean enchufado;
    private final UltimaMedicion ultimaMedicion;

    /** -------------------- datos API --> MiSensor -------------------- */
    public MiSensor(int idNodo, String uuid, int major, String nombre, boolean vinculado,
                    boolean enchufado, UltimaMedicion ultimaMedicion) {
        this.idNodo = idNodo;
        this.uuid = uuid == null ? "" : uuid;
        this.major = major;
        this.nombre = nombre == null ? "" : nombre;
        this.vinculado = vinculado;
        this.enchufado = enchufado;
        this.ultimaMedicion = ultimaMedicion;
    }

    public int getIdNodo() {
        return idNodo;
    }

    public String getUuid() {
        return uuid;
    }

    public int getMajor() {
        return major;
    }

    public String getNombre() {
        return nombre;
    }

    public boolean isVinculado() {
        return vinculado;
    }

    public boolean isEnchufado() {
        return enchufado;
    }

    public UltimaMedicion getUltimaMedicion() {
        return ultimaMedicion;
    }
}
