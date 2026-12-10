package com.grupo1.biometria.mapa;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;

import androidx.core.content.ContextCompat;

/**
 * --------------------
 * CD: UbicacionUsuario = ( iniciar(escucha) --> (), detener() --> () )
 * CC: H26-T1. Usa LocationManager del sistema (sin Google Play Services).
 * GR: Los callbacks llegan en el hilo principal; se pide GPS y red a la vez.
 * --------------------
 */
public final class UbicacionUsuario {

    public interface Escucha {
        void onUbicacion(double latitud, double longitud, float precisionMetros);

        void onError(String mensaje);
    }

    private final Context contexto;
    private final LocationManager gestor;
    private LocationListener escuchaSistema;
    private Escucha escucha;

    /** -------------------- contexto --> UbicacionUsuario -------------------- */
    public UbicacionUsuario(Context contexto) {
        this.contexto = contexto.getApplicationContext();
        this.gestor = (LocationManager) contexto.getSystemService(Context.LOCATION_SERVICE);
    }

    /** -------------------- contexto --> tiene_permiso: B -------------------- */
    public static boolean tienePermiso(Context contexto) {
        return ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** -------------------- contexto --> gps_activo: B -------------------- */
    public static boolean ubicacionActivada(Context contexto) {
        LocationManager g = (LocationManager) contexto.getSystemService(Context.LOCATION_SERVICE);
        if (g == null) {
            return false;
        }
        try {
            return g.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || g.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * --------------------
     * escucha --> iniciar() -->
     * --------------------
     *
     * Registra GPS (preciso) y red (rápido en interior). Si ya hay una última
     * posición conocida se entrega de inmediato para centrar sin esperar.
     */
    public void iniciar(Escucha escucha) {
        this.escucha = escucha;
        if (!tienePermiso(contexto) || gestor == null) {
            return;
        }

        // Última posición conocida: evita esperar al primer fix real.
        for (String proveedor : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                if (!gestor.isProviderEnabled(proveedor)) {
                    continue;
                }
                Location ultima = gestor.getLastKnownLocation(proveedor);
                if (ultima != null) {
                    entrega(ultima);
                    break;
                }
            } catch (SecurityException | IllegalArgumentException e) {
                // Sin permiso o proveedor no disponible: se ignora.
            }
        }

        escuchaSistema = new LocationListener() {
            @Override
            public void onLocationChanged(Location ubicacion) {
                entrega(ubicacion);
            }

            @Override
            public void onProviderEnabled(String proveedor) {
                // No hace falta hacer nada: llegará la próxima posición.
            }

            @Override
            public void onProviderDisabled(String proveedor) {
                // Si se apaga el último proveedor, se avisa al usuario.
                if (!ubicacionActivada(contexto) && escucha != null) {
                    escucha.onError("La ubicación está desactivada en el móvil.");
                }
            }

            @Override
            public void onStatusChanged(String proveedor, int estado, Bundle extras) {
                // Método obsoleto desde API 29; no se usa.
            }
        };

        try {
            if (gestor.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                gestor.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 3f,
                        escuchaSistema, Looper.getMainLooper());
            }
            if (gestor.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                gestor.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 10f,
                        escuchaSistema, Looper.getMainLooper());
            }
        } catch (SecurityException e) {
            if (escucha != null) {
                escucha.onError("No hay permiso para usar la ubicación.");
            }
        } catch (IllegalArgumentException e) {
            if (escucha != null) {
                escucha.onError("El móvil no ofrece proveedores de ubicación.");
            }
        }
    }

    /** -------------------- () --> detener() -------------------- */
    public void detener() {
        if (gestor != null && escuchaSistema != null) {
            try {
                gestor.removeUpdates(escuchaSistema);
            } catch (SecurityException e) {
                // Sin permiso: no había nada registrado.
            }
        }
        escuchaSistema = null;
        escucha = null;
    }

    /** -------------------- ubicacion --> entrega() -------------------- */
    private void entrega(Location ubicacion) {
        if (escucha != null && ubicacion != null) {
            escucha.onUbicacion(ubicacion.getLatitude(), ubicacion.getLongitude(),
                    Math.max(0f, ubicacion.getAccuracy()));
        }
    }
}
