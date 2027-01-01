package com.grupo1.biometria.mapa;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.grupo1.biometria.R;
import com.grupo1.biometria.mapa.model.PuntoMapa;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * --------------------
 * CD: LeyendaView = ( [ PuntoMapa ] --> leyenda: View )
 * CC: Cinco estados de mapa.js:14-20,77-90; colores tomados de la API.
 * GR: Los swatches se guardan por categoría; las actualizaciones llegan en la UI y
 *     la fila de estación oficial solo se muestra si hay oficiales visibles (H32).
 * --------------------
 */
public final class LeyendaView extends LinearLayout {
    private final Map<String, GradientDrawable> muestras = new HashMap<>();
    private LinearLayout filaOficial;
    private OnGuiaClickListener guiaListener;

    /** -------------------- () --> () -------------------- */
    public interface OnGuiaClickListener {
        void onAbrirGuia();
    }

    /** -------------------- listener: OnGuiaClickListener --> () -------------------- */
    public void setOnGuiaClickListener(OnGuiaClickListener listener) {
        this.guiaListener = listener;
    }

    /** -------------------- contexto, atributos --> LeyendaView -------------------- */
    public LeyendaView(Context contexto, AttributeSet atributos) {
        super(contexto, atributos);
        construir();
    }

    /** -------------------- puntos: [ PuntoMapa ] --> () -------------------- */
    public void actualizarColores(List<PuntoMapa> puntos) {
        actualizar(puntos, puntos != null && !puntos.isEmpty());
    }

    /** -------------------- puntos: [ PuntoMapa ], hayOficiales: B --> () -------------------- */
    public void actualizar(List<PuntoMapa> puntos, boolean hayOficiales) {
        Map<String, String> colores = new HashMap<>();
        if (puntos != null) {
            for (PuntoMapa punto : puntos) {
                colores.put(punto.getCategoria(), punto.getColor());
            }
        }
        for (Map.Entry<String, GradientDrawable> entrada : muestras.entrySet()) {
            String color = colores.get(entrada.getKey());
            entrada.getValue().setColor(colorSeguro(
                    color != null ? color : Paleta.fallback(entrada.getKey())));
        }
        if (filaOficial != null) {
            filaOficial.setVisibility(hayOficiales ? View.VISIBLE : View.GONE);
        }
    }

    /** -------------------- () --> () -------------------- */
    private void construir() {
        setOrientation(LinearLayout.VERTICAL);
        int size = dp(10);
        for (String categoria : Paleta.CATEGORIAS) {
            LinearLayout fila = new LinearLayout(getContext());
            fila.setOrientation(LinearLayout.HORIZONTAL);
            fila.setGravity(android.view.Gravity.CENTER_VERTICAL);

            GradientDrawable circulo = new GradientDrawable();
            circulo.setShape(GradientDrawable.OVAL);
            circulo.setColor(colorSeguro(Paleta.fallback(categoria)));
            View muestra = new View(getContext());
            muestra.setBackground(circulo);
            muestra.setLayoutParams(new LinearLayout.LayoutParams(size, size));

            TextView etiqueta = new TextView(getContext());
            etiqueta.setText(Paleta.etiqueta(categoria));
            etiqueta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            etiqueta.setTextColor(getResources().getColor(R.color.ink));
            LinearLayout.LayoutParams parametros = new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            parametros.setMargins(dp(6), 0, 0, 0);
            etiqueta.setLayoutParams(parametros);

            fila.addView(muestra);
            fila.addView(etiqueta);
            addView(fila);
            muestras.put(categoria, circulo);
        }

        LinearLayout filaOficial = new LinearLayout(getContext());
        filaOficial.setOrientation(LinearLayout.HORIZONTAL);
        filaOficial.setGravity(android.view.Gravity.CENTER_VERTICAL);

        GradientDrawable anillo = new GradientDrawable();
        anillo.setShape(GradientDrawable.OVAL);
        anillo.setColor(Color.WHITE);
        anillo.setStroke(dp(2), Color.parseColor("#6C3BBF"));
        View muestraOficial = new View(getContext());
        muestraOficial.setBackground(anillo);
        muestraOficial.setLayoutParams(new LinearLayout.LayoutParams(size, size));

        TextView etiquetaOficial = new TextView(getContext());
        etiquetaOficial.setText(R.string.leyenda_estacion_oficial);
        etiquetaOficial.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        etiquetaOficial.setTextColor(getResources().getColor(R.color.ink));
        LinearLayout.LayoutParams parametrosOficial = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        parametrosOficial.setMargins(dp(6), dp(4), 0, 0);
        etiquetaOficial.setLayoutParams(parametrosOficial);

        filaOficial.addView(muestraOficial);
        filaOficial.addView(etiquetaOficial);
        addView(filaOficial);
        this.filaOficial = filaOficial;

        TextView enlaceGuia = new TextView(getContext());
        enlaceGuia.setText(R.string.guia_leyenda_boton);
        enlaceGuia.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        enlaceGuia.setTextColor(getResources().getColor(R.color.primary));
        enlaceGuia.setPadding(0, dp(6), 0, 0);
        LinearLayout.LayoutParams parametrosGuia = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        enlaceGuia.setLayoutParams(parametrosGuia);
        enlaceGuia.setOnClickListener(v -> {
            if (guiaListener != null) guiaListener.onAbrirGuia();
        });
        addView(enlaceGuia);
    }

    /** -------------------- dp: N --> pixeles: N -------------------- */
    private int dp(int valor) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, valor, getResources().getDisplayMetrics()));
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
