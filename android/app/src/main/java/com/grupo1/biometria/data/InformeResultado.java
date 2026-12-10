package com.grupo1.biometria.data;

import java.util.List;

/**
 * --------------------
 * InformeResultado
 * --------------------
 * Resumen + listado de mediciones de un informe por zona y fecha.
 */
public final class InformeResultado {
    public final boolean ok;
    public final String mensaje;
    public final int total;
    public final Double valorMedio;
    public final Double valorMin;
    public final Double valorMax;
    public final List<MedicionInforme> mediciones;

    public InformeResultado(boolean ok, String mensaje, int total, Double valorMedio,
                           Double valorMin, Double valorMax, List<MedicionInforme> mediciones) {
        this.ok = ok;
        this.mensaje = mensaje;
        this.total = total;
        this.valorMedio = valorMedio;
        this.valorMin = valorMin;
        this.valorMax = valorMax;
        this.mediciones = mediciones;
    }
}
