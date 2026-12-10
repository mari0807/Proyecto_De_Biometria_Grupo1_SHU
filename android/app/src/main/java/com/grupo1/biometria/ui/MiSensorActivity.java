package com.grupo1.biometria.ui;

import android.Manifest;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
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
import com.grupo1.biometria.sensor.BleSensorScanner;
import com.grupo1.biometria.sensor.ClienteSensor;
import com.grupo1.biometria.sensor.ColaMediciones;
import com.grupo1.biometria.sensor.SeguimientoSensorService;
import com.grupo1.biometria.sensor.SensorBle;
import com.grupo1.biometria.sensor.model.MiSensor;
import com.grupo1.biometria.sensor.model.UltimaMedicion;
import com.grupo1.biometria.util.Rol;

import java.util.ArrayList;
import java.util.List;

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
    private MaterialButton buscar;
    private MaterialButton desvincular;
    private MaterialButton botonEnvio;
    private TextView envioEstado;

    private BleSensorScanner escaner;
    private ActivityResultLauncher<String[]> permisosBluetooth;
    private MiSensor sensorActual;
    private boolean propio = true;
    private boolean iniciarEnvioPendiente;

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
        int idUsuario = getIntent().getIntExtra(RecorridosActivity.EXTRA_ID_USUARIO, 0);
        propio = idUsuario <= 0;
        if (Rol.esAdmin(repositorio.usuario()) && propio) {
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
        buscar = findViewById(R.id.btn_buscar_sensor);
        desvincular = findViewById(R.id.btn_desvincular_sensor);
        botonEnvio = findViewById(R.id.btn_envio_sensor);
        envioEstado = findViewById(R.id.sensor_envio_estado);

        cliente = new ClienteSensor(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        }, idUsuario > 0 ? idUsuario : null);
        escaner = new BleSensorScanner(this, new BleSensorScanner.Callback() {
            @Override
            public void onResultados(List<SensorBle> sensores) {
                alTerminarEscaneo(sensores);
            }

            @Override
            public void onError(String mensaje) {
                alFallarEscaneo(mensaje);
            }
        });
        permisosBluetooth = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                resultado -> {
                    if (iniciarEnvioPendiente) {
                        iniciarEnvioPendiente = false;
                        if (puedeEscanear()) {
                            iniciarEnvio();
                        } else {
                            aviso(getString(R.string.sensor_envio_sin_permiso));
                        }
                        return;
                    }
                    if (puedeEscanear()) {
                        escanear();
                    } else {
                        aviso(getString(R.string.sensor_permiso_bluetooth));
                    }
                });

        findViewById(R.id.btn_volver_sensor).setOnClickListener(v -> finish());
        reintentar.setOnClickListener(v -> cargarSensor());
        actualizar.setOnClickListener(v -> cargarSensor());
        buscar.setOnClickListener(v -> pedirPermisosYBuscar());
        desvincular.setOnClickListener(v -> confirmarDesvinculo());
        botonEnvio.setOnClickListener(v -> {
            if (SeguimientoSensorService.estaActivo(this)) {
                SeguimientoSensorService.detener(this);
                actualizarBotonEnvio();
            } else {
                pedirPermisosYEnviar();
            }
        });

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
        buscar.setEnabled(false);
        desvincular.setEnabled(false);
        sensorActual = null;

        cliente.consultar(new ClienteSensor.SensorCallback() {
            /** -------------------- sensor: MiSensor|NULL, mensaje:Text --> () -------------------- */
            @Override
            public void onExito(MiSensor sensor, String mensaje) {
                cargando.setVisibility(View.GONE);
                cargandoTexto.setVisibility(View.GONE);
                actualizar.setEnabled(true);
                buscar.setEnabled(true);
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
        sensorActual = null;
        contenido.setVisibility(View.GONE);
        vacio.setVisibility(View.VISIBLE);
        buscar.setVisibility(propio ? View.VISIBLE : View.GONE);
        desvincular.setVisibility(View.GONE);
        botonEnvio.setVisibility(View.GONE);
        envioEstado.setVisibility(View.GONE);
        vacioTitulo.setText(R.string.sensor_sin_sensor_titulo);
        vacioTexto.setText(texto(mensaje, getString(R.string.sensor_sin_sensor_texto)));
    }

    /** -------------------- sensor: MiSensor --> () -------------------- */
    private void mostrarSensor(MiSensor sensor) {
        sensorActual = sensor;
        vacio.setVisibility(View.GONE);
        contenido.setVisibility(View.VISIBLE);
        buscar.setVisibility(View.GONE);
        desvincular.setVisibility(propio ? View.VISIBLE : View.GONE);
        desvincular.setEnabled(propio);
        botonEnvio.setVisibility(propio ? View.VISIBLE : View.GONE);
        envioEstado.setVisibility(propio ? View.VISIBLE : View.GONE);
        if (propio) {
            actualizarBotonEnvio();
        }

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
        sensorActual = null;
        contenido.setVisibility(View.GONE);
        vacio.setVisibility(View.GONE);
        buscar.setVisibility(View.GONE);
        desvincular.setVisibility(View.GONE);
        botonEnvio.setVisibility(View.GONE);
        envioEstado.setVisibility(View.GONE);
        estadoMensaje.setText(texto(mensaje, getString(R.string.sensor_error)));
        estadoMensaje.setVisibility(View.VISIBLE);
        reintentar.setVisibility(View.VISIBLE);
    }

    /** -------------------- () --> pedir_permisos() --> escanear() -------------------- */
    private void pedirPermisosYBuscar() {
        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            aviso(getString(R.string.sensor_bluetooth_no_soportado));
            return;
        }
        BluetoothManager gestor = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        if (gestor == null || gestor.getAdapter() == null) {
            aviso(getString(R.string.sensor_bluetooth_sin_acceso));
            return;
        }
        if (!gestor.getAdapter().isEnabled()) {
            aviso(getString(R.string.sensor_bluetooth_apagado));
            return;
        }

        List<String> necesarios = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                necesarios.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                necesarios.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            necesarios.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }

        if (!necesarios.isEmpty()) {
            permisosBluetooth.launch(necesarios.toArray(new String[0]));
            return;
        }
        escanear();
    }

    /** -------------------- () --> puede_escanear: B -------------------- */
    private boolean puedeEscanear() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
        }
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** -------------------- () --> permisos --> iniciar_envio() -------------------- */
    private void pedirPermisosYEnviar() {
        if (sensorActual == null || sensorActual.getUuid().isEmpty() || sensorActual.getMajor() < 1) {
            aviso(getString(R.string.sensor_envio_sin_identidad));
            return;
        }

        List<String> necesarios = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                necesarios.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                necesarios.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            necesarios.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            necesarios.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (!necesarios.isEmpty()) {
            iniciarEnvioPendiente = true;
            permisosBluetooth.launch(necesarios.toArray(new String[0]));
            return;
        }
        iniciarEnvio();
    }

    private void iniciarEnvio() {
        if (sensorActual == null) {
            return;
        }
        SeguimientoSensorService.iniciar(
                this,
                sensorActual.getUuid(),
                sensorActual.getMajor(),
                sensorActual.getNombre());
        actualizarBotonEnvio();
    }

    private void actualizarBotonEnvio() {
        if (botonEnvio == null) {
            return;
        }
        boolean activo = SeguimientoSensorService.estaActivo(this);
        botonEnvio.setText(activo ? R.string.sensor_envio_detener : R.string.sensor_envio_iniciar);
        if (envioEstado != null) {
            int pendientes = new ColaMediciones(this).tamano();
            envioEstado.setText(activo
                    ? getString(R.string.sensor_envio_activo, pendientes)
                    : getString(R.string.sensor_envio_inactivo));
        }
    }

    /** -------------------- () --> mostrar_buscando() --> escaner.iniciar() -------------------- */
    private void escanear() {
        vacio.setVisibility(View.GONE);
        contenido.setVisibility(View.GONE);
        estadoMensaje.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        cargando.setVisibility(View.VISIBLE);
        cargandoTexto.setText(R.string.sensor_buscando);
        cargandoTexto.setVisibility(View.VISIBLE);
        buscar.setEnabled(false);
        escaner.iniciar();
    }

    /** -------------------- sensores: [SensorBle] --> dialogo_o_aviso() -------------------- */
    private void alTerminarEscaneo(List<SensorBle> sensores) {
        ocultarCargando();
        buscar.setEnabled(true);
        if (sensores == null || sensores.isEmpty()) {
            mostrarVacio(getString(R.string.sensor_sin_resultados));
            aviso(getString(R.string.sensor_sin_resultados));
            return;
        }
        mostrarDialogoSensores(sensores);
    }

    /** -------------------- mensaje: Text --> aviso() -------------------- */
    private void alFallarEscaneo(String mensaje) {
        ocultarCargando();
        buscar.setEnabled(true);
        mostrarVacio(mensaje);
        aviso(texto(mensaje, getString(R.string.sensor_error)));
    }

    /** -------------------- sensores: [SensorBle] --> dialogo: AlertDialog -------------------- */
    private void mostrarDialogoSensores(List<SensorBle> sensores) {
        String[] etiquetas = new String[sensores.size()];
        for (int i = 0; i < sensores.size(); i++) {
            etiquetas[i] = sensores.get(i).etiqueta();
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.sensor_seleccionar)
                .setItems(etiquetas, (dialogo, posicion) -> vincular(sensores.get(posicion)))
                .setNegativeButton(R.string.sensor_cancelar, (dialogo, opcion) -> cargarSensor())
                .setOnCancelListener(dialogo -> cargarSensor())
                .show();
    }

    /** -------------------- sensor: SensorBle --> POST /vincular -------------------- */
    private void vincular(SensorBle sensor) {
        cargando.setVisibility(View.VISIBLE);
        cargandoTexto.setText(R.string.sensor_vinculando);
        cargandoTexto.setVisibility(View.VISIBLE);
        buscar.setEnabled(false);

        cliente.vincular(sensor.getUuid(), sensor.getMajor(), new ClienteSensor.SensorCallback() {
            @Override
            public void onExito(MiSensor vinculado, String mensaje) {
                ocultarCargando();
                aviso(texto(mensaje, getString(R.string.sensor_vinculado)));
                cargarSensor();
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                ocultarCargando();
                buscar.setEnabled(true);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    volverALogin();
                    return;
                }
                mostrarVacio(mensaje);
                aviso(texto(mensaje, getString(R.string.sensor_error)));
            }
        });
    }

    /** -------------------- () --> confirmar_desvinculo() -------------------- */
    private void confirmarDesvinculo() {
        if (sensorActual == null) {
            return;
        }
        String nombre = texto(sensorActual.getNombre(), getString(R.string.sensor_nombre_desconocido));
        new AlertDialog.Builder(this)
                .setTitle(R.string.sensor_desvincular_titulo)
                .setMessage(getString(R.string.sensor_desvincular_texto, nombre))
                .setPositiveButton(R.string.sensor_desvincular_accion, (dialogo, opcion) -> desvincular())
                .setNegativeButton(R.string.sensor_cancelar, null)
                .show();
    }

    /** -------------------- () --> DELETE /api/mi-sensor -------------------- */
    private void desvincular() {
        cargando.setVisibility(View.VISIBLE);
        cargandoTexto.setText(R.string.sensor_cargando);
        cargandoTexto.setVisibility(View.VISIBLE);
        desvincular.setEnabled(false);

        cliente.desvincular(new ClienteSensor.SensorCallback() {
            @Override
            public void onExito(MiSensor sensor, String mensaje) {
                ocultarCargando();
                aviso(texto(mensaje, getString(R.string.sensor_desvincular)));
                cargarSensor();
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                ocultarCargando();
                desvincular.setEnabled(true);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    volverALogin();
                    return;
                }
                aviso(texto(mensaje, getString(R.string.sensor_error)));
            }
        });
    }

    /** -------------------- () --> ocultar_cargando() -------------------- */
    private void ocultarCargando() {
        cargando.setVisibility(View.GONE);
        cargandoTexto.setVisibility(View.GONE);
    }

    /** -------------------- mensaje: Text --> toast -------------------- */
    private void aviso(String mensaje) {
        Toast.makeText(this, mensaje, Toast.LENGTH_SHORT).show();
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
    protected void onResume() {
        super.onResume();
        if (propio) {
            actualizarBotonEnvio();
        }
    }

    /** -------------------- () --> () -------------------- */
    @Override
    protected void onDestroy() {
        if (escaner != null) {
            escaner.detener();
        }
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
