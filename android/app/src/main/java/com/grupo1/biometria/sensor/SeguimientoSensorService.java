package com.grupo1.biometria.sensor;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.SparseArray;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.ClienteMediciones;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.mapa.UbicacionUsuario;
import com.grupo1.biometria.ui.MiSensorActivity;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * H2/H5: servicio en primer plano que escucha el beacon del sensor vinculado,
 * obtiene la ubicación y envía las mediciones al servidor con cola persistente.
 */
public final class SeguimientoSensorService extends Service {

    public static final String ACCION_INICIAR = "com.grupo1.biometria.INICIAR_ENVIO";
    public static final String ACCION_DETENER = "com.grupo1.biometria.DETENER_ENVIO";
    public static final String EXTRA_UUID = "uuid";
    public static final String EXTRA_MAJOR = "major";
    public static final String EXTRA_NOMBRE = "nombre";

    private static final String PREFS = "seguimiento_sensor";
    private static final String CLAVE_ACTIVO = "activo";
    private static final String CLAVE_UUID = "uuid";
    private static final String CLAVE_MAJOR = "major";
    private static final String CLAVE_NOMBRE = "nombre";

    private static final String CANAL = "seguimiento_sensor";
    private static final int NOTIFICACION_ID = 4101;
    private static volatile boolean enEjecucion;
    private static final long ESCANEO_MS = 10000L;
    private static final long PAUSA_MS = 5000L;
    private static final long ENVIO_MS = 5000L;
    private static final long VENTANA_MINOR_MS = 5000L;
    private static final long VENTANA_UBICACION_MS = 60000L;

    private final Handler principal = new Handler(Looper.getMainLooper());
    private ColaMediciones colaReal;
    private ClienteMediciones cliente;
    private UbicacionUsuario ubicacion;
    private NotificationManager notificaciones;

    private BluetoothLeScanner scanner;
    private boolean escaneando;
    private boolean enviando;
    private boolean iniciado;

    private String uuid = "";
    private int major;
    private String nombre = "sensor";
    private String estado = "";

    private int ultimoMinor = -1;
    private long ultimoMinorMs;
    private double latitud;
    private long latitudMs;
    private double longitud;
    private long longitudMs;
    private float precision;
    private long ubicacionMs;

    private final Runnable tareaEnvio = new Runnable() {
        @Override
        public void run() {
            enviarPendientes();
            principal.postDelayed(this, ENVIO_MS);
        }
    };

    private final ScanCallback callbackEscaneo = new ScanCallback() {
        @Override
        public void onScanResult(int tipo, ScanResult resultado) {
            procesarResultado(resultado);
        }

        @Override
        public void onScanFailed(int codigo) {
            estado = "No se ha podido escanear Bluetooth (" + codigo + ")";
            detenerEscaner();
            actualizarNotificacion();
            principal.postDelayed(SeguimientoSensorService.this::iniciarEscaner, 10000);
        }
    };

    public static boolean estaActivo(Context contexto) {
        return enEjecucion && preferencias(contexto).getBoolean(CLAVE_ACTIVO, false);
    }

    public static void iniciar(Context contexto, String uuid, int major, String nombre) {
        preferencias(contexto).edit()
                .putBoolean(CLAVE_ACTIVO, true)
                .putString(CLAVE_UUID, uuid)
                .putInt(CLAVE_MAJOR, major)
                .putString(CLAVE_NOMBRE, nombre)
                .apply();
        enEjecucion = true;
        Intent intent = new Intent(contexto, SeguimientoSensorService.class)
                .setAction(ACCION_INICIAR)
                .putExtra(EXTRA_UUID, uuid)
                .putExtra(EXTRA_MAJOR, major)
                .putExtra(EXTRA_NOMBRE, nombre);
        ContextCompat.startForegroundService(contexto, intent);
    }

    public static void detener(Context contexto) {
        enEjecucion = false;
        preferencias(contexto).edit().putBoolean(CLAVE_ACTIVO, false).apply();
        contexto.stopService(new Intent(contexto, SeguimientoSensorService.class));
    }

    private static SharedPreferences preferencias(Context contexto) {
        return contexto.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        colaReal = new ColaMediciones(this);
        notificaciones = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        crearCanal();
        cliente = new ClienteMediciones(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });
        ubicacion = new UbicacionUsuario(this);
        ubicacion.iniciar(new UbicacionUsuario.Escucha() {
            @Override
            public void onUbicacion(double lat, double lon, float precisionMetros) {
                latitud = lat;
                longitud = lon;
                precision = precisionMetros;
                ubicacionMs = System.currentTimeMillis();
                colaReal.fijarUbicacion(lat, lon);
                actualizarNotificacion();
                enviarPendientes();
            }

            @Override
            public void onError(String mensaje) {
                estado = mensaje;
                actualizarNotificacion();
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACCION_DETENER.equals(intent.getAction())) {
            detenerTodo();
            return START_NOT_STICKY;
        }

        String uuidIntent = intent == null ? "" : intent.getStringExtra(EXTRA_UUID);
        if (uuidIntent != null && !uuidIntent.isEmpty()) {
            uuid = uuidIntent;
            major = intent.getIntExtra(EXTRA_MAJOR, 0);
            nombre = intent.getStringExtra(EXTRA_NOMBRE) == null
                    ? "sensor" : intent.getStringExtra(EXTRA_NOMBRE);
            preferencias(this).edit()
                    .putBoolean(CLAVE_ACTIVO, true)
                    .putString(CLAVE_UUID, uuid)
                    .putInt(CLAVE_MAJOR, major)
                    .putString(CLAVE_NOMBRE, nombre)
                    .apply();
        } else {
            SharedPreferences prefs = preferencias(this);
            uuid = prefs.getString(CLAVE_UUID, "");
            major = prefs.getInt(CLAVE_MAJOR, 0);
            nombre = prefs.getString(CLAVE_NOMBRE, "sensor");
        }

        if (uuid.isEmpty() || major < 1) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!iniciado) {
            iniciado = true;
            enEjecucion = true;
            iniciarForeground();
            principal.post(tareaEnvio);
            iniciarEscaner();
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        pararTodo(false);
        super.onDestroy();
    }

    private void iniciarForeground() {
        Notification notificacion = construirNotificacion();
        startForeground(NOTIFICACION_ID, notificacion);
    }

    private void actualizarNotificacion() {
        if (!iniciado || notificaciones == null) {
            return;
        }
        notificaciones.notify(NOTIFICACION_ID, construirNotificacion());
    }

    private Notification construirNotificacion() {
        int pendientes = colaReal == null ? 0 : colaReal.tamano();
        String texto;
        if (!estado.isEmpty()) {
            texto = estado + " · " + pendientes + " pendientes";
        } else if (!ubicacionReciente()) {
            texto = "Esperando GPS · " + pendientes + " pendientes";
        } else if (pendientes == 0) {
            texto = nombre + " · esperando datos";
        } else {
            texto = nombre + " · " + pendientes + " pendientes";
        }

        Intent abrir = new Intent(this, MiSensorActivity.class);
        PendingIntent contenido = PendingIntent.getActivity(
                this, 0, abrir, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent parar = PendingIntent.getService(
                this, 1,
                new Intent(this, SeguimientoSensorService.class).setAction(ACCION_DETENER),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CANAL)
                .setSmallIcon(R.drawable.ic_nav_avisos)
                .setContentTitle("Enviando mediciones")
                .setContentText(texto)
                .setContentIntent(contenido)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, "Detener", parar)
                .build();
    }

    private void crearCanal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationChannel canal = new NotificationChannel(
                CANAL, "Seguimiento del sensor", NotificationManager.IMPORTANCE_LOW);
        canal.setDescription("Envío de mediciones del sensor BLE");
        notificaciones.createNotificationChannel(canal);
    }

    private void iniciarEscaner() {
        if (escaneando) {
            return;
        }
        if (!puedeEscanear()) {
            estado = "Activa Bluetooth y los permisos";
            actualizarNotificacion();
            principal.postDelayed(this::iniciarEscaner, 10000);
            return;
        }
        BluetoothManager gestor = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        BluetoothAdapter adaptador = gestor == null ? null : gestor.getAdapter();
        if (adaptador == null || !adaptador.isEnabled()) {
            estado = "Bluetooth desactivado";
            actualizarNotificacion();
            principal.postDelayed(this::iniciarEscaner, 10000);
            return;
        }
        scanner = adaptador.getBluetoothLeScanner();
        if (scanner == null) {
            estado = "Sin escáner Bluetooth";
            actualizarNotificacion();
            principal.postDelayed(this::iniciarEscaner, 10000);
            return;
        }

        ScanFilter filtro = new ScanFilter.Builder()
                .setManufacturerData(IBeaconParser.APPLE_MANUFACTURER_ID,
                        new byte[]{0x02, 0x15},
                        new byte[]{(byte) 0xFF, (byte) 0xFF})
                .build();
        ScanSettings ajustes = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();

        try {
            scanner.startScan(Collections.singletonList(filtro), ajustes, callbackEscaneo);
            escaneando = true;
            estado = "";
            actualizarNotificacion();
            principal.postDelayed(() -> {
                detenerEscaner();
                principal.postDelayed(this::iniciarEscaner, PAUSA_MS);
            }, ESCANEO_MS);
        } catch (SecurityException e) {
            estado = "Falta permiso de Bluetooth";
            actualizarNotificacion();
            principal.postDelayed(this::iniciarEscaner, 10000);
        }
    }

    private void detenerEscaner() {
        if (escaneando && scanner != null) {
            try {
                scanner.stopScan(callbackEscaneo);
            } catch (SecurityException ignored) {
            }
        }
        escaneando = false;
    }

    private void procesarResultado(ScanResult resultado) {
        if (resultado == null || resultado.getScanRecord() == null) {
            return;
        }
        SparseArray<byte[]> fabricante = resultado.getScanRecord().getManufacturerSpecificData();
        if (fabricante == null) {
            return;
        }
        IBeaconParser.Datos beacon = IBeaconParser.parse(
                fabricante.get(IBeaconParser.APPLE_MANUFACTURER_ID));
        if (beacon == null || beacon.major != major || !beacon.uuid.equalsIgnoreCase(uuid)) {
            return;
        }

        long ahora = System.currentTimeMillis();
        if (beacon.minor == ultimoMinor && ahora - ultimoMinorMs < VENTANA_MINOR_MS) {
            return;
        }
        ultimoMinor = beacon.minor;
        ultimoMinorMs = ahora;

        Double lat = ubicacionReciente() ? latitud : null;
        Double lon = ubicacionReciente() ? longitud : null;
        MedicionPendiente medicion = new MedicionPendiente(
                uuid, major, beacon.minor, fechaUtc(ahora), lat, lon);
        colaReal.agregar(medicion);
        actualizarNotificacion();
        enviarPendientes();
    }

    private void enviarPendientes() {
        if (enviando || colaReal == null || colaReal.tamano() == 0) {
            return;
        }
        MedicionPendiente medicion = colaReal.primera();
        if (medicion == null) {
            return;
        }
        if (medicion.latitud == null || medicion.longitud == null) {
            actualizarNotificacion();
            return;
        }

        enviando = true;
        cliente.enviar(medicion, new ClienteMediciones.Callback() {
            @Override
            public void onExito(int idMedicion, String mensaje) {
                colaReal.eliminar(medicion);
                enviando = false;
                estado = "";
                actualizarNotificacion();
                if (colaReal.tamano() > 0) {
                    principal.postDelayed(SeguimientoSensorService.this::enviarPendientes, 300);
                }
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                enviando = false;
                if (noAutorizado) {
                    estado = "Sesión caducada: inicia sesión";
                    actualizarNotificacion();
                    pararTodo(true);
                    return;
                }
                estado = "Sin conexión: reintentando";
                actualizarNotificacion();
            }
        });
    }

    private boolean ubicacionReciente() {
        return ubicacionMs > 0
                && System.currentTimeMillis() - ubicacionMs <= VENTANA_UBICACION_MS
                && !(Math.abs(latitud) < 0.01 && Math.abs(longitud) < 0.01)
                && precision <= 200f;
    }

    private boolean puedeEscanear() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void pararTodo(boolean avisarSesion) {
        detenerEscaner();
        principal.removeCallbacksAndMessages(null);
        if (ubicacion != null) {
            ubicacion.detener();
        }
        if (cliente != null) {
            cliente.cerrar();
        }
        preferencias(this).edit().putBoolean(CLAVE_ACTIVO, false).apply();
        iniciado = false;
        enEjecucion = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        if (avisarSesion) {
            Notification aviso = new NotificationCompat.Builder(this, CANAL)
                    .setSmallIcon(R.drawable.ic_nav_avisos)
                    .setContentTitle("Seguimiento detenido")
                    .setContentText("La sesión ha caducado. Abre la app e inicia sesión.")
                    .setAutoCancel(true)
                    .build();
            if (notificaciones != null) {
                notificaciones.notify(NOTIFICACION_ID + 1, aviso);
            }
        }
        stopSelf();
    }

    private void detenerTodo() {
        pararTodo(false);
    }

    private static String fechaUtc(long ms) {
        SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        formato.setTimeZone(TimeZone.getTimeZone("UTC"));
        return formato.format(new Date(ms));
    }
}
