package com.grupo1.biometria.data;

/**
 * --------------------
 * CD: Mensaje = ( id, id_autor, autor, email, texto, fecha )
 * CC: H31. Coincide con `GET /api/comunicaciones/{id}`.
 * GR: Inmutable; la UI solo lo lee.
 * --------------------
 */
public final class Mensaje {

    private final int id;
    private final int idAutor;
    private final String autor;
    private final String email;
    private final String texto;
    private final String fecha;

    /** -------------------- datos API --> Mensaje -------------------- */
    public Mensaje(int id, int idAutor, String autor, String email, String texto, String fecha) {
        this.id = id;
        this.idAutor = idAutor;
        this.autor = autor;
        this.email = email;
        this.texto = texto;
        this.fecha = fecha;
    }

    public int getId() {
        return id;
    }

    public int getIdAutor() {
        return idAutor;
    }

    public String getAutor() {
        return autor;
    }

    public String getEmail() {
        return email;
    }

    public String getTexto() {
        return texto;
    }

    public String getFecha() {
        return fecha;
    }
}
