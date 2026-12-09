package com.grupo1.biometria.ui;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.mapa.Formato;
import com.grupo1.biometria.mapa.Paleta;
import com.grupo1.biometria.sensor.ClienteSensor;
import com.grupo1.biometria.sensor.model.MiSensor;
import com.grupo1.biometria.sensor.model.UltimaMedicion;
import com.grupo1.biometria.util.Rol;

/**
 * --------------------
 * H18: consulta el estado del sensor personal y muestra si está vinculado,
 * si está enchufado y su última medición.
 * CC: GET /api/mi-sensor con Bearer. Un 401 limpia la sesión local y vuelve al
 *     login, igual que MainActivity y RecorridosActivity.
 * --------------------
 */
public class MiSensorActivity extends AppCompatActivity {
    private static final int ESTADO_ACTIVO = 0;
    private static final int ESTADO_AVISO = 1;
    private static final int ESTADO_INACTIVO = 2;

    private AuthRepository repositorio;
    private ClienteSensor cliente;

    private ProgressBar cargando;
    private TextView cargandoTexto;
    private TextView estadoMensaje;
    private Button reintentar;
    private View vacio;
    private TextView vacioTitulo;
    private TextView vacioTexto;
    private View contenido;
    private TextView nombre;
    private TextView vinculado;
    private TextView enchufado;
    private View medicionPanel;
    private TextView valor;
    private TextView contaminante;
    private TextView fecha;
    private TextView categoria;
    private TextView sinMedicion;
    private TextView avisoConexion;
    private MaterialButton actualizar;

    /**
     * --------------------
     * savedInstanceState: Text? --> onCreate() -->
     * --------------------
     */
    @Override
    protected void onCreate(Bundle savedInstanceStateGuardado) {
        super.onCreate(savedInstanceStateGuardado);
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

        setContentView(R.layout.activity_mi_sensor);

        View cabecera = findViewById(R.id.sensor_cabecera);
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

        cargando = findViewById(R.id.sensor_cargando);
        cargandoTexto = findViewById(R.id.sensor_cargando_texto);
        estadoMensaje = findViewById(R.id.sensor_estado_mensaje);
        reintentar = findViewById(R.id.sensor_reintentar);
        vacio = findViewById(R.id.sensor_vacio);
        vacioTitulo = findViewById(R.id.sensor_vacio_titulo);
        vacioTexto = findViewById(R.id.sensor_vacio_texto);
        contenido = findViewById(R.id.sensor_contenido);
        nombre = findViewById(R.id.sensor_nombre);
        vinculado = findViewById(R.id.sensor_vinculado);
        enchufado = findViewById(R.id.sensor_enchufado);
        medicionPanel = findViewById(R.id.sensor_medicion_panel);
        valor = findViewById(R.id.sensor_valor);
        contaminante = findViewById(R.id.sensor_contaminante);
        fecha = findViewById(R.id.sensor_fecha);
        categoria = findViewById(R.id.sensor_categoria);
        sinMedicion = findViewById(R.id.sensor_sin_medicion);
        avisoConexion = findViewById(R.id.sensor_aviso_conexion);
        actualizar = findViewById(R.id.btn_actualizar_sensor);

        cliente = new ClienteSensor(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        findViewById(R.id.btn_volver_sensor).setOnClickListener(v -> finish());
        reintentar.setOnClickListener(v -> cargarSensor());
        actualizar.setOnClickListener(v -> cargarSensor());

        cargarSensor();
    }

    /** -------------------- () --> GET /api/mi-sensor -------------------- */
    private void cargarSensor() {
        estadoMensaje.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        vacio.setVisibility(View.GONE);
        contenido.setVisibility(View.GONE);
        cargando.setVisibility(View.VISIBLE);
        cargandoTexto.setVisibility(View.VISIBLE);
        actualizar.setEnabled(false);

        cliente.consultar(new ClienteSensor.SensorCallback() {
            /** -------------------- sensor: MiSensor|NULL, mensaje:Text --> () -------------------- */
            @Override
            public void onExito(MiSensor sensor, String mensaje) {
                cargando.setVisibility(View.GONE);
                cargandoTexto.setVisibility(View.GONE);
                actualizar.setEnabled(true);
                if (sensor == null) {
                    mostrarVacio(mensaje);
                    return;
                }
                mostrarSensor(sensor);
            }

            /** -------------------- mensaje:Text, noAutorizado:B --> () -------------------- */
            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                cargando.setVisibility(View.GONE);
                cargandoTexto.setVisibility(View.GONE);
                actualizar.setEnabled(true);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    volverALogin();
                    return;
                }
                mostrarError(mensaje);
            }
        });
    }

    /** -------------------- mensaje:Text --> () -------------------- */
    private void mostrarVacio(String mensaje) {
        contenido.setVisibility(View.GONE);
        vacio.setVisibility(View.VISIBLE);
        vacioTitulo.setText(R.string.sensor_sin_sensor_titulo);
        vacioTexto.setText(texto(mensaje, getString(R.string.sensor_sin_sensor_texto)));
    }

    /** -------------------- sensor: MiSensor --> () -------------------- */
    private void mostrarSensor(MiSensor sensor) {
        vacio.setVisibility(View.GONE);
        contenido.setVisibility(View.VISIBLE);

        nombre.setText(texto(sensor.getNombre(), getString(R.string.sensor_nombre_desconocido)));

        pintarChip(
                vinculado,
                sensor.isVinculado() ? R.string.sensor_vinculado : R.string.sensor_no_vinculado,
                sensor.isVinculado() ? ESTADO_ACTIVO : ESTADO_INACTIVO);

        boolean conectado = sensor.isEnchufado();
        int estadoConexion = conectado
                ? ESTADO_ACTIVO
                : (sensor.isVinculado() ? ESTADO_AVISO : ESTADO_INACTIVO);
        pintarChip(
                enchufado,
                conectado ? R.string.sensor_enchufado : R.string.sensor_desconectado,
                estadoConexion);

        UltimaMedicion medicion = sensor.getUltimaMedicion();
        avisoConexion.setVisibility(!conectado && sensor.isVinculado() ? View.VISIBLE : View.GONE);
        if (medicion == null) {
            medicionPanel.setVisibility(View.GONE);
            sinMedicion.setVisibility(View.VISIBLE);
            sinMedicion.setText(conectado
                    ? R.string.sensor_esperando_medicion
                    : R.string.sensor_sin_mediciones);
            return;
        }

        medicionPanel.setVisibility(View.VISIBLE);
        sinMedicion.setVisibility(View.GONE);

        String unidad = medicion.getUnidad() == null ? "" : medicion.getUnidad().trim();
        String valorFormateado = Formato.valor(medicion.getValor());
        valor.setText(unidad.isEmpty()
                ? getString(R.string.sensor_valor_sin_unidad, valorFormateado)
                : getString(R.string.sensor_valor_unidad, valorFormateado, unidad));
        contaminante.setText(getString(
                R.string.sensor_contaminante,
                texto(medicion.getContaminante(), "—")));
        fecha.setText(Formato.fecha(medicion.getFechaHora()));
        categoria.setText(getString(R.string.sensor_categoria, Paleta.etiqueta(medicion.getCategoria())));
        categoria.setTextColor(colorSeguro(medicion.getColor()));
    }

    /** -------------------- mensaje:Text --> () -------------------- */
    private void mostrarError(String mensaje) {
        contenido.setVisibility(View.GONE);
        vacio.setVisibility(View.GONE);
        estadoMensaje.setText(texto(mensaje, getString(R.string.sensor_error)));
        estadoMensaje.setVisibility(View.VISIBLE);
        reintentar.setVisibility(View.VISIBLE);
    }

    /** -------------------- chip:TextView, texto:N, estado:N --> () -------------------- */
    private void pintarChip(TextView chip, int texto, int estado) {
        chip.setText(texto);
        switch (estado) {
            case ESTADO_ACTIVO:
                chip.setBackgroundResource(R.drawable.bg_estado_activo);
                chip.setTextColor(getColor(R.color.success));
                break;
            case ESTADO_AVISO:
                chip.setBackgroundResource(R.drawable.bg_estado_aviso);
                chip.setTextColor(getColor(R.color.warning));
                break;
            default:
                chip.setBackgroundResource(R.drawable.bg_estado_inactivo);
                chip.setTextColor(getColor(R.color.muted));
                break;
        }
    }

    /** -------------------- valor:Text, porDefecto:Text --> texto:Text -------------------- */
    private static String texto(String valor, String porDefecto) {
        return valor == null || valor.trim().isEmpty() ? porDefecto : valor;
    }

    /** -------------------- colorApi:Text --> color:N -------------------- */
    private int colorSeguro(String colorApi) {
        try {
            return Color.parseColor(colorApi);
        } catch (IllegalArgumentException e) {
            return getColor(R.color.ink);
        }
    }

    /** -------------------- token_invalido() --> borrar_sesion_local() --> -------------------- */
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
    @Override
    protected void onDestroy() {
        if (cliente != null) {
            cliente.cerrar();
        }
        super.onDestroy();
    }

    /** -------------------- dp: N --> pixeles: N -------------------- */
    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }
}
