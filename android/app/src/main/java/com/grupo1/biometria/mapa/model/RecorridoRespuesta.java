package com.grupo1.biometria.mapa.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * --------------------
 * CD: RecorridoRespuesta = ( ok: B, mensaje: Text, dias: [Text], desde: Text?,
 *                            hasta: Text?, distancia_total_m: R,
 *                            tramos: [TramoRecorrido], mediciones: [PuntoRecorrido] )
 * CC: Respuesta del endpoint /api/recorridos.
 * GR: Inmutable con copias defensivas.
 * --------------------
 */
public final class RecorridoRespuesta implements Serializable {
    private static final long serialVersionUID = 1L;

    private final boolean ok;
    private final String mensaje;
    private final List<String> dias;
    private final String desde;
    private final String hasta;
    private final double distanciaTotalM;
    private final List<TramoRecorrido> tramos;
    private final List<PuntoRecorrido> mediciones;

    /** -------------------- datos API --> RecorridoRespuesta -------------------- */
    public RecorridoRespuesta(boolean ok, String mensaje, List<String> dias, String desde, String hasta,
                              double distanciaTotalM, List<TramoRecorrido> tramos, List<PuntoRecorrido> mediciones) {
        this.ok = ok;
        this.mensaje = mensaje == null ? "" : mensaje;
        this.dias = dias == null ? new ArrayList<String>() : new ArrayList<>(dias);
        this.desde = desde;
        this.hasta = hasta;
        this.distanciaTotalM = distanciaTotalM;
        this.tramos = tramos == null ? new ArrayList<TramoRecorrido>() : new ArrayList<>(tramos);
        this.mediciones = mediciones == null ? new ArrayList<PuntoRecorrido>() : new ArrayList<>(mediciones);
    }

    public boolean isOk() {
        return ok;
    }

    public String getMensaje() {
        return mensaje;
    }

    public List<String> getDias() {
        return new ArrayList<>(dias);
    }

    public String getDesde() {
        return desde;
    }

    public String getHasta() {
        return hasta;
    }

    public double getDistanciaTotalM() {
        return distanciaTotalM;
    }

    public List<TramoRecorrido> getTramos() {
        return new ArrayList<>(tramos);
    }

    public List<PuntoRecorrido> getMediciones() {
        return new ArrayList<>(mediciones);
    }
}
