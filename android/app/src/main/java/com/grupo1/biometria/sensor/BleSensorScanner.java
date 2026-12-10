package com.grupo1.biometria.sensor;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * --------------------
 * CD: BleSensorScanner = ( iniciar(), detener(), estaEscaneando() --> B )
 * CC: H19. Busca beacons iBeacon (UUID + major) durante unos segundos y
 *     entrega la lista sin duplicados, quedándose con el RSSI más fuerte.
 * GR: Scanner en un hilo del sistema; los callbacks se entregan en el principal.
 * --------------------
 */
public final class BleSensorScanner {
    public interface Callback {
        void onResultados(List<SensorBle> sensores);

        void onError(String mensaje);
    }

    private static final long DURACION_MS = 10000L;

    private final Context contexto;
    private final Callback callback;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final Map<String, SensorBle> encontrados = new LinkedHashMap<>();

    private BluetoothLeScanner scanner;
    private boolean escaneando;
    private final Runnable fin;

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int tipo, ScanResult resultado) {
            SensorBle sensor = convertir(resultado);
            if (sensor == null) {
                return;
            }
            android.util.Log.d("BleSensor", "Beacon " + sensor.getUuid()
                    + " major " + sensor.getMajor() + " rssi " + sensor.getRssi());
            SensorBle previo = encontrados.get(sensor.clave());
            if (previo == null || sensor.getRssi() > previo.getRssi()) {
                encontrados.put(sensor.clave(), sensor);
            }
        }

        @Override
        public void onScanFailed(int codigo) {
            detener();
            principal.post(() -> callback.onError(
                    "No se ha podido iniciar el escaneo Bluetooth (" + codigo + ")."));
        }
    };

    public BleSensorScanner(Context contexto, Callback callback) {
        this.contexto = contexto.getApplicationContext();
        this.callback = callback;
        this.fin = () -> {
            detener();
            callback.onResultados(new ArrayList<>(encontrados.values()));
        };
    }

    /** -------------------- () --> iniciar_escaneo() -------------------- */
    public void iniciar() {
        if (escaneando) {
            return;
        }
        encontrados.clear();

        BluetoothManager gestor = (BluetoothManager) contexto.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adaptador = gestor == null ? null : gestor.getAdapter();
        if (adaptador == null
                || !contexto.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            principal.post(() -> callback.onError("Este dispositivo no tiene Bluetooth LE."));
            return;
        }
        if (!adaptador.isEnabled()) {
            principal.post(() -> callback.onError("Activa Bluetooth para buscar tu sensor."));
            return;
        }

        scanner = adaptador.getBluetoothLeScanner();
        if (scanner == null) {
            principal.post(() -> callback.onError("No se ha podido acceder al escáner Bluetooth."));
            return;
        }

        ScanFilter filtro = new ScanFilter.Builder()
                .setManufacturerData(
                        IBeaconParser.APPLE_MANUFACTURER_ID,
                        new byte[]{0x02, 0x15},
                        new byte[]{(byte) 0xFF, (byte) 0xFF})
                .build();
        ScanSettings ajustes = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();

        try {
            scanner.startScan(Collections.singletonList(filtro), ajustes, scanCallback);
        } catch (SecurityException e) {
            principal.post(() -> callback.onError("Necesitamos permiso de Bluetooth para buscar tu sensor."));
            return;
        }

        escaneando = true;
        principal.postDelayed(fin, DURACION_MS);
    }

    /** -------------------- () --> detener_escaneo() -------------------- */
    public void detener() {
        principal.removeCallbacks(fin);
        if (escaneando && scanner != null) {
            try {
                scanner.stopScan(scanCallback);
            } catch (SecurityException ignored) {
                // Sin permiso ya no hay nada que detener.
            }
        }
        escaneando = false;
    }

    public boolean estaEscaneando() {
        return escaneando;
    }

    /** -------------------- resultado: ScanResult --> sensor: SensorBle|NULL -------------------- */
    private static SensorBle convertir(ScanResult resultado) {
        if (resultado == null || resultado.getScanRecord() == null) {
            return null;
        }
        SparseArray<byte[]> fabricante = resultado.getScanRecord().getManufacturerSpecificData();
        if (fabricante == null) {
            return null;
        }
        IBeaconParser.Datos beacon = IBeaconParser.parse(
                fabricante.get(IBeaconParser.APPLE_MANUFACTURER_ID));
        if (beacon == null) {
            return null;
        }

        String nombre = "";
        try {
            nombre = resultado.getDevice().getName();
        } catch (SecurityException ignored) {
            // Sin BLUETOOTH_CONNECT el nombre puede no estar disponible.
        }
        String direccion = resultado.getDevice().getAddress();

        return new SensorBle(
                beacon.uuid,
                beacon.major,
                beacon.minor,
                nombre,
                direccion,
                resultado.getRssi());
    }
}
