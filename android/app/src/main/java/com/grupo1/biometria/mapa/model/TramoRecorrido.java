package com.grupo1.biometria.mapa.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * --------------------
 * CD: TramoRecorrido = ( id: N, distancia_m: R, puntos: [ PuntoRecorrido ] )
 * CC: Tramo devuelto por GET /api/recorridos.
 * GR: Copia defensiva de la lista; inmutable tras construirse.
 * --------------------
 */
public final class TramoRecorrido implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int id;
    private final double distanciaM;
    private final List<PuntoRecorrido> puntos;

    /** -------------------- datos API --> TramoRecorrido -------------------- */
    public TramoRecorrido(int id, double distanciaM, List<PuntoRecorrido> puntos) {
        this.id = id;
        this.distanciaM = distanciaM;
        this.puntos = puntos == null ? new ArrayList<PuntoRecorrido>() : new ArrayList<>(puntos);
    }

    public int getId() {
        return id;
    }

    public double getDistanciaM() {
        return distanciaM;
    }

    public List<PuntoRecorrido> getPuntos() {
        return new ArrayList<>(puntos);
    }
}
