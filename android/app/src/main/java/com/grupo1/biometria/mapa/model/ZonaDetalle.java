package com.grupo1.biometria.mapa.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * --------------------
 * CD: ZonaDetalle = ( id_nodo: N, nombre: Text, estado: Text, contaminante: Text,
 *                     unidad: Text, latitud: R, longitud: R, actual: Medicion | NULL,
 *                     historial: [ Medicion ] )
 * CC: actual puede ser NULL cuando el nodo no tiene mediciones (ApiMapa.php:78-86).
 * GR: Copia defensiva del historial; inmutable tras construirse.
 * --------------------
 */
public final class ZonaDetalle implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int idNodo;
    private final String origen;
    private final int idEstacion;
    private final String fuente;
    private final String nombre;
    private final String estado;
    private final String contaminante;
    private final String unidad;
    private final double latitud;
    private final double longitud;
    private final Medicion actual;
    private final List<Medicion> historial;

    /** -------------------- datos API --> ZonaDetalle -------------------- */
    public ZonaDetalle(int idNodo, String nombre, String estado, String contaminante, String unidad,
                       double latitud, double longitud, Medicion actual, List<Medicion> historial) {
        this(idNodo, "portador", 0, "", nombre, estado, contaminante, unidad,
                latitud, longitud, actual, historial);
    }

    /** Variante H1: estación oficial. */
    public ZonaDetalle(int idNodo, String origen, int idEstacion, String fuente, String nombre,
                       String estado, String contaminante, String unidad,
                       double latitud, double longitud, Medicion actual, List<Medicion> historial) {
        this.idNodo = idNodo;
        this.origen = origen == null ? "portador" : origen;
        this.idEstacion = idEstacion;
        this.fuente = fuente == null ? "" : fuente;
        this.nombre = nombre;
        this.estado = estado;
        this.contaminante = contaminante;
        this.unidad = unidad;
        this.latitud = latitud;
        this.longitud = longitud;
        this.actual = actual;
        this.historial = historial == null ? new ArrayList<Medicion>() : new ArrayList<>(historial);
    }

    public int getIdNodo() {
        return idNodo;
    }

    public String getOrigen() {
        return origen;
    }

    public boolean esOficial() {
        return "oficial".equalsIgnoreCase(origen);
    }

    public int getIdEstacion() {
        return idEstacion;
    }

    public String getFuente() {
        return fuente;
    }

    public String getNombre() {
        return nombre;
    }

    public String getEstado() {
        return estado;
    }

    public String getContaminante() {
        return contaminante;
    }

    public String getUnidad() {
        return unidad;
    }

    public double getLatitud() {
        return latitud;
    }

    public double getLongitud() {
        return longitud;
    }

    public Medicion getActual() {
        return actual;
    }

    public List<Medicion> getHistorial() {
        return new ArrayList<>(historial);
    }
}
