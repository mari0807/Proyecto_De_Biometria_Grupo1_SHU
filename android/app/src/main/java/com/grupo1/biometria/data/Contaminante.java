package com.grupo1.biometria.data;

/**
 * Contaminante del catálogo de administración.
 */
public final class Contaminante {
    public final int idContaminante;
    public final String nombre;
    public final String unidad;

    public Contaminante(int idContaminante, String nombre, String unidad) {
        this.idContaminante = idContaminante;
        this.nombre = nombre == null ? "" : nombre;
        this.unidad = unidad == null ? "" : unidad;
    }

    public String etiqueta() {
        return unidad.isEmpty() ? nombre : nombre + " (" + unidad + ")";
    }
}
