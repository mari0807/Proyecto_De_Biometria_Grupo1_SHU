package com.grupo1.biometria.ui;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.mapa.ClienteRecorridos;
import com.grupo1.biometria.mapa.Formato;
import com.grupo1.biometria.mapa.model.PuntoRecorrido;
import com.grupo1.biometria.mapa.model.RecorridoRespuesta;
import com.grupo1.biometria.mapa.model.TramoRecorrido;
import com.grupo1.biometria.util.Rol;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;
import org.osmdroid.views.overlay.Polyline;

import java.io.File;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * --------------------
 * Mis recorridos: consulta por rango de fechas, dibuja los tramos en el mapa
 * y lista las mediciones del usuario autenticado.
 * CC: GET /api/recorridos/dias y GET /api/recorridos con Bearer. Un 401 limpia
 *     la sesion local y vuelve al login, igual que MainActivity.
 * --------------------
 */
public class RecorridosActivity extends AppCompatActivity {
    private static final double CENTRO_LATITUD = 38.9748;
    private static final double CENTRO_LONGITUD = -0.1745;
    private static final int ZOOM_INICIAL = 13;
    private static final int[] COLORES_TRAMO = {
            0xFF198DB1, 0xFF155B91, 0xFF70B83E, 0xFFEDAE35, 0xFFE26571, 0xFF8E6FB3
    };

    private MapView mapa;
    private EditText desde;
    private EditText hasta;
    private TextView resumen;
    private TextView estado;
    private TextView tabla;
    private ProgressBar cargando;
    private Button reintentar;
    private MaterialButton consultar;

    private AuthRepository repositorio;
    private ClienteRecorridos cliente;
    private PuntosRecorridoOverlay capaPuntos;
    private boolean cargandoDias;

    @Override
    protected void onCreate(Bundle savedInstanceStateGuardado) {
        super.onCreate(savedInstanceStateGuardado);
        configurarOsmdroid();
        repositorio = AuthRepositoryProvider.obtener(this);

        if (!repositorio.haySesion()) {
            volverALogin();
            return;
        }
        if (Rol.esAdmin(repositorio.usuario())) {
            startActivity(new Intent(this, AdminActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_recorridos);

        View cabecera = findViewById(R.id.recorridos_cabecera);
        ViewCompat.setOnApplyWindowInsetsListener(cabecera, (vista, insets) -> {
            int barra = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            vista.setPadding(
                    vista.getPaddingLeft(),
                    barra + dp(8),
                    vista.getPaddingRight(),
                    vista.getPaddingBottom());
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(cabecera);

        desde = findViewById(R.id.recorridos_desde);
        hasta = findViewById(R.id.recorridos_hasta);
        resumen = findViewById(R.id.recorridos_resumen);
        estado = findViewById(R.id.recorridos_estado);
        tabla = findViewById(R.id.recorridos_tabla);
        cargando = findViewById(R.id.recorridos_cargando);
        reintentar = findViewById(R.id.recorridos_reintentar);
        consultar = findViewById(R.id.btn_consultar_recorridos);

        mapa = findViewById(R.id.recorridos_mapa);
        mapa.setTileSource(TileSourceFactory.DEFAULT_TILE_SOURCE);
        mapa.setMultiTouchControls(true);
        mapa.setMinZoomLevel(3.0);
        mapa.setMaxZoomLevel(19.0);
        mapa.getController().setZoom(ZOOM_INICIAL);
        mapa.getController().setCenter(new GeoPoint(CENTRO_LATITUD, CENTRO_LONGITUD));
        capaPuntos = new PuntosRecorridoOverlay(this, punto -> mostrarPunto(punto));
        mapa.getOverlays().add(capaPuntos);

        cliente = new ClienteRecorridos(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        desde.setOnClickListener(v -> mostrarCalendario(desde));
        hasta.setOnClickListener(v -> mostrarCalendario(hasta));
        consultar.setOnClickListener(v -> cargarRecorrido());
        reintentar.setOnClickListener(v -> {
            if (cargandoDias) {
                cargarDias();
            } else {
                cargarRecorrido();
            }
        });
        findViewById(R.id.btn_volver_recorridos).setOnClickListener(v -> finish());

        resumen.setText(R.string.recorridos_sin_datos);
        tabla.setText(R.string.recorridos_sin_mediciones);
        cargarDias();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapa != null) {
            mapa.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mapa != null) {
            mapa.onPause();
        }
    }

    @Override
    protected void onDestroy() {
        if (cliente != null) {
            cliente.cerrar();
        }
        super.onDestroy();
    }

    /** -------------------- () --> GET /api/recorridos/dias -------------------- */
    private void cargarDias() {
        cargandoDias = true;
        estado.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        cargando.setVisibility(View.VISIBLE);
        consultar.setEnabled(false);

        cliente.dias(new ClienteRecorridos.DiasCallback() {
            @Override
            public void onExito(List<String> dias) {
                cargando.setVisibility(View.GONE);
                consultar.setEnabled(true);
                if (dias.isEmpty()) {
                    desde.setText("");
                    hasta.setText("");
                    mostrarEstado(getString(R.string.recorridos_sin_dias));
                    return;
                }
                String dia = dias.get(0);
                desde.setText(dia);
                hasta.setText(dia);
                cargarRecorrido();
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                cargando.setVisibility(View.GONE);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    volverALogin();
                    return;
                }
                mostrarEstado(mensaje);
            }
        });
    }

    /** -------------------- () --> GET /api/recorridos -------------------- */
    private void cargarRecorrido() {
        cargandoDias = false;
        String fechaDesde = texto(desde);
        String fechaHasta = texto(hasta);
        if ((!fechaDesde.isEmpty() && !esFecha(fechaDesde))
                || (!fechaHasta.isEmpty() && !esFecha(fechaHasta))) {
            Toast.makeText(this, R.string.recorridos_fecha_invalida, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!fechaDesde.isEmpty() && !fechaHasta.isEmpty() && fechaDesde.compareTo(fechaHasta) > 0) {
            Toast.makeText(this, R.string.recorridos_rango_invalido, Toast.LENGTH_SHORT).show();
            return;
        }

        estado.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        cargando.setVisibility(View.VISIBLE);

        cliente.recorrido(fechaDesde, fechaHasta, new ClienteRecorridos.RecorridoCallback() {
            @Override
            public void onExito(RecorridoRespuesta respuesta) {
                cargando.setVisibility(View.GONE);
                pintar(respuesta);
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                cargando.setVisibility(View.GONE);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    volverALogin();
                    return;
                }
                mostrarEstado(mensaje);
            }
        });
    }

    /** -------------------- respuesta: RecorridoRespuesta --> () -------------------- */
    private void pintar(RecorridoRespuesta respuesta) {
        List<TramoRecorrido> tramos = respuesta.getTramos();
        List<PuntoRecorrido> mediciones = respuesta.getMediciones();
        resumen.setText(getString(
                R.string.recorridos_resumen,
                formatearDistancia(respuesta.getDistanciaTotalM()),
                tramos.size(),
                mediciones.size()));

        mapa.getOverlays().remove(capaPuntos);
        for (org.osmdroid.views.overlay.Overlay capa : new ArrayList<>(mapa.getOverlays())) {
            if (capa instanceof Polyline) {
                mapa.getOverlays().remove(capa);
            }
        }

        List<GeoPoint> todos = new ArrayList<>();
        int indiceTramo = 0;
        for (TramoRecorrido tramo : tramos) {
            List<GeoPoint> linea = new ArrayList<>();
            for (PuntoRecorrido punto : tramo.getPuntos()) {
                GeoPoint geo = new GeoPoint(punto.getLatitud(), punto.getLongitud());
                linea.add(geo);
                todos.add(geo);
            }
            if (linea.size() > 1) {
                Polyline polilinea = new Polyline(mapa);
                polilinea.setPoints(linea);
                polilinea.setColor(COLORES_TRAMO[indiceTramo % COLORES_TRAMO.length]);
                polilinea.setWidth(6f);
                mapa.getOverlays().add(polilinea);
            }
            indiceTramo += 1;
        }

        capaPuntos.setPuntos(mediciones);
        mapa.getOverlays().add(capaPuntos);
        if (!todos.isEmpty()) {
            mapa.zoomToBoundingBox(BoundingBox.fromGeoPoints(todos), true, dp(48));
        } else {
            mapa.getController().setCenter(new GeoPoint(CENTRO_LATITUD, CENTRO_LONGITUD));
            mapa.getController().setZoom(ZOOM_INICIAL);
        }
        mapa.invalidate();

        StringBuilder filas = new StringBuilder();
        filas.append(getString(R.string.recorridos_tabla_cabecera)).append('\n');
        for (PuntoRecorrido punto : mediciones) {
            filas.append(Formato.fecha(punto.getFechaHora()))
                    .append(" | ")
                    .append(punto.getNombreNodo())
                    .append(" | ")
                    .append(punto.getContaminante())
                    .append(" | ")
                    .append(Formato.valor(punto.getValor()))
                    .append(' ')
                    .append(punto.getUnidad())
                    .append(" | ")
                    .append(Formato.valor(punto.getLatitud()))
                    .append(", ")
                    .append(Formato.valor(punto.getLongitud()))
                    .append('\n');
        }
        tabla.setText(filas.toString());

        if (mediciones.isEmpty()) {
            mostrarEstado(respuesta.getMensaje().isEmpty()
                    ? getString(R.string.recorridos_sin_mediciones)
                    : respuesta.getMensaje());
        } else {
            estado.setVisibility(View.GONE);
            reintentar.setVisibility(View.GONE);
        }
    }

    /** -------------------- metros: R --> distancia: Text -------------------- */
    private static String formatearDistancia(double metros) {
        double valor = Double.isFinite(metros) ? Math.max(0d, metros) : 0d;
        if (valor < 1000d) {
            return Formato.valor(valor) + " m";
        }
        return String.format(Locale.US, "%.2f km", valor / 1000d).replace(".00 km", " km");
    }

    /** -------------------- mensaje: Text --> () -------------------- */
    private void mostrarEstado(String mensaje) {
        estado.setText(mensaje);
        estado.setVisibility(View.VISIBLE);
        reintentar.setVisibility(View.VISIBLE);
    }

    /** -------------------- punto: PuntoRecorrido --> () -------------------- */
    private void mostrarPunto(PuntoRecorrido punto) {
        String mensaje = getString(
                R.string.recorridos_burbuja,
                Formato.fecha(punto.getFechaHora()),
                punto.getNombreNodo(),
                punto.getContaminante(),
                Formato.valor(punto.getValor()),
                punto.getUnidad());
        Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show();
    }

    /** -------------------- campo: EditText --> () -------------------- */
    private void mostrarCalendario(EditText campo) {
        String valor = texto(campo);
        Calendar calendario = Calendar.getInstance();
        Date fecha = fecha(valor);
        if (fecha != null) {
            calendario.setTime(fecha);
        }
        new DatePickerDialog(this, (vista, anio, mes, dia) -> campo.setText(
                String.format(Locale.US, "%04d-%02d-%02d", anio, mes + 1, dia)),
                calendario.get(Calendar.YEAR),
                calendario.get(Calendar.MONTH),
                calendario.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** -------------------- texto: Text --> fecha: Date? -------------------- */
    private static Date fecha(String texto) {
        if (texto == null || !texto.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return null;
        }
        try {
            SimpleDateFormat entrada = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            entrada.setLenient(false);
            entrada.setTimeZone(TimeZone.getTimeZone("UTC"));
            return entrada.parse(texto);
        } catch (ParseException e) {
            return null;
        }
    }

    /** -------------------- texto: Text --> esFecha: B -------------------- */
    private static boolean esFecha(String texto) {
        return fecha(texto) != null;
    }

    /** -------------------- campo: EditText --> texto: Text -------------------- */
    private static String texto(EditText campo) {
        return campo.getText() == null ? "" : campo.getText().toString().trim();
    }

    /** -------------------- () --> () -------------------- */
    private void cerrarSesionLocal() {
        SesionManager sesion = AuthRepositoryProvider.sesion();
        if (sesion != null) {
            sesion.cerrar();
        }
    }

    /** -------------------- () --> () -------------------- */
    private void volverALogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    /** -------------------- () --> () -------------------- */
    private void configurarOsmdroid() {
        File base = new File(getCacheDir(), "osmdroid");
        File teselas = new File(base, "tiles");
        if (!teselas.exists()) {
            teselas.mkdirs();
        }
        Configuration.getInstance().setOsmdroidBasePath(base);
        Configuration.getInstance().setOsmdroidTileCache(teselas);
        Configuration.getInstance().setUserAgentValue("QueAireMapa/1.0 (Android)");
    }

    /** -------------------- dp: N --> pixeles: N -------------------- */
    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }

    private interface OnPuntoListener {
        void onPunto(PuntoRecorrido punto);
    }

    private static final class PuntosRecorridoOverlay extends Overlay {
        private final float areaToque;
        private final Paint relleno = new Paint();
        private final Paint borde = new Paint();
        private final OnPuntoListener listener;
        private List<PuntoRecorrido> puntos = new ArrayList<>();

        /** -------------------- contexto, listener --> PuntosRecorridoOverlay -------------------- */
        private PuntosRecorridoOverlay(Context contexto, OnPuntoListener listener) {
            areaToque = 14f * contexto.getResources().getDisplayMetrics().density;
            this.listener = listener;
            relleno.setAntiAlias(true);
            relleno.setStyle(Paint.Style.FILL);
            borde.setAntiAlias(true);
            borde.setStyle(Paint.Style.STROKE);
            borde.setStrokeWidth(3f * contexto.getResources().getDisplayMetrics().density);
            borde.setColor(Color.WHITE);
        }

        /** -------------------- puntos: [ PuntoRecorrido ] --> () -------------------- */
        private void setPuntos(List<PuntoRecorrido> puntos) {
            this.puntos = puntos == null ? new ArrayList<>() : new ArrayList<>(puntos);
        }

        @Override
        public void draw(Canvas canvas, MapView mapa, boolean shadow) {
            if (shadow || mapa.getProjection() == null) {
                return;
            }
            float radio = 8f * mapa.getContext().getResources().getDisplayMetrics().density;
            for (PuntoRecorrido punto : puntos) {
                android.graphics.Point pixel = mapa.getProjection().toPixels(
                        new GeoPoint(punto.getLatitud(), punto.getLongitud()), null);
                relleno.setColor(colorSeguro(punto.getColor()));
                canvas.drawCircle(pixel.x, pixel.y, radio, relleno);
                canvas.drawCircle(pixel.x, pixel.y, radio, borde);
            }
        }

        @Override
        public boolean onSingleTapUp(MotionEvent evento, MapView mapa) {
            if (mapa.getProjection() == null) {
                return false;
            }
            for (int i = puntos.size() - 1; i >= 0; i--) {
                PuntoRecorrido punto = puntos.get(i);
                android.graphics.Point pixel = mapa.getProjection().toPixels(
                        new GeoPoint(punto.getLatitud(), punto.getLongitud()), null);
                if (Math.hypot(evento.getX() - pixel.x, evento.getY() - pixel.y) <= areaToque) {
                    listener.onPunto(punto);
                    return true;
                }
            }
            return false;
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
}
