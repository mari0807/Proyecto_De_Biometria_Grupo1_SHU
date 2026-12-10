package com.grupo1.biometria.ui;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.grupo1.biometria.R;
import com.grupo1.biometria.data.Conversacion;
import com.grupo1.biometria.mapa.Formato;

import java.util.ArrayList;
import java.util.List;

/** Filas de la lista de consultas de soporte (H31). */
public final class AdaptadorConversaciones
        extends RecyclerView.Adapter<AdaptadorConversaciones.Fila> {

    public interface OnConversacionListener {
        void onConversacion(Conversacion conversacion);
    }

    private final List<Conversacion> conversaciones = new ArrayList<>();
    private final OnConversacionListener listener;

    public AdaptadorConversaciones(OnConversacionListener listener) {
        this.listener = listener;
    }

    /** -------------------- lista: [ Conversacion ] --> () -------------------- */
    public void setConversaciones(List<Conversacion> lista) {
        conversaciones.clear();
        if (lista != null) {
            conversaciones.addAll(lista);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Fila onCreateViewHolder(@NonNull ViewGroup padre, int tipo) {
        View vista = LayoutInflater.from(padre.getContext())
                .inflate(R.layout.fila_conversacion, padre, false);
        return new Fila(vista);
    }

    @Override
    public void onBindViewHolder(@NonNull Fila fila, int posicion) {
        Conversacion conversacion = conversaciones.get(posicion);
        fila.asunto.setText(conversacion.getAsunto());
        fila.ultimo.setText(conversacion.getUltimoExtracto());
        fila.fecha.setText(Formato.fecha(conversacion.getActualizadoEn())
                + " · " + conversacion.getAutorNombre());

        boolean cerrada = conversacion.estaCerrada();
        fila.estado.setText(cerrada
                ? fila.itemView.getContext().getString(R.string.soporte_cerrada)
                : fila.itemView.getContext().getString(R.string.soporte_abierta));

        GradientDrawable chip = new GradientDrawable();
        chip.setShape(GradientDrawable.RECTANGLE);
        chip.setCornerRadius(10f * fila.itemView.getResources().getDisplayMetrics().density);
        chip.setColor(fila.itemView.getContext().getColor(
                cerrada ? R.color.muted : R.color.primary));
        fila.estado.setBackground(chip);

        fila.itemView.setOnClickListener(v -> listener.onConversacion(conversacion));
    }

    @Override
    public int getItemCount() {
        return conversaciones.size();
    }

    static final class Fila extends RecyclerView.ViewHolder {
        final TextView asunto;
        final TextView estado;
        final TextView ultimo;
        final TextView fecha;

        Fila(View vista) {
            super(vista);
            asunto = vista.findViewById(R.id.conv_asunto);
            estado = vista.findViewById(R.id.conv_estado);
            ultimo = vista.findViewById(R.id.conv_ultimo);
            fecha = vista.findViewById(R.id.conv_fecha);
        }
    }
}
