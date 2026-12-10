package com.grupo1.biometria.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.grupo1.biometria.R;
import com.grupo1.biometria.data.Notificacion;
import com.grupo1.biometria.mapa.Formato;

import java.util.ArrayList;
import java.util.List;

/**
 * Filas de la pantalla «Avisos» (H30). Las no leídas llevan punto azul y el
 * título en negrita; al pulsar una fila se marca como leída.
 */
public final class AdaptadorNotificaciones
        extends RecyclerView.Adapter<AdaptadorNotificaciones.Fila> {

    /** Fila pulsada. */
    public interface OnNotificacionListener {
        void onNotificacion(Notificacion notificacion);
    }

    private final List<Notificacion> notificaciones = new ArrayList<>();
    private final OnNotificacionListener listener;

    /** -------------------- listener --> AdaptadorNotificaciones -------------------- */
    public AdaptadorNotificaciones(OnNotificacionListener listener) {
        this.listener = listener;
    }

    /** -------------------- lista: [ Notificacion ] --> () -------------------- */
    public void setNotificaciones(List<Notificacion> lista) {
        notificaciones.clear();
        if (lista != null) {
            notificaciones.addAll(lista);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Fila onCreateViewHolder(@NonNull ViewGroup padre, int tipo) {
        View vista = LayoutInflater.from(padre.getContext())
                .inflate(R.layout.fila_notificacion, padre, false);
        return new Fila(vista);
    }

    @Override
    public void onBindViewHolder(@NonNull Fila fila, int posicion) {
        Notificacion notificacion = notificaciones.get(posicion);
        fila.titulo.setText(notificacion.getTitulo());
        fila.mensaje.setText(notificacion.getMensaje());
        fila.fecha.setText(Formato.fecha(notificacion.getFechaCreacion())
                + " · " + notificacion.getTipo());
        fila.punto.setVisibility(notificacion.isLeida() ? View.INVISIBLE : View.VISIBLE);
        fila.titulo.setAlpha(notificacion.isLeida() ? 0.7f : 1f);
        fila.itemView.setOnClickListener(v -> listener.onNotificacion(notificacion));
    }

    @Override
    public int getItemCount() {
        return notificaciones.size();
    }

    /** Fila del listado. */
    static final class Fila extends RecyclerView.ViewHolder {
        final View punto;
        final TextView titulo;
        final TextView mensaje;
        final TextView fecha;

        Fila(View vista) {
            super(vista);
            punto = vista.findViewById(R.id.notif_punto);
            titulo = vista.findViewById(R.id.notif_titulo);
            mensaje = vista.findViewById(R.id.notif_mensaje);
            fecha = vista.findViewById(R.id.notif_fecha);
        }
    }
}
