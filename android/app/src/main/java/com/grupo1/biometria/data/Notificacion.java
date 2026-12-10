package com.grupo1.biometria.data;

/**
 * --------------------
 * CD: Notificacion = ( id: N, tipo: Text, titulo: Text, mensaje: Text,
 *                      id_referencia: N?, leida: B, fecha: Text )
 * CC: H30. Coincide con `GET /api/notificaciones` (NotificacionRepositorio).
 * GR: Inmutable; la UI solo la lee.
 * --------------------
 */
public final class Notificacion {

    private final int id;
    private final String tipo;
    private final String titulo;
    private final String mensaje;
    private final int idReferencia;
    private final boolean leida;
    private final String fechaCreacion;

    /** -------------------- datos API --> Notificacion -------------------- */
    public Notificacion(int id, String tipo, String titulo, String mensaje,
                        int idReferencia, boolean leida, String fechaCreacion) {
        this.id = id;
        this.tipo = tipo;
        this.titulo = titulo;
        this.mensaje = mensaje;
        this.idReferencia = idReferencia;
        this.leida = leida;
        this.fechaCreacion = fechaCreacion;
    }

    public int getId() {
        return id;
    }

    public String getTipo() {
        return tipo;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getMensaje() {
        return mensaje;
    }

    public int getIdReferencia() {
        return idReferencia;
    }

    public boolean isLeida() {
        return leida;
    }

    public String getFechaCreacion() {
        return fechaCreacion;
    }
}
