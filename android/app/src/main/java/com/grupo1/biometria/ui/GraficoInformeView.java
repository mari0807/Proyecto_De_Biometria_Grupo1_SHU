package com.grupo1.biometria.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import com.grupo1.biometria.data.MedicionInforme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Gr?fico simple de evoluci?n de mediciones (l?nea + puntos).
 */
public class GraficoInformeView extends View {

    private final Paint linea = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint punto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint eje = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint texto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<MedicionInforme> datos = new ArrayList<>();

    public GraficoInformeView(Context context) { super(context); init(); }
    public GraficoInformeView(Context context, AttributeSet attrs) { super(context, attrs); init(); }
    public GraficoInformeView(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); init(); }

    private void init() {
        linea.setColor(Color.parseColor("#2F93C8"));
        linea.setStrokeWidth(4f);
        linea.setStyle(Paint.Style.STROKE);
        punto.setStyle(Paint.Style.FILL);
        eje.setColor(Color.parseColor("#D8E5EC"));
        eje.setStrokeWidth(2f);
        texto.setColor(Color.parseColor("#6B7D89"));
        texto.setTextSize(28f);
    }

    public void setDatos(List<MedicionInforme> mediciones) {
        datos.clear();
        if (mediciones != null) datos.addAll(mediciones);
        Collections.sort(datos, Comparator.comparing(m -> m.fechaHora == null ? "" : m.fechaHora));
        invalidate();
    }

    public List<MedicionInforme> getDatos() {
        return new ArrayList<>(datos);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float padL = 80f, padR = 20f, padT = 20f, padB = 45f;
        float iw = w - padL - padR;
        float ih = h - padT - padB;

        if (datos.isEmpty()) {
            canvas.drawText("No hay datos para mostrar.", padL, h / 2f, texto);
            return;
        }

        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (MedicionInforme m : datos) {
            if (m.valor < min) min = m.valor;
            if (m.valor > max) max = m.valor;
        }
        if (min == max) { min -= 1; max += 1; }
        double margen = (max - min) * 0.12;
        min -= margen; max += margen;

        // grid
        for (int i = 0; i <= 4; i++) {
            float y = padT + ih - (ih * i / 4f);
            canvas.drawLine(padL, y, w - padR, y, eje);
            double v = min + ((max - min) * i / 4.0);
            canvas.drawText(String.format(java.util.Locale.getDefault(), "%.1f", v), 8f, y + 8f, texto);
        }

        // line
        for (int i = 0; i < datos.size(); i++) {
            float x = padL + (datos.size() == 1 ? iw / 2f : (iw * i / (datos.size() - 1)));
            float y = (float) (padT + ih - ((datos.get(i).valor - min) / (max - min)) * ih);
            if (i > 0) {
                float px = padL + (iw * (i - 1) / (datos.size() - 1));
                float py = (float) (padT + ih - ((datos.get(i - 1).valor - min) / (max - min)) * ih);
                canvas.drawLine(px, py, x, y, linea);
            }
        }

        // points
        for (int i = 0; i < datos.size(); i++) {
            float x = padL + (datos.size() == 1 ? iw / 2f : (iw * i / (datos.size() - 1)));
            float y = (float) (padT + ih - ((datos.get(i).valor - min) / (max - min)) * ih);
            int c = parseColor(datos.get(i).color);
            punto.setColor(c);
            canvas.drawCircle(x, y, 6f, punto);
        }

        // x labels (first/last)
        Paint t2 = new Paint(texto);
        t2.setTextSize(24f);
        String first = labelFecha(datos.get(0).fechaHora);
        String last = labelFecha(datos.get(datos.size() - 1).fechaHora);
        canvas.drawText(first, padL, h - 8f, t2);
        float lastW = t2.measureText(last);
        canvas.drawText(last, Math.max(padL, w - padR - lastW), h - 8f, t2);
    }

    private String labelFecha(String raw) {
        if (raw == null) return "";
        String s = raw.replace('T', ' ');
        return s.length() >= 16 ? s.substring(0, 16) : s;
    }

    private int parseColor(String hex) {
        try {
            if (hex != null && hex.startsWith("#")) return Color.parseColor(hex);
        } catch (Exception ignored) { }
        return Color.parseColor("#95A5A6");
    }
}
