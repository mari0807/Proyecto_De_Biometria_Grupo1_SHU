package com.grupo1.biometria.data;

/**
 * --------------------
 * CD: Mensaje = ( id, id_autor, autor_nombre, autor_rol, cuerpo, creado_en )
 * CC: H31. Coincide con `GET /api/comunicaciones/{id}` (COMUNICACION_MENSAJE).
 * GR: Inmutable; la UI solo lo lee.
 * --------------------
 */
public final class Mensaje {

    private final int id;
    private final int idAutor;
    private final String autorNombre;
    private final String autorRol;
    private final String cuerpo;
    private final String creadoEn;

    /** -------------------- datos API --> Mensaje -------------------- */
    public Mensaje(int id, int idAutor, String autorNombre, String autorRol,
                   String cuerpo, String creadoEn) {
        this.id = id;
        this.idAutor = idAutor;
        this.autorNombre = autorNombre;
        this.autorRol = autorRol;
        this.cuerpo = cuerpo;
        this.creadoEn = creadoEn;
    }

    public int getId() {
        return id;
    }

    public int getIdAutor() {
        return idAutor;
    }

    public String getAutorNombre() {
        return autorNombre;
    }

    public String getAutorRol() {
        return autorRol;
    }

    public String getCuerpo() {
        return cuerpo;
    }

    public String getCreadoEn() {
        return creadoEn;
    }
}
