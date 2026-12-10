package com.grupo1.biometria.data;

/**
 * --------------------
 * CD: Conversacion = ( id, asunto, estado, id_usuario, id_creador, alcance,
 *                      creado_en, actualizado_en, autor_nombre, ultimo_extracto )
 * CC: H31. Coincide con `GET /api/comunicaciones` de `ApiComunicaciones`
 *     (tablas COMUNICACION_HILO / COMUNICACION_MENSAJE, diseño de develop).
 * GR: Inmutable; la UI solo la lee.
 * --------------------
 */
public final class Conversacion {

    private final int id;
    private final String asunto;
    private final String estado;
    private final int idUsuario;
    private final int idCreador;
    private final String alcance;
    private final String creadoEn;
    private final String actualizadoEn;
    private final String autorNombre;
    private final String ultimoExtracto;

    /** -------------------- datos API --> Conversacion -------------------- */
    public Conversacion(int id, String asunto, String estado, int idUsuario, int idCreador,
                        String alcance, String creadoEn, String actualizadoEn,
                        String autorNombre, String ultimoExtracto) {
        this.id = id;
        this.asunto = asunto;
        this.estado = estado;
        this.idUsuario = idUsuario;
        this.idCreador = idCreador;
        this.alcance = alcance;
        this.creadoEn = creadoEn;
        this.actualizadoEn = actualizadoEn;
        this.autorNombre = autorNombre;
        this.ultimoExtracto = ultimoExtracto;
    }

    public int getId() {
        return id;
    }

    public String getAsunto() {
        return asunto;
    }

    public String getEstado() {
        return estado;
    }

    public int getIdUsuario() {
        return idUsuario;
    }

    public int getIdCreador() {
        return idCreador;
    }

    public String getAlcance() {
        return alcance;
    }

    public String getCreadoEn() {
        return creadoEn;
    }

    public String getActualizadoEn() {
        return actualizadoEn;
    }

    public String getAutorNombre() {
        return autorNombre;
    }

    public String getUltimoExtracto() {
        return ultimoExtracto;
    }

    public boolean estaCerrada() {
        return !"abierto".equalsIgnoreCase(estado);
    }
}
