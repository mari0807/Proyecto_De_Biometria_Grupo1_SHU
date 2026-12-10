package com.grupo1.biometria.data;

/**
 * --------------------
 * CD: Conversacion = ( id, id_usuario, email, asunto, estado,
 *                      fecha_inicio, fecha_cierre, ultimo_mensaje, ultima_fecha )
 * CC: H31. Coincide con `GET /api/comunicaciones`.
 * GR: Inmutable; la UI solo la lee.
 * --------------------
 */
public final class Conversacion {

    private final int id;
    private final int idUsuario;
    private final String email;
    private final String asunto;
    private final String estado;
    private final String fechaInicio;
    private final String fechaCierre;
    private final String ultimoMensaje;
    private final String ultimaFecha;

    /** -------------------- datos API --> Conversacion -------------------- */
    public Conversacion(int id, int idUsuario, String email, String asunto, String estado,
                        String fechaInicio, String fechaCierre,
                        String ultimoMensaje, String ultimaFecha) {
        this.id = id;
        this.idUsuario = idUsuario;
        this.email = email;
        this.asunto = asunto;
        this.estado = estado;
        this.fechaInicio = fechaInicio;
        this.fechaCierre = fechaCierre;
        this.ultimoMensaje = ultimoMensaje;
        this.ultimaFecha = ultimaFecha;
    }

    public int getId() {
        return id;
    }

    public int getIdUsuario() {
        return idUsuario;
    }

    public String getEmail() {
        return email;
    }

    public String getAsunto() {
        return asunto;
    }

    public String getEstado() {
        return estado;
    }

    public String getFechaInicio() {
        return fechaInicio;
    }

    public String getFechaCierre() {
        return fechaCierre;
    }

    public String getUltimoMensaje() {
        return ultimoMensaje;
    }

    public String getUltimaFecha() {
        return ultimaFecha;
    }

    public boolean estaCerrada() {
        return "cerrada".equalsIgnoreCase(estado);
    }
}
