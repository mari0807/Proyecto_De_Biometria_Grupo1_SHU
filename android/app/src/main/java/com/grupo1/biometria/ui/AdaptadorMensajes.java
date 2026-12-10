package com.grupo1.biometria.ui;

import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.grupo1.biometria.R;
import com.grupo1.biometria.data.Mensaje;

import java.util.ArrayList;
import java.util.List;

/**
 * Mensajes del chat (H31): los propios a la derecha con burbuja azul, los de
 * la otra parte a la izquierda con burbuja blanca.
 */
public final class AdaptadorMensajes extends RecyclerView.Adapter<AdaptadorMensajes.Fila> {

    private final List<Mensaje> mensajes = new ArrayList<>();
    private final int idUsuarioActual;

    public AdaptadorMensajes(int idUsuarioActual) {
        this.idUsuarioActual = idUsuarioActual;
    }

    /** -------------------- lista: [ Mensaje ] --> () -------------------- */
    public void setMensajes(List<Mensaje> lista) {
        mensajes.clear();
        if (lista != null) {
            mensajes.addAll(lista);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Fila onCreateViewHolder(@NonNull ViewGroup padre, int tipo) {
        View vista = LayoutInflater.from(padre.getContext())
                .inflate(R.layout.fila_mensaje, padre, false);
        return new Fila(vista);
    }

    @Override
    public void onBindViewHolder(@NonNull Fila fila, int posicion) {
        Mensaje mensaje = mensajes.get(posicion);
        boolean propio = mensaje.getIdAutor() == idUsuarioActual;

        fila.fila.setGravity(propio ? Gravity.END : Gravity.START);
        fila.texto.setText(mensaje.getCuerpo());
        fila.texto.setBackgroundResource(propio
                ? R.drawable.bg_burbuja_propia
                : R.drawable.bg_burbuja_otra);
    }

    @Override
    public int getItemCount() {
        return mensajes.size();
    }

    static final class Fila extends RecyclerView.ViewHolder {
        final LinearLayout fila;
        final TextView texto;

        Fila(View vista) {
            super(vista);
            fila = vista.findViewById(R.id.mensaje_fila);
            texto = vista.findViewById(R.id.mensaje_texto);
        }
    }
}
