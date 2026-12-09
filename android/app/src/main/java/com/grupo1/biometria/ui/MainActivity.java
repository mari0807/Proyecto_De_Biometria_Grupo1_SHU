package com.grupo1.biometria.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.mapa.CalorOverlay;
import com.grupo1.biometria.mapa.ClienteMapa;
import com.grupo1.biometria.mapa.DetalleZonaBottomSheet;
import com.grupo1.biometria.mapa.Formato;
import com.grupo1.biometria.mapa.LeyendaView;
import com.grupo1.biometria.mapa.PuntosOverlay;
import com.grupo1.biometria.mapa.UbicacionOverlay;
import com.grupo1.biometria.mapa.model.PuntoMapa;
import com.grupo1.biometria.mapa.model.ZonaDetalle;
import com.grupo1.biometria.util.Rol;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

import java.io.File;
import java.util.List;

/**
 * Pantalla principal tras autenticarse con rol «usuario»: el mapa de calidad
 * del aire (H16, portado de la primera app del grupo) más el cierre de sesión.
 *
 * Flujo: `GET /api/mapa` con el token de la sesión; al tocar un nodo se abre
 * el detalle de zona (`GET /api/mapa/zona/{id}`) en un panel inferior. Si el
 * token ya no es válido (401) se limpia la sesión local y se vuelve al login.
 */
public class MainActivity extends AppCompatActivity {
    private static final double CENTRO_LATITUD = 38.9748;
    private static final double CENTRO_LONGITUD = -0.1745;
    private static final int ZOOM_INICIAL = 13;
    private static final double ZOOM_UBICACION = 16d;
    private static final double DISTANCIA_RECENTRAR_M = 50d;
    private static final int CODIGO_UBICACION = 31;

    private MapView mapa;
    private CalorOverlay capaCalor;
    private PuntosOverlay capaPuntos;
    private UbicacionOverlay capaUbicacion;
    private LeyendaView leyenda;
    private TextView estado;
    private TextView actualizacion;
    private ProgressBar cargando;
    private Button reintentar;
    private MaterialButton botonUbicacion;

    private AuthRepository repositorio;
    private ClienteMapa cliente;
    private LocationManager gestorUbicacion;
    private LocationListener oyenteUbicacion;
    private boolean siguiendoUbicacion;
    private boolean centrarSolicitado;

    /**
     * --------------------
     * savedInstanceState: Text? --> onCreate() -->
     * --------------------
     */
    @Override
    protected void onCreate(Bundle savedInstanceStateGuardado) {
        super.onCreate(savedInstanceStateGuardado);
        configurarOsmdroid();

        repositorio = AuthRepositoryProvider.obtener(this);

        // Sin sesión no se puede entrar aquí: se vuelve al inicio de sesión.
        if (!repositorio.haySesion()) {
            volverALogin();
            return;
        }
        // Un administrador nunca debe caer en la pantalla de usuario normal.
        if (Rol.esAdmin(repositorio.usuario())) {
            startActivity(new Intent(this, AdminActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);

        mapa = findViewById(R.id.mapa);
        leyenda = findViewById(R.id.mapa_leyenda);
        estado = findViewById(R.id.mapa_estado);
        actualizacion = findViewById(R.id.mapa_actualizacion);
        cargando = findViewById(R.id.mapa_cargando);
        reintentar = findViewById(R.id.mapa_reintentar);

        // La cabecera queda DEBAJO de la barra de estado (iconos de
        // notificaciones y cámara del móvil): se aplica como padding el alto
        // real que informe el sistema en cada dispositivo.
        View cabecera = findViewById(R.id.mapa_cabecera);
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

        mapa.setTileSource(TileSourceFactory.DEFAULT_TILE_SOURCE);
        mapa.setMultiTouchControls(true);
        mapa.setMinZoomLevel(3.0);
        mapa.setMaxZoomLevel(19.0);
        mapa.getController().setZoom(ZOOM_INICIAL);
        mapa.getController().setCenter(new GeoPoint(CENTRO_LATITUD, CENTRO_LONGITUD));

        capaCalor = new CalorOverlay(this);
        capaPuntos = new PuntosOverlay(this, punto -> abrirDetalle(punto.getIdNodo()));
        capaUbicacion = new UbicacionOverlay(this);
        mapa.getOverlays().add(capaCalor);
        mapa.getOverlays().add(capaPuntos);
        mapa.getOverlays().add(capaUbicacion);

        // La URL base es la misma que usa el login (campo «Servidor»).
        cliente = new ClienteMapa(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        reintentar.setOnClickListener(v -> cargarPuntos());
        botonUbicacion = findViewById(R.id.btn_ubicacion);
        botonUbicacion.setOnClickListener(v -> situarme());
        gestorUbicacion = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        oyenteUbicacion = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                actualizarUbicacion(location);
            }

            @Override
            public void onProviderEnabled(String proveedor) {
            }

            @Override
            public void onProviderDisabled(String proveedor) {
            }

            @Override
            public void onStatusChanged(String proveedor, int estado, Bundle extras) {
            }
        };

        MaterialButton botonSensor = findViewById(R.id.btn_mi_sensor);
        botonSensor.setOnClickListener(v -> startActivity(new Intent(this, MiSensorActivity.class)));

        MaterialButton botonRecorridos = findViewById(R.id.btn_recorridos);
        botonRecorridos.setOnClickListener(v -> startActivity(new Intent(this, RecorridosActivity.class)));

        MaterialButton botonLogout = findViewById(R.id.btn_logout);
        botonLogout.setOnClickListener(v -> {
            botonLogout.setEnabled(false);
            // La sesión local ya se borra en el repositorio; el callback solo
            // sirve para volver cuando termine la petición (o falle la red).
            repositorio.cerrarSesion(respuesta -> volverALogin());
        });

        cargarPuntos();
        situarme();
    }

    /** -------------------- () --> () -------------------- */
    private void situarme() {
        if (!tienePermisoUbicacion()) {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    CODIGO_UBICACION);
            return;
        }
        siguiendoUbicacion = true;
        centrarSolicitado = true;
        GeoPoint conocido = ultimaUbicacionConocida();
        if (conocido != null) {
            actualizarUbicacion(conocido);
        } else {
            Toast.makeText(this, R.string.ubicacion_obteniendo, Toast.LENGTH_SHORT).show();
        }
        comenzarUbicacion();
    }

    /** -------------------- () --> tienePermiso:B -------------------- */
    private boolean tienePermisoUbicacion() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** -------------------- () --> () -------------------- */
    private void comenzarUbicacion() {
        if (!tienePermisoUbicacion() || gestorUbicacion == null) {
            return;
        }
        String proveedor = gestorUbicacion.getBestProvider(new Criteria(), true);
        if (proveedor == null) {
            Toast.makeText(this, R.string.ubicacion_sin_servicio, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            gestorUbicacion.requestLocationUpdates(proveedor, 5000L, 10f, oyenteUbicacion, getMainLooper());
        } catch (SecurityException e) {
            Toast.makeText(this, R.string.ubicacion_permiso_denegado, Toast.LENGTH_LONG).show();
        } catch (IllegalArgumentException e) {
            Toast.makeText(this, R.string.ubicacion_no_disponible, Toast.LENGTH_LONG).show();
        }
    }

    /** -------------------- () --> punto:GeoPoint? -------------------- */
    @SuppressLint("MissingPermission")
    private GeoPoint ultimaUbicacionConocida() {
        if (gestorUbicacion == null || !tienePermisoUbicacion()) {
            return null;
        }
        Location mejor = null;
        for (String proveedor : gestorUbicacion.getProviders(true)) {
            Location candidata = gestorUbicacion.getLastKnownLocation(proveedor);
            if (candidata != null && (mejor == null || candidata.getTime() > mejor.getTime())) {
                mejor = candidata;
            }
        }
        return mejor == null ? null : new GeoPoint(mejor.getLatitude(), mejor.getLongitude());
    }

    /** -------------------- location: Location --> () -------------------- */
    private void actualizarUbicacion(Location location) {
        actualizarUbicacion(new GeoPoint(location.getLatitude(), location.getLongitude()));
    }

    /** -------------------- punto: GeoPoint --> () -------------------- */
    private void actualizarUbicacion(GeoPoint punto) {
        if (mapa == null || capaUbicacion == null) {
            return;
        }
        capaUbicacion.setPunto(punto);
        mapa.invalidate();
        GeoPoint centro = (GeoPoint) mapa.getMapCenter();
        double distancia = centro.distanceToAsDouble(punto);
        if (centrarSolicitado || !siguiendoUbicacion || distancia > DISTANCIA_RECENTRAR_M) {
            centrarSolicitado = false;
            siguiendoUbicacion = true;
            mapa.getController().animateTo(punto);
            mapa.getController().setZoom(ZOOM_UBICACION);
        }
    }

    /** -------------------- codigo:N, permisos:[Text], resultados:[N] --> () -------------------- */
    @Override
    public void onRequestPermissionsResult(int codigo, String[] permisos, int[] resultados) {
        super.onRequestPermissionsResult(codigo, permisos, resultados);
        if (codigo != CODIGO_UBICACION) {
            return;
        }
        boolean concedido = false;
        for (int resultado : resultados) {
            concedido = concedido || resultado == PackageManager.PERMISSION_GRANTED;
        }
        if (concedido) {
            situarme();
        } else {
            Toast.makeText(this, R.string.ubicacion_permiso_denegado, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * --------------------
     * () --> () -->
     * --------------------
     */
    @Override
    protected void onResume() {
        super.onResume();
        if (mapa != null) {
            mapa.onResume();
        }
    }

    /**
     * --------------------
     * () --> () -->
     * --------------------
     */
    @Override
    protected void onPause() {
        super.onPause();
        if (mapa != null) {
            mapa.onPause();
        }
    }

    /**
     * --------------------
     * () --> () -->
     * --------------------
     */
    @Override
    protected void onDestroy() {
        if (gestorUbicacion != null && oyenteUbicacion != null) {
            gestorUbicacion.removeUpdates(oyenteUbicacion);
        }
        if (cliente != null) {
            cliente.cerrar();
        }
        super.onDestroy();
    }

    /** -------------------- () --> GET /api/mapa -------------------- */
    private void cargarPuntos() {
        estado.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        cargando.setVisibility(View.VISIBLE);

        cliente.puntos(new ClienteMapa.PuntosCallback() {
            /** -------------------- puntos: [ PuntoMapa ] --> () -------------------- */
            @Override
            public void onExito(List<PuntoMapa> puntos) {
                cargando.setVisibility(View.GONE);
                capaCalor.setPuntos(puntos);
                capaPuntos.setPuntos(puntos);
                leyenda.actualizarColores(puntos);
                mapa.invalidate();

                if (puntos.isEmpty()) {
                    mostrarEstado("No hay datos disponibles en este momento.");
                    actualizacion.setText("● Sin datos");
                    return;
                }
                String ultima = Formato.maximaFecha(puntos);
                actualizacion.setText(ultima == null
                        ? "● Sin datos"
                        : "● Última actualización: " + Formato.fecha(ultima));
            }

            /** -------------------- mensaje:Text, noAutorizado:B --> () -------------------- */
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

    /** -------------------- idNodo:N --> GET /api/mapa/zona/{id} -------------------- */
    private void abrirDetalle(int idNodo) {
        cargando.setVisibility(View.VISIBLE);
        cliente.zona(idNodo, new ClienteMapa.ZonaCallback() {
            /** -------------------- zona: ZonaDetalle --> () -------------------- */
            @Override
            public void onExito(ZonaDetalle zona) {
                cargando.setVisibility(View.GONE);
                DetalleZonaBottomSheet.nuevaInstancia(zona)
                        .show(getSupportFragmentManager(), "detalle_zona");
            }

            /** -------------------- mensaje:Text, noAutorizado:B --> () -------------------- */
            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                cargando.setVisibility(View.GONE);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    volverALogin();
                    return;
                }
                Toast.makeText(MainActivity.this, mensaje, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** -------------------- mensaje:Text --> () -------------------- */
    private void mostrarEstado(String mensaje) {
        estado.setText(mensaje);
        estado.setVisibility(View.VISIBLE);
        reintentar.setVisibility(View.VISIBLE);
    }

    /**
     * --------------------
     * token_invalido() --> borrar_sesion_local() -->
     * --------------------
     *
     * Al recibir 401 del mapa el token ya no es válido (caducó o se revocó):
     * no tiene sentido avisar al servidor con él; se limpia la sesión local.
     */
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

    /**
     * --------------------
     * () --> configurar_cache_osmdroid() -->
     * --------------------
     *
     * Teselas en la caché privada de la app y User-Agent propio, igual que
     * hacía la primera app del mapa.
     */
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
}
