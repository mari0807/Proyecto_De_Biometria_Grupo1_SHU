package com.grupo1.biometria.ui;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Point;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.ClienteInformes;
import com.grupo1.biometria.data.InformeResultado;
import com.grupo1.biometria.data.MedicionInforme;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.mapa.Escala;
import com.grupo1.biometria.util.Rol;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * --------------------
 * InformesActivity
 * --------------------
 * Pantalla admin para consultar historial de mediciones por zona y fechas.
 * Consume GET /api/informes (mismo contrato que la web).
 */
public class InformesActivity extends AppCompatActivity {

    private MapView mapa;
    private TextView coords;
    private SeekBar radioSeek;
    private TextView radioValor;
    private EditText campoDesde;
    private EditText campoHasta;
    private TextView estado;
    private TextView resumen;
    private LinearLayout contaminanteWrap;
    private Spinner selectorContaminante;
    private TextView tituloGrafico;
    private GraficoInformeView grafico;
    private TextView tituloLista;
    private LinearLayout lista;
    private MaterialButton btnGenerar;

    private ClienteInformes cliente;
    private SeleccionOverlay seleccionOverlay;
    private List<MedicionInforme> medicionesTodas = new ArrayList<>();
    private InformeResultado ultimoInforme;
    private boolean actualizandoContaminante;

    private double puntoLat = 38.9667;
    private double puntoLon = -0.1833;
    private double radioKm = 2.0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configurarOsmdroid();

        AuthRepository repositorio = AuthRepositoryProvider.obtener(this);
        if (!repositorio.haySesion() || !Rol.esAdmin(repositorio.usuario())) {
            irAlLogin();
            return;
        }

        setContentView(R.layout.activity_informes);

        mapa = findViewById(R.id.informe_mapa);
        coords = findViewById(R.id.informe_coords);
        radioSeek = findViewById(R.id.informe_radio_seek);
        radioValor = findViewById(R.id.informe_radio_valor);
        campoDesde = findViewById(R.id.informe_desde);
        campoHasta = findViewById(R.id.informe_hasta);
        estado = findViewById(R.id.informe_estado);
        resumen = findViewById(R.id.informe_resumen);
        contaminanteWrap = findViewById(R.id.informe_contaminante_wrap);
        selectorContaminante = findViewById(R.id.informe_contaminante);
        tituloGrafico = findViewById(R.id.informe_titulo_grafico);
        grafico = findViewById(R.id.informe_grafico);
        tituloLista = findViewById(R.id.informe_titulo_lista);
        lista = findViewById(R.id.informe_lista);
        selectorContaminante.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!actualizandoContaminante) {
                    renderInforme();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        btnGenerar = findViewById(R.id.btn_generar_informe);

        // Configurar mapa osmdroid
        mapa.setTileSource(TileSourceFactory.DEFAULT_TILE_SOURCE);
        mapa.setMultiTouchControls(true);
        mapa.setMinZoomLevel(3.0);
        mapa.setMaxZoomLevel(19.0);
        mapa.getController().setZoom(13);
        mapa.getController().setCenter(new GeoPoint(puntoLat, puntoLon));

        seleccionOverlay = new SeleccionOverlay(this);
        mapa.getOverlays().add(seleccionOverlay);
        actualizarZonaMapa();

        // SeekBar radio (0.1 a 50 km)
        if (radioSeek != null) {
            radioSeek.setMax(198);
            radioSeek.setProgress(18); // aprox 2.0 km
            radioSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    radioKm = Math.min(50.0, Math.max(0.1, 0.1 + (progress / 198.0) * 49.9));
                    if (radioValor != null) {
                        radioValor.setText(String.format(Locale.getDefault(), "%.1f km", radioKm));
                    }
                    actualizarZonaMapa();
                }

                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
        }

        // por defecto: últimos 30 días
        campoHasta.setText(hoy());
        campoDesde.setText(haceDias(30));

        btnGenerar.setOnClickListener(v -> generar());

        cliente = new ClienteInformes(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });
    }

    private void configurarOsmdroid() {
        Configuration.getInstance().load(this, getPreferences(MODE_PRIVATE));
    }

    public void seleccionarPunto(double lat, double lon) {
        puntoLat = lat;
        puntoLon = lon;
        actualizarZonaMapa();
    }

    private void actualizarZonaMapa() {
        if (seleccionOverlay != null && mapa != null) {
            GeoPoint centro = new GeoPoint(puntoLat, puntoLon);
            seleccionOverlay.setCentro(centro, radioKm);
            mapa.invalidate();
        }
        if (coords != null) {
            coords.setText(String.format(Locale.US, "Centro: %.5f, %.5f | Radio: %.1f km", puntoLat, puntoLon, radioKm));
        }
    }

    private void generar() {
        String desde = texto(campoDesde);
        String hasta = texto(campoHasta);

        if (radioKm < 0.1 || radioKm > 50) {
            mostrarEstado("El radio debe estar entre 0,1 y 50 km.");
            return;
        }

        btnGenerar.setEnabled(false);
        mostrarEstado("Generando informe...");
        ultimoInforme = null;
        medicionesTodas = new ArrayList<>();
        contaminanteWrap.setVisibility(View.GONE);
        resumen.setVisibility(View.GONE);
        tituloGrafico.setVisibility(View.GONE);
        grafico.setVisibility(View.GONE);
        tituloLista.setVisibility(View.GONE);
        lista.setVisibility(View.GONE);

        cliente.obtenerInforme(puntoLat, puntoLon, radioKm, desde, hasta, new ClienteInformes.Callback() {
            @Override
            public void onExito(InformeResultado r) {
                btnGenerar.setEnabled(true);
                if (!r.ok) {
                    mostrarEstado(r.mensaje == null || r.mensaje.isEmpty() ? "No se ha podido generar el informe." : r.mensaje);
                    lista.removeAllViews();
                    return;
                }
                mostrarEstado(r.mensaje);
                ultimoInforme = r;
                medicionesTodas = r.mediciones == null
                        ? new ArrayList<>()
                        : new ArrayList<>(r.mediciones);
                poblarContaminantes();
                renderInforme();
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                btnGenerar.setEnabled(true);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irAlLogin();
                    return;
                }
                mostrarEstado(mensaje);
            }
        });
    }

    private void poblarContaminantes() {
        Set<String> nombres = new LinkedHashSet<>();
        for (MedicionInforme m : medicionesTodas) {
            if (m != null && m.contaminante != null && !m.contaminante.trim().isEmpty()) {
                nombres.add(m.contaminante.trim());
            }
        }
        String anterior = selectorContaminante.getSelectedItem() == null
                ? ""
                : String.valueOf(selectorContaminante.getSelectedItem());
        actualizandoContaminante = true;
        ArrayAdapter<String> adaptador = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                new ArrayList<>(nombres)
        );
        adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        selectorContaminante.setAdapter(adaptador);
        int indice = 0;
        if (nombres.contains(anterior)) {
            indice = new ArrayList<>(nombres).indexOf(anterior);
        }
        selectorContaminante.setSelection(indice);
        actualizandoContaminante = false;
        contaminanteWrap.setVisibility(nombres.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void renderInforme() {
        if (ultimoInforme == null) {
            return;
        }
        String contaminante = selectorContaminante.getSelectedItem() == null
                ? ""
                : String.valueOf(selectorContaminante.getSelectedItem());
        List<MedicionInforme> filtradas = new ArrayList<>();
        for (MedicionInforme m : medicionesTodas) {
            if (m != null && contaminante.equals(m.contaminante)) {
                filtradas.add(m);
            }
        }

        double suma = 0.0;
        double minimo = Double.MAX_VALUE;
        double maximo = -Double.MAX_VALUE;
        for (MedicionInforme m : filtradas) {
            suma += m.valor;
            minimo = Math.min(minimo, m.valor);
            maximo = Math.max(maximo, m.valor);
        }
        Double medio = filtradas.isEmpty() ? null : suma / filtradas.size();
        Double min = filtradas.isEmpty() ? null : minimo;
        Double max = filtradas.isEmpty() ? null : maximo;
        InformeResultado resultado = new InformeResultado(
                true,
                ultimoInforme.mensaje,
                filtradas.size(),
                medio,
                min,
                max,
                filtradas
        );
        mostrarResumen(resultado);
        mostrarGrafico(filtradas, contaminante);
        mostrarLista(filtradas);
    }

    private void mostrarResumen(InformeResultado r) {
        String medio = r.valorMedio == null ? "-" : String.format(Locale.getDefault(), "%.2f", r.valorMedio);
        String min = r.valorMin == null ? "-" : String.format(Locale.getDefault(), "%.2f", r.valorMin);
        String max = r.valorMax == null ? "-" : String.format(Locale.getDefault(), "%.2f", r.valorMax);
        String unidad = r.mediciones == null || r.mediciones.isEmpty()
                ? ""
                : String.valueOf(r.mediciones.get(0).unidad == null ? "" : r.mediciones.get(0).unidad);
        String texto = getString(R.string.informes_resumen_fmt, r.total, medio, min, max);
        if (!unidad.trim().isEmpty()) {
            texto = texto + " · " + unidad;
        }
        resumen.setText(texto);
        resumen.setVisibility(View.VISIBLE);
    }

    private void mostrarGrafico(List<MedicionInforme> mediciones, String contaminante) {
        if (mediciones == null || mediciones.isEmpty()) {
            tituloGrafico.setVisibility(View.GONE);
            grafico.setVisibility(View.GONE);
        } else {
            String unidad = mediciones.get(0).unidad == null ? "" : mediciones.get(0).unidad;
            tituloGrafico.setText(getString(R.string.informes_grafico_fmt, contaminante, unidad));
            tituloGrafico.setVisibility(View.VISIBLE);
            grafico.setVisibility(View.VISIBLE);
            grafico.setDatos(mediciones);
        }
    }

    private void mostrarLista(List<MedicionInforme> mediciones) {
        tituloLista.setVisibility(View.VISIBLE);
        lista.setVisibility(View.VISIBLE);
        lista.removeAllViews();
        if (mediciones == null || mediciones.isEmpty()) {
            TextView v = new TextView(this);
            v.setText(getString(R.string.informes_sin_datos));
            v.setPadding(8, 8, 8, 8);
            lista.addView(v);
        } else {
            for (MedicionInforme m : mediciones) {
                LinearLayout fila = new LinearLayout(this);
                fila.setOrientation(LinearLayout.HORIZONTAL);
                fila.setGravity(Gravity.CENTER_VERTICAL);

                TextView v = new TextView(this);
                String linea = formatearFecha(m.fechaHora)
                        + " | " + seguro(m.nombreNodo)
                        + " | " + seguro(m.contaminante)
                        + " | " + String.format(Locale.getDefault(), "%.2f", m.valor) + " " + seguro(m.unidad)
                        + " | " + categoria(m.categoria)
                        + " | (" + String.format(Locale.US, "%.5f", m.latitud) + ", " + String.format(Locale.US, "%.5f", m.longitud) + ")"
                        + " | " + String.format(Locale.getDefault(), "%.0f", m.distanciaM) + " m";
                v.setText(linea);
                v.setTextSize(12f);
                v.setPadding(8, 8, 8, 8);
                v.setLayoutParams(new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                Button borrar = new Button(this);
                borrar.setText("Borrar");
                borrar.setTextSize(11f);
                borrar.setAllCaps(false);
                borrar.setMinWidth(0);
                borrar.setMinimumWidth(0);
                borrar.setPadding(8, 4, 8, 4);
                borrar.setOnClickListener(x -> confirmarBorrado(m));

                fila.addView(v);
                fila.addView(borrar);
                lista.addView(fila);
            }
        }
    }

    private void confirmarBorrado(MedicionInforme medicion) {
        new AlertDialog.Builder(this)
                .setTitle("Borrar medición")
                .setMessage("¿Seguro que quieres borrar esta medición? No se puede deshacer.")
                .setPositiveButton("Borrar", (dialogo, opcion) -> borrarMedicion(medicion))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void borrarMedicion(MedicionInforme medicion) {
        mostrarEstado("Borrando medición...");
        cliente.eliminarMedicion(medicion.idMedicion, new ClienteInformes.MensajeCallback() {
            @Override
            public void onExito(String mensaje) {
                mostrarEstado(mensaje);
                generar();
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irAlLogin();
                    return;
                }
                mostrarEstado(mensaje);
            }
        });
    }

    private String categoria(String cat) {
        if (cat == null) return "Sin datos";
        switch (cat) {
            case "buena": return "Buena";
            case "moderada": return "Moderada";
            case "mala": return "Mala";
            case "muy_mala": return "Muy mala";
            default: return "Sin datos";
        }
    }

    private String formatearFecha(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "-";
        return raw.replace('T', ' ');
    }

    private void mostrarEstado(String msg) {
        estado.setText(msg == null ? "" : msg);
        estado.setVisibility((msg == null || msg.isEmpty()) ? View.GONE : View.VISIBLE);
    }

    private String texto(EditText e) {
        return e.getText() == null ? "" : e.getText().toString().trim();
    }

    private String hoy() {
        Calendar c = Calendar.getInstance();
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
    }

    private String haceDias(int dias) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -dias);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
    }

    private String seguro(String s) { return s == null ? "" : s; }

    private void cerrarSesionLocal() {
        SesionManager sesion = AuthRepositoryProvider.sesion();
        if (sesion != null) {
            sesion.cerrar();
        }
    }

    private void irAlLogin() {
        Intent i = new Intent(this, LoginActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    private static final class SeleccionOverlay extends Overlay {
        private final InformesActivity activity;
        private GeoPoint centro;
        private double radioKm = 2.0;
        private final Paint paintRelleno = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintBorde = new Paint(Paint.ANTI_ALIAS_FLAG);

        public SeleccionOverlay(InformesActivity activity) {
            this.activity = activity;
            paintRelleno.setStyle(Paint.Style.FILL);
            paintRelleno.setColor(Color.argb(64, 242, 194, 0));
            paintBorde.setStyle(Paint.Style.STROKE);
            paintBorde.setColor(Color.parseColor("#f2c200"));
            paintBorde.setStrokeWidth(3f);
        }

        public void setCentro(GeoPoint centro, double radioKm) {
            this.centro = centro;
            this.radioKm = radioKm;
        }

        @Override
        public boolean onSingleTapUp(MotionEvent evento, MapView mapa) {
            if (mapa.getProjection() == null) return false;
            GeoPoint geo = (GeoPoint) mapa.getProjection().fromPixels((int) evento.getX(), (int) evento.getY());
            activity.seleccionarPunto(geo.getLatitude(), geo.getLongitude());
            return true;
        }

        @Override
        public void draw(Canvas canvas, MapView mapa, boolean shadow) {
            if (shadow || centro == null || mapa.getProjection() == null) return;
            double zoom = mapa.getZoomLevelDouble();
            Point pixel = mapa.getProjection().toPixels(centro, null);
            float radioPixeles = Escala.metrosAPixeles(centro.getLatitude(), zoom, radioKm * 1000.0);
            canvas.drawCircle(pixel.x, pixel.y, radioPixeles, paintRelleno);
            canvas.drawCircle(pixel.x, pixel.y, radioPixeles, paintBorde);
            canvas.drawCircle(pixel.x, pixel.y, 10f, paintBorde);
        }
    }
}
