package com.grupo1.biometria.mapa;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

import com.grupo1.biometria.R;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.mapa.model.Medicion;
import com.grupo1.biometria.mapa.model.ZonaDetalle;

import java.util.Locale;

/**
 * --------------------
 * CD: DetalleZonaBottomSheet = ( ZonaDetalle --> panel: View )
 * CC: Réplica del panel `#zona-detalle` de `user.html` + `pintarZona` de
 *     `mapa.js`: nombre del nodo, «contaminante · ubicación», calidad actual,
 *     medición principal y evolución reciente. Añade los botones «Compartir» y «Actualizar».
 * GR: La zona viaja por Bundle como Serializable; la gráfica se dibuja en la UI.
 * --------------------
 */
public final class DetalleZonaBottomSheet extends BottomSheetDialogFragment {
    private static final String CLAVE_ZONA = "zona";

    /** Acciones que la pantalla del mapa ofrece al panel. */
    public interface Acciones {
        void refrescarZona(int idNodo);

        void refrescarEstacion(int idEstacion);
    }

    /** -------------------- zona: ZonaDetalle --> DetalleZonaBottomSheet -------------------- */
    public static DetalleZonaBottomSheet nuevaInstancia(ZonaDetalle zona) {
        DetalleZonaBottomSheet fragmento = new DetalleZonaBottomSheet();
        Bundle argumentos = new Bundle();
        argumentos.putSerializable(CLAVE_ZONA, zona);
        fragmento.setArguments(argumentos);
        return fragmento;
    }

    /** -------------------- inflater, contenedor, estado --> View -------------------- */
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup contenedor, Bundle estado) {
        View vista = inflater.inflate(R.layout.fragment_detalle_zona, contenedor, false);
        ZonaDetalle zona = (ZonaDetalle) requireArguments().getSerializable(CLAVE_ZONA);
        if (zona == null) {
            dismiss();
            return vista;
        }

        TextView nombre = vista.findViewById(R.id.detalle_nombre);
        TextView titulo = vista.findViewById(R.id.detalle_contaminante);
        TextView origen = vista.findViewById(R.id.detalle_origen);
        TextView categoria = vista.findViewById(R.id.detalle_categoria);
        TextView estadoNodo = vista.findViewById(R.id.detalle_estado);
        TextView valor = vista.findViewById(R.id.detalle_valor);
        TextView unidad = vista.findViewById(R.id.detalle_unidad);
        TextView fecha = vista.findViewById(R.id.detalle_fecha);
        TextView ubicacion = vista.findViewById(R.id.detalle_ubicacion);
        TextView graficaVacia = vista.findViewById(R.id.detalle_grafica_vacio);
        GraficaEvolucionView grafica = vista.findViewById(R.id.detalle_grafica);
        View tituloGrafica = vista.findViewById(R.id.detalle_grafica_titulo);
        MaterialButton compartir = vista.findViewById(R.id.detalle_compartir);
        MaterialButton actualizar = vista.findViewById(R.id.detalle_actualizar);
        MaterialButton cerrar = vista.findViewById(R.id.detalle_cerrar);
        TextView consejo = vista.findViewById(R.id.detalle_consejo);
        MaterialButton verManual = vista.findViewById(R.id.detalle_ver_manual);
        MaterialButton perfilGeneral = vista.findViewById(R.id.detalle_perfil_general);
        MaterialButton perfilNinos = vista.findViewById(R.id.detalle_perfil_ninos);
        MaterialButton perfilRespiratorio = vista.findViewById(R.id.detalle_perfil_respiratorio);

        String coordenadas = String.format(Locale.US, "%.5f, %.5f",
                zona.getLatitud(), zona.getLongitud());

        nombre.setText(zona.getNombre());
        if (zona.esOficial()) {
            String fuente = zona.getFuente().trim();
            origen.setText(fuente.isEmpty()
                    ? getString(R.string.detalle_origen_oficial)
                    : getString(R.string.detalle_origen_oficial_fuente, fuente));
            origen.setVisibility(View.VISIBLE);
        } else {
            origen.setText(R.string.detalle_origen_portador);
            origen.setVisibility(View.VISIBLE);
        }
        titulo.setText(getString(R.string.detalle_titulo_zona, zona.getContaminante(), coordenadas));
        ubicacion.setText(getString(R.string.detalle_ubicacion, coordenadas));

        // Estado del nodo (activo / inactivo) tal y como lo devuelve la API.
        if (zona.getEstado() == null || zona.getEstado().trim().isEmpty()) {
            estadoNodo.setVisibility(View.GONE);
        } else {
            estadoNodo.setVisibility(View.VISIBLE);
            estadoNodo.setText(getString(R.string.detalle_estado, zona.getEstado()));
        }

        Medicion actual = zona.getActual();
        String categoriaTexto = actual == null ? "sin_datos" : actual.getCategoria();
        categoria.setText(Paleta.etiqueta(categoriaTexto));
        GradientDrawable chip = new GradientDrawable();
        chip.setShape(GradientDrawable.RECTANGLE);
        chip.setCornerRadius(12f * getResources().getDisplayMetrics().density);
        chip.setColor(colorSeguro(actual == null ? Paleta.SIN_DATOS : actual.getColor()));
        categoria.setBackground(chip);

        if (actual == null) {
            valor.setText("—");
            unidad.setVisibility(View.GONE);
            fecha.setText(R.string.detalle_sin_mediciones);
        } else {
            unidad.setVisibility(View.VISIBLE);
            valor.setText(Formato.valor(actual.getValor()));
            unidad.setText(zona.getUnidad());
            fecha.setText(getString(R.string.detalle_medicion, Formato.fecha(actual.getFechaHora())));
        }

        grafica.setUnidad(zona.getUnidad());
        grafica.setHistorial(zona.getHistorial());
        boolean hayGrafica = zona.getHistorial().size() >= 2;
        grafica.setVisibility(hayGrafica ? View.VISIBLE : View.GONE);
        tituloGrafica.setVisibility(hayGrafica ? View.VISIBLE : View.GONE);
        graficaVacia.setVisibility(hayGrafica ? View.GONE : View.VISIBLE);

        perfilGeneral.setCheckable(true);
        perfilNinos.setCheckable(true);
        perfilRespiratorio.setCheckable(true);
        final String[] perfil = {GuiaCalidad.PERFIL_GENERAL};
        ajustarConsejo(consejo, categoriaTexto, perfil[0], perfilGeneral, perfilNinos, perfilRespiratorio);
        View.OnClickListener selectorPerfil = v -> {
            if (v == perfilGeneral) perfil[0] = GuiaCalidad.PERFIL_GENERAL;
            else if (v == perfilNinos) perfil[0] = GuiaCalidad.PERFIL_NINOS_MAYORES;
            else perfil[0] = GuiaCalidad.PERFIL_RESPIRATORIO;
            ajustarConsejo(consejo, categoriaTexto, perfil[0], perfilGeneral, perfilNinos, perfilRespiratorio);
        };
        perfilGeneral.setOnClickListener(selectorPerfil);
        perfilNinos.setOnClickListener(selectorPerfil);
        perfilRespiratorio.setOnClickListener(selectorPerfil);
        verManual.setOnClickListener(v ->
                GuiaCalidadDialog.nuevaInstancia(categoriaTexto, true)
                        .show(requireActivity().getSupportFragmentManager(), "guia_calidad"));

        compartir.setOnClickListener(v -> {
            String enlace = CompartirZona.enlace(UrlServidor.url(requireContext()), zona);
            if (enlace.isEmpty()) return;
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TEXT, enlace);
            startActivity(Intent.createChooser(intent, getString(R.string.detalle_compartir_titulo)));
        });
        actualizar.setOnClickListener(v -> {
            if (getActivity() instanceof Acciones) {
                Acciones acciones = (Acciones) getActivity();
                if (zona.esOficial()) {
                    acciones.refrescarEstacion(zona.getIdEstacion());
                } else {
                    acciones.refrescarZona(zona.getIdNodo());
                }
            }
        });
        cerrar.setOnClickListener(v -> dismiss());

        return vista;
    }

    /** -------------------- consejo, categoria, perfil, botones --> () -------------------- */
    private static void ajustarConsejo(TextView consejo, String categoria, String perfil,
                                       MaterialButton general, MaterialButton ninos, MaterialButton respiratorio) {
        consejo.setText(GuiaCalidad.consejo(categoria, perfil));
        general.setChecked(GuiaCalidad.PERFIL_GENERAL.equals(perfil));
        ninos.setChecked(GuiaCalidad.PERFIL_NINOS_MAYORES.equals(perfil));
        respiratorio.setChecked(GuiaCalidad.PERFIL_RESPIRATORIO.equals(perfil));
    }

    /** -------------------- color: Text --> colorSeguro: N -------------------- */
    private static int colorSeguro(String color) {
        try {
            return Color.parseColor(color);
        } catch (IllegalArgumentException e) {
            return Color.GRAY;
        }
    }
}
