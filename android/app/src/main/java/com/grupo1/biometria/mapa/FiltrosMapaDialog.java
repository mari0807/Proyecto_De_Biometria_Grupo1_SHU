package com.grupo1.biometria.mapa;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Spinner;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;

import com.grupo1.biometria.R;

/**
 * --------------------
 * CD: FiltrosMapaDialog = ( FiltrosMapa x Capas --> OnFiltrosAplicados )
 * CC: Panel H32 equivalente a `#mapa-filtros` de `user.html`; el filtrado de
 *     datos viaja a `GET /api/mapa` y los switches son solo visibilidad local.
 * GR: Interacción en hilo principal; sin estado global ni red en el fragmento.
 * --------------------
 */
public final class FiltrosMapaDialog extends BottomSheetDialogFragment {
    public interface OnFiltrosAplicados {
        void onAplicar(FiltrosMapa filtros, FiltrosMapa.Capas capas);
    }

    private static final String CLAVE_CONTAMINANTE = "contaminante";
    private static final String CLAVE_ORIGEN = "origen";
    private static final String CLAVE_CATEGORIA = "categoria";
    private static final String CLAVE_ANTIGUEDAD = "antiguedad";
    private static final String CLAVE_CALOR = "calor";
    private static final String CLAVE_MARCADORES = "marcadores";
    private static final String CLAVE_ESTACIONES = "estaciones";

    private OnFiltrosAplicados listener;

    /** -------------------- listener: OnFiltrosAplicados --> () -------------------- */
    public void setOnFiltrosAplicados(OnFiltrosAplicados listener) {
        this.listener = listener;
    }

    /** -------------------- filtros: FiltrosMapa, capas: Capas --> FiltrosMapaDialog -------------------- */
    public static FiltrosMapaDialog nuevaInstancia(FiltrosMapa filtros, FiltrosMapa.Capas capas) {
        FiltrosMapaDialog dialogo = new FiltrosMapaDialog();
        Bundle argumentos = new Bundle();
        argumentos.putString(CLAVE_CONTAMINANTE, filtros == null ? "" : filtros.contaminante());
        argumentos.putString(CLAVE_ORIGEN, filtros == null ? "ambos" : filtros.origen());
        argumentos.putString(CLAVE_CATEGORIA, filtros == null ? "" : filtros.categoria());
        argumentos.putString(CLAVE_ANTIGUEDAD, filtros == null ? "todo" : filtros.antiguedad());
        FiltrosMapa.Capas visibles = capas == null ? FiltrosMapa.capasPorDefecto() : capas;
        argumentos.putBoolean(CLAVE_CALOR, visibles.calor);
        argumentos.putBoolean(CLAVE_MARCADORES, visibles.marcadores);
        argumentos.putBoolean(CLAVE_ESTACIONES, visibles.estaciones);
        dialogo.setArguments(argumentos);
        return dialogo;
    }

    /** -------------------- inflater, contenedor, estado --> View -------------------- */
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup contenedor, Bundle estado) {
        View vista = inflater.inflate(R.layout.dialog_filtros_mapa, contenedor, false);
        Bundle argumentos = requireArguments();
        Spinner contaminante = vista.findViewById(R.id.filtros_contaminante);
        Spinner origen = vista.findViewById(R.id.filtros_origen);
        Spinner categoria = vista.findViewById(R.id.filtros_categoria);
        Spinner antiguedad = vista.findViewById(R.id.filtros_antiguedad);
        MaterialSwitch calor = vista.findViewById(R.id.filtros_capa_calor);
        MaterialSwitch marcadores = vista.findViewById(R.id.filtros_capa_marcadores);
        MaterialSwitch estaciones = vista.findViewById(R.id.filtros_capa_estaciones);

        contaminante.setSelection(indiceContaminante(argumentos.getString(CLAVE_CONTAMINANTE, "")));
        origen.setSelection(indiceOrigen(argumentos.getString(CLAVE_ORIGEN, "ambos")));
        categoria.setSelection(indiceCategoria(argumentos.getString(CLAVE_CATEGORIA, "")));
        antiguedad.setSelection(indiceAntiguedad(argumentos.getString(CLAVE_ANTIGUEDAD, "todo")));
        calor.setChecked(argumentos.getBoolean(CLAVE_CALOR, true));
        marcadores.setChecked(argumentos.getBoolean(CLAVE_MARCADORES, true));
        estaciones.setChecked(argumentos.getBoolean(CLAVE_ESTACIONES, true));

        vista.findViewById(R.id.filtros_aplicar).setOnClickListener(v -> {
            notificar(leerFiltros(contaminante, origen, categoria, antiguedad),
                    new FiltrosMapa.Capas(calor.isChecked(), marcadores.isChecked(), estaciones.isChecked()));
            dismiss();
        });
        vista.findViewById(R.id.filtros_limpiar).setOnClickListener(v -> {
            notificar(FiltrosMapa.vacios(), FiltrosMapa.capasPorDefecto());
            dismiss();
        });
        return vista;
    }

    /** -------------------- filtros: FiltrosMapa, capas: Capas --> () -------------------- */
    private void notificar(FiltrosMapa filtros, FiltrosMapa.Capas capas) {
        if (listener != null) listener.onAplicar(filtros, capas);
    }

    /** -------------------- contaminante, origen, categoria, antiguedad: Spinner --> FiltrosMapa -------------------- */
    private static FiltrosMapa leerFiltros(Spinner contaminante, Spinner origen,
                                           Spinner categoria, Spinner antiguedad) {
        int iContaminante = contaminante.getSelectedItemPosition();
        String valorContaminante = iContaminante > 0 && iContaminante <= FiltrosMapa.CONTAMINANTES.size()
                ? FiltrosMapa.CONTAMINANTES.get(iContaminante - 1) : "";
        int iOrigen = origen.getSelectedItemPosition();
        String valorOrigen = iOrigen >= 0 && iOrigen < FiltrosMapa.ORIGENES.size()
                ? FiltrosMapa.ORIGENES.get(iOrigen) : "ambos";
        int iCategoria = categoria.getSelectedItemPosition();
        String valorCategoria = iCategoria > 0 && iCategoria <= FiltrosMapa.CATEGORIAS.size()
                ? FiltrosMapa.CATEGORIAS.get(iCategoria - 1) : "";
        int iAntiguedad = antiguedad.getSelectedItemPosition();
        String valorAntiguedad = iAntiguedad >= 0 && iAntiguedad < FiltrosMapa.ANTIGUEDADES.size()
                ? FiltrosMapa.ANTIGUEDADES.get(iAntiguedad) : "todo";
        return new FiltrosMapa(valorContaminante, valorOrigen, valorCategoria, valorAntiguedad);
    }

    private static int indiceContaminante(String valor) {
        int i = FiltrosMapa.CONTAMINANTES.indexOf(valor);
        return i < 0 ? 0 : i + 1;
    }

    private static int indiceOrigen(String valor) {
        int i = FiltrosMapa.ORIGENES.indexOf(valor);
        return i < 0 ? 0 : i;
    }

    private static int indiceCategoria(String valor) {
        int i = FiltrosMapa.CATEGORIAS.indexOf(valor);
        return i < 0 ? 0 : i + 1;
    }

    private static int indiceAntiguedad(String valor) {
        int i = FiltrosMapa.ANTIGUEDADES.indexOf(valor);
        return i < 0 ? 0 : i;
    }
}
