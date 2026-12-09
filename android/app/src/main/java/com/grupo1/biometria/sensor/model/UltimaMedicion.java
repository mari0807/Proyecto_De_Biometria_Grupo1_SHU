package com.grupo1.biometria.sensor.model;

import com.grupo1.biometria.mapa.Paleta;

import java.io.Serializable;

/**
 * --------------------
 * CD: UltimaMedicion = ( valor: R, unidad: Text, contaminante: Text,
 *                        fecha_hora: Text, categoria: Text, color: Text )
 * CC: El color se resuelve con Paleta.color; el resto viene de /api/mi-sensor.
 * GR: Inmutable; segura para leer desde la UI.
 * --------------------
 */
public final class UltimaMedicion implements Serializable {
    private static final long serialVersionUID = 1L;

    private final double valor;
    private final String unidad;
    private final String contaminante;
    private final String fechaHora;
    private final String categoria;
    private final String color;

    /** -------------------- datos API --> UltimaMedicion -------------------- */
    public UltimaMedicion(double valor, String unidad, String contaminante,
                          String fechaHora, String categoria, String colorApi) {
        this.valor = valor;
        this.unidad = unidad == null ? "" : unidad;
        this.contaminante = contaminante == null ? "" : contaminante;
        this.fechaHora = fechaHora == null ? "" : fechaHora;
        this.categoria = categoria == null ? "sin_datos" : categoria;
        this.color = Paleta.color(this.categoria, colorApi);
    }

    public double getValor() {
        return valor;
    }

    public String getUnidad() {
        return unidad;
    }

    public String getContaminante() {
        return contaminante;
    }

    public String getFechaHora() {
        return fechaHora;
    }

    public String getCategoria() {
        return categoria;
    }

    public String getColor() {
        return color;
    }
}
