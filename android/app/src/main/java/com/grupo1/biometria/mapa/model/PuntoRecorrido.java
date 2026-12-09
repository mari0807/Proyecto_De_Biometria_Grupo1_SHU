package com.grupo1.biometria.mapa.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * --------------------
 * CD: PuntoRecorrido = ( id_medicion: N, id_nodo: N, nombre_nodo: Text,
 *                        valor: R, fecha_hora: Text, latitud: R, longitud: R,
 *                        contaminante: Text, unidad: Text, categoria: Text, color: Text )
 * CC: Un punto corresponde a una medicion del usuario en un recorrido.
 * GR: Inmutable.
 * --------------------
 */
public final class PuntoRecorrido implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int idMedicion;
    private final int idNodo;
    private final String nombreNodo;
    private final double valor;
    private final String fechaHora;
    private final double latitud;
    private final double longitud;
    private final String contaminante;
    private final String unidad;
    private final String categoria;
    private final String color;

    /** -------------------- datos API --> PuntoRecorrido -------------------- */
    public PuntoRecorrido(int idMedicion, int idNodo, String nombreNodo, double valor, String fechaHora,
                          double latitud, double longitud, String contaminante, String unidad,
                          String categoria, String colorApi) {
        this.idMedicion = idMedicion;
        this.idNodo = idNodo;
        this.nombreNodo = nombreNodo == null ? "" : nombreNodo;
        this.valor = valor;
        this.fechaHora = fechaHora == null ? "" : fechaHora;
        this.latitud = latitud;
        this.longitud = longitud;
        this.contaminante = contaminante == null ? "" : contaminante;
        this.unidad = unidad == null ? "" : unidad;
        this.categoria = categoria == null || categoria.isEmpty() ? "sin_datos" : categoria;
        this.color = com.grupo1.biometria.mapa.Paleta.color(this.categoria, colorApi);
    }

    public int getIdMedicion() {
        return idMedicion;
    }

    public int getIdNodo() {
        return idNodo;
    }

    public String getNombreNodo() {
        return nombreNodo;
    }

    public double getValor() {
        return valor;
    }

    public String getFechaHora() {
        return fechaHora;
    }

    public double getLatitud() {
        return latitud;
    }

    public double getLongitud() {
        return longitud;
    }

    public String getContaminante() {
        return contaminante;
    }

    public String getUnidad() {
        return unidad;
    }

    public String getCategoria() {
        return categoria;
    }

    public String getColor() {
        return color;
    }
}
