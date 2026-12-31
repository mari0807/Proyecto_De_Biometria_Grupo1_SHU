package com.grupo1.biometria.mapa;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

import com.grupo1.biometria.R;

import java.util.Map;

/**
 * --------------------
 * CD: GuiaCalidadDialog = ( categoria: Text, modoManual: B --> panel: View )
 * CC: Catálogo local `GuiaCalidad` y manual mínimo de H7; réplica de
 *     `#manual` de `user.html` y `pintarGuiaCalidad` de `mapa.js`.
 * GR: Toda la interacción ocurre en el hilo principal; sin estado global.
 * --------------------
 */
public final class GuiaCalidadDialog extends BottomSheetDialogFragment {
    private static final String CLAVE_CATEGORIA = "categoria";
    private static final String CLAVE_MANUAL = "manual";

    private String categoria = "sin_datos";
    private String perfil = GuiaCalidad.PERFIL_GENERAL;

    /** -------------------- categoria: Text, manual: B --> GuiaCalidadDialog -------------------- */
    public static GuiaCalidadDialog nuevaInstancia(String categoria, boolean manual) {
        GuiaCalidadDialog fragmento = new GuiaCalidadDialog();
        Bundle argumentos = new Bundle();
        argumentos.putString(CLAVE_CATEGORIA, categoria == null ? "sin_datos" : categoria);
        argumentos.putBoolean(CLAVE_MANUAL, manual);
        fragmento.setArguments(argumentos);
        return fragmento;
    }

    /** -------------------- inflater, contenedor, estado --> View -------------------- */
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup contenedor, Bundle estado) {
        View vista = inflater.inflate(R.layout.dialog_guia_calidad, contenedor, false);
        Bundle argumentos = requireArguments();
        categoria = argumentos.getString(CLAVE_CATEGORIA, "sin_datos");

        TextView titulo = vista.findViewById(R.id.guia_titulo);
        LinearLayout bloqueConsejos = vista.findViewById(R.id.guia_bloque_consejos);
        LinearLayout bloqueManual = vista.findViewById(R.id.guia_bloque_manual);
        TextView consejo = vista.findViewById(R.id.guia_consejo);
        TextView categorias = vista.findViewById(R.id.guia_categorias);
        TextView bruto = vista.findViewById(R.id.guia_bruto);
        TextView calibrado = vista.findViewById(R.id.guia_calibrado);
        TextView oficiales = vista.findViewById(R.id.guia_oficiales);
        MaterialButton manualBoton = vista.findViewById(R.id.guia_manual_boton);
        MaterialButton cerrar = vista.findViewById(R.id.guia_cerrar);
        MaterialButton botonGeneral = vista.findViewById(R.id.guia_perfil_general);
        MaterialButton botonNinos = vista.findViewById(R.id.guia_perfil_ninos);
        MaterialButton botonRespiratorio = vista.findViewById(R.id.guia_perfil_respiratorio);

        botonGeneral.setCheckable(true);
        botonNinos.setCheckable(true);
        botonRespiratorio.setCheckable(true);

        Map<String, String> explicacion = GuiaCalidad.explicacion();
        bruto.setText(explicacion.get("bruto"));
        calibrado.setText(explicacion.get("calibrado"));
        oficiales.setText(explicacion.get("oficiales"));

        if (argumentos.getBoolean(CLAVE_MANUAL, false)) {
            titulo.setText(R.string.guia_manual_titulo);
            bloqueConsejos.setVisibility(View.GONE);
            bloqueManual.setVisibility(View.VISIBLE);
            manualBoton.setVisibility(View.GONE);
        } else {
            pintarConsejos(consejo, categorias, botonGeneral, botonNinos, botonRespiratorio);
            View.OnClickListener selector = v -> {
                if (v == botonGeneral) perfil = GuiaCalidad.PERFIL_GENERAL;
                else if (v == botonNinos) perfil = GuiaCalidad.PERFIL_NINOS_MAYORES;
                else perfil = GuiaCalidad.PERFIL_RESPIRATORIO;
                pintarConsejos(consejo, categorias, botonGeneral, botonNinos, botonRespiratorio);
            };
            botonGeneral.setOnClickListener(selector);
            botonNinos.setOnClickListener(selector);
            botonRespiratorio.setOnClickListener(selector);
            manualBoton.setOnClickListener(v -> {
                titulo.setText(R.string.guia_manual_titulo);
                bloqueConsejos.setVisibility(View.GONE);
                bloqueManual.setVisibility(View.VISIBLE);
                manualBoton.setVisibility(View.GONE);
            });
        }
        cerrar.setOnClickListener(v -> dismiss());
        return vista;
    }

    /** -------------------- consejo, categorias, botones --> () -------------------- */
    private void pintarConsejos(TextView consejo, TextView categorias,
                                MaterialButton general, MaterialButton ninos, MaterialButton respiratorio) {
        consejo.setText(GuiaCalidad.consejo(categoria, perfil));
        StringBuilder lista = new StringBuilder();
        String[] claves = {"buena", "moderada", "mala", "muy_mala"};
        String[] descripciones = {
                "Niveles bajos; disfruta del aire libre con normalidad.",
                "Niveles intermedios; reduce el esfuerzo prolongado al aire libre.",
                "Niveles elevados; conviene limitar la actividad física exterior.",
                "Niveles muy elevados; evita permanecer al aire libre."
        };
        for (int i = 0; i < claves.length; i++) {
            lista.append(GuiaCalidad.etiquetaCategoria(claves[i]))
                    .append(": ").append(descripciones[i]).append(" ")
                    .append(GuiaCalidad.consejo(claves[i], perfil)).append("\n\n");
        }
        categorias.setText(lista.toString().trim());
        general.setChecked(GuiaCalidad.PERFIL_GENERAL.equals(perfil));
        ninos.setChecked(GuiaCalidad.PERFIL_NINOS_MAYORES.equals(perfil));
        respiratorio.setChecked(GuiaCalidad.PERFIL_RESPIRATORIO.equals(perfil));
    }
}
