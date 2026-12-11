package com.grupo1.biometria.data;

/**
 * Nodo del panel de administración (GET /api/nodos).
 */
public final class NodoAdmin {
    public final int idNodo;
    public final String uuid;
    public final int major;
    public final String nombre;
    public final int idContaminante;
    public final Integer idUsuario;
    public final String portador;
    public final boolean activo;
    public final String estadoBd;
    public final String ubicacion;

    public NodoAdmin(int idNodo, String uuid, int major, String nombre, int idContaminante,
                     Integer idUsuario, String portador, boolean activo, String estadoBd,
                     String ubicacion) {
        this.idNodo = idNodo;
        this.uuid = uuid == null ? "" : uuid;
        this.major = major;
        this.nombre = nombre == null ? "" : nombre;
        this.idContaminante = idContaminante;
        this.idUsuario = idUsuario;
        this.portador = portador == null ? "" : portador;
        this.activo = activo;
        this.estadoBd = estadoBd == null ? "" : estadoBd;
        this.ubicacion = ubicacion == null ? "" : ubicacion;
    }
}
