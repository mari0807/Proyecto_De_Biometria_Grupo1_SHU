package com.grupo1.biometria.data;

/**
 * --------------------
 * MedicionInforme
 * --------------------
 * Fila de un informe por zona y fecha devuelto por GET /api/informes.
 */
public final class MedicionInforme {
    public final int idMedicion;
    public final int idNodo;
    public final String nombreNodo;
    public final String contaminante;
    public final String unidad;
    public final double valor;
    public final String categoria;
    public final String color;
    public final String fechaHora;
    public final double latitud;
    public final double longitud;
    public final double distanciaM;

    public MedicionInforme(int idMedicion, int idNodo, String nombreNodo, String contaminante,
                           String unidad, double valor, String categoria, String color,
                           String fechaHora, double latitud, double longitud, double distanciaM) {
        this.idMedicion = idMedicion;
        this.idNodo = idNodo;
        this.nombreNodo = nombreNodo;
        this.contaminante = contaminante;
        this.unidad = unidad;
        this.valor = valor;
        this.categoria = categoria;
        this.color = color;
        this.fechaHora = fechaHora;
        this.latitud = latitud;
        this.longitud = longitud;
        this.distanciaM = distanciaM;
    }
}
