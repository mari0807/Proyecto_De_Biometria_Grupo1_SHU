package com.grupo1.biometria.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.NodoAdmin;

import java.util.ArrayList;
import java.util.List;

/** Lista de sensores del panel de administración. */
public final class AdaptadorNodosAdmin extends RecyclerView.Adapter<AdaptadorNodosAdmin.Vista> {

    public interface Acciones {
        void editar(NodoAdmin nodo);

        void desactivar(NodoAdmin nodo);
    }

    private final List<NodoAdmin> datos = new ArrayList<>();
    private final Acciones acciones;

    public AdaptadorNodosAdmin(Acciones acciones) {
        this.acciones = acciones;
    }

    public void actualizar(List<NodoAdmin> nodos) {
        datos.clear();
        if (nodos != null) {
            datos.addAll(nodos);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Vista onCreateViewHolder(@NonNull ViewGroup padre, int tipo) {
        View vista = LayoutInflater.from(padre.getContext())
                .inflate(R.layout.fila_nodo_admin, padre, false);
        return new Vista(vista);
    }

    @Override
    public void onBindViewHolder(@NonNull Vista vista, int posicion) {
        NodoAdmin nodo = datos.get(posicion);
        vista.titulo.setText("#" + nodo.idNodo + " · " + nodo.nombre);
        vista.estado.setText(nodo.activo ? nodo.estadoBd : "inactivo");
        vista.detalle.setText("UUID: " + nodo.uuid + " · major " + nodo.major);
        vista.portador.setText(nodo.portador.isEmpty() ? "Sin portador" : nodo.portador);

        vista.editar.setOnClickListener(v -> acciones.editar(nodo));
        vista.desactivar.setVisibility(nodo.activo ? View.VISIBLE : View.GONE);
        vista.desactivar.setOnClickListener(v -> acciones.desactivar(nodo));
    }

    @Override
    public int getItemCount() {
        return datos.size();
    }

    static final class Vista extends RecyclerView.ViewHolder {
        final TextView titulo;
        final TextView estado;
        final TextView detalle;
        final TextView portador;
        final MaterialButton editar;
        final MaterialButton desactivar;

        Vista(View item) {
            super(item);
            titulo = item.findViewById(R.id.nodo_admin_titulo);
            estado = item.findViewById(R.id.nodo_admin_estado);
            detalle = item.findViewById(R.id.nodo_admin_detalle);
            portador = item.findViewById(R.id.nodo_admin_portador);
            editar = item.findViewById(R.id.nodo_admin_editar);
            desactivar = item.findViewById(R.id.nodo_admin_desactivar);
        }
    }
}
