package com.grupo1.biometria.mapa;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import com.grupo1.biometria.mapa.model.Medicion;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * --------------------
 * CD: GraficaEvolucionView = ( [ Medicion ] --> grafica: View )
 * CC: Evolución reciente con ejes: valores en Y, fechas en X y unidad.
 * GR: Copia defensiva del historial; onDraw solo se ejecuta en el hilo de la UI.
 * --------------------
 */
public final class GraficaEvolucionView extends View {
    private final Paint area = new Paint();
    private final Paint linea = new Paint();
    private final Paint etiquetas = new Paint();
    private final Paint rejilla = new Paint();
    private final float margen;
    private final float densidad;

    private List<Medicion> historial = new ArrayList<>();
    private String unidad = "";

    /** -------------------- contexto, atributos --> GraficaEvolucionView -------------------- */
    public GraficaEvolucionView(Context contexto, AttributeSet atributos) {
        super(contexto, atributos);
        densidad = contexto.getResources().getDisplayMetrics().density;
        margen = 8f * densidad;

        area.setAntiAlias(true);
        area.setStyle(Paint.Style.FILL);
        area.setColor(Color.parseColor("#EAF4F8"));

        linea.setAntiAlias(true);
        linea.setStyle(Paint.Style.STROKE);
        linea.setStrokeWidth(3f * densidad);
        linea.setColor(Color.parseColor("#198DB1"));

        etiquetas.setAntiAlias(true);
        etiquetas.setColor(Color.GRAY);
        etiquetas.setTextSize(10f * densidad);

        rejilla.setAntiAlias(true);
        rejilla.setStyle(Paint.Style.STROKE);
        rejilla.setStrokeWidth(1f * densidad);
        rejilla.setColor(Color.parseColor("#E5EDF0"));
    }

    /** -------------------- historial: [ Medicion ] --> () -------------------- */
    public void setHistorial(List<Medicion> historial) {
        this.historial = historial == null ? new ArrayList<>() : new ArrayList<>(historial);
        invalidate();
    }

    /** -------------------- unidad: Text --> () -------------------- */
    public void setUnidad(String unidad) {
        this.unidad = unidad == null ? "" : unidad.trim();
        invalidate();
    }

    /** -------------------- canvas --> () -------------------- */
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (historial.size() < 2) {
            return;
        }

        float ancho = getWidth();
        float alto = getHeight();
        float izquierda = 44f * densidad;
        float derecha = ancho - margen;
        float arriba = margen + etiquetas.getTextSize() + 2f * densidad;
        float abajo = alto - margen * 3f;

        double minimo = Double.MAX_VALUE;
        double maximo = -Double.MAX_VALUE;
        for (Medicion medicion : historial) {
            minimo = Math.min(minimo, medicion.getValor());
            maximo = Math.max(maximo, medicion.getValor());
        }
        double rango = maximo - minimo;
        if (rango < 0.000001) {
            rango = 1;
        }
        double minEje = minimo - rango * 0.1;
        double maxEje = maximo + rango * 0.1;
        double rangoEje = maxEje - minEje;

        // Rejilla y valores del eje Y.
        for (int i = 0; i <= 4; i++) {
            float y = arriba + (abajo - arriba) * i / 4f;
            canvas.drawLine(izquierda, y, derecha, y, rejilla);
            double valor = maxEje - (rangoEje * i / 4.0);
            String etiqueta = etiquetaValor(valor);
            canvas.drawText(
                    etiqueta,
                    Math.max(0f, izquierda - etiquetas.measureText(etiqueta) - 4f * densidad),
                    y + etiquetas.getTextSize() * 0.35f,
                    etiquetas
            );
        }

        Path relleno = new Path();
        Path trazo = new Path();
        for (int i = 0; i < historial.size(); i++) {
            float x = izquierda + (derecha - izquierda) * i / (float) (historial.size() - 1);
            float y = arriba + (float) ((maxEje - historial.get(i).getValor()) / rangoEje) * (abajo - arriba);
            if (i == 0) {
                trazo.moveTo(x, y);
                relleno.moveTo(x, abajo);
                relleno.lineTo(x, y);
            } else {
                trazo.lineTo(x, y);
                relleno.lineTo(x, y);
            }
        }
        relleno.lineTo(derecha, abajo);
        relleno.close();

        canvas.drawPath(relleno, area);
        canvas.drawPath(trazo, linea);

        if (!unidad.isEmpty()) {
            canvas.drawText(
                    unidad,
                    derecha - etiquetas.measureText(unidad),
                    margen + etiquetas.getTextSize(),
                    etiquetas
            );
        }

        canvas.drawText(
                Formato.fechaCorta(historial.get(0).getFechaHora()),
                izquierda,
                alto - margen,
                etiquetas
        );
        String ultima = Formato.fechaCorta(historial.get(historial.size() - 1).getFechaHora());
        canvas.drawText(
                ultima,
                derecha - etiquetas.measureText(ultima),
                alto - margen,
                etiquetas
        );
    }

    private String etiquetaValor(double valor) {
        if (Math.abs(valor) >= 100) {
            return String.format(Locale.getDefault(), "%.0f", valor);
        }
        return String.format(Locale.getDefault(), "%.1f", valor);
    }
}
