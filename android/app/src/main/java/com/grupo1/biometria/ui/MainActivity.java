package com.grupo1.biometria.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.content.Context;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.mapa.BuscadorUbicacion;
import com.grupo1.biometria.mapa.CalorOverlay;
import com.grupo1.biometria.mapa.GuiaCalidadDialog;
import com.grupo1.biometria.mapa.ClienteMapa;
import com.grupo1.biometria.mapa.DetalleZonaBottomSheet;
import com.grupo1.biometria.mapa.FiltrosMapa;
import com.grupo1.biometria.mapa.FiltrosMapaDialog;
import com.grupo1.biometria.mapa.Formato;
import com.grupo1.biometria.mapa.LeyendaView;
import com.grupo1.biometria.mapa.PosicionOverlay;
import com.grupo1.biometria.mapa.PuntosOverlay;
import com.grupo1.biometria.mapa.UbicacionUsuario;
import com.grupo1.biometria.mapa.model.PuntoMapa;
import com.grupo1.biometria.mapa.model.ZonaDetalle;
import com.grupo1.biometria.util.Rol;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Pantalla principal tras autenticarse con rol «usuario»: el mapa de calidad
 * del aire (H16, portado de la primera app del grupo) más el cierre de sesión.
 *
 * Flujo: `GET /api/mapa` con el token de la sesión; al tocar un nodo se abre
 * el detalle de zona (`GET /api/mapa/zona/{id}`) en un panel inferior. Si el
 * token ya no es válido (401) se limpia la sesión local y se vuelve al login.
 */
public class MainActivity extends AppCompatActivity implements DetalleZonaBottomSheet.Acciones {
    private static final double CENTRO_LATITUD = 38.9748;
    private static final double CENTRO_LONGITUD = -0.1745;
    private static final int ZOOM_INICIAL = 13;

    private MapView mapa;
    private CalorOverlay capaCalor;
    private PuntosOverlay capaPuntos;
    private LeyendaView leyenda;
    private TextView estado;
    private TextView actualizacion;
    private ProgressBar cargando;
    private Button reintentar;

    private AuthRepository repositorio;
    private ClienteMapa cliente;

    // H26-T1: ubicación del usuario
    private PosicionOverlay capaPosicion;
    private UbicacionUsuario ubicacion;
    private ActivityResultLauncher<String[]> permisosUbicacion;
    private final Handler manejador = new Handler(Looper.getMainLooper());
    private Runnable avisoSinUbicacion;
    private boolean escuchandoUbicacion;
    private boolean centradoInicial;

    // H36: búsqueda de ubicación (Nominatim)
    private BuscadorUbicacion buscador;
    private EditText buscarInput;
    private ImageButton buscarBoton;
    private ListView buscarSugerencias;
    private ArrayAdapter<String> buscarAdaptador;
    private final List<BuscadorUbicacion.Resultado> buscarResultados = new ArrayList<>();
    private int buscarSeq;

    // H32: filtros de datos y visibilidad de capas
    private FiltrosMapa filtros = FiltrosMapa.vacios();
    private FiltrosMapa.Capas capas = FiltrosMapa.capasPorDefecto();
    private List<PuntoMapa> puntosCargados = new ArrayList<>();
    private int cargarSeq;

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
        leyenda.setOnGuiaClickListener(() ->
                GuiaCalidadDialog.nuevaInstancia(null, false)
                        .show(getSupportFragmentManager(), "guia_calidad"));
        estado = findViewById(R.id.mapa_estado);
        actualizacion = findViewById(R.id.mapa_actualizacion);
        cargando = findViewById(R.id.mapa_cargando);
        reintentar = findViewById(R.id.mapa_reintentar);

        // La cabecera queda DEBAJO de la barra de estado (iconos de
        // notificaciones y cámara del móvil).
        View cabecera = findViewById(R.id.mapa_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        mapa.setTileSource(TileSourceFactory.DEFAULT_TILE_SOURCE);
        mapa.setMultiTouchControls(true);
        mapa.setMinZoomLevel(3.0);
        mapa.setMaxZoomLevel(19.0);
        mapa.getController().setZoom(ZOOM_INICIAL);
        mapa.getController().setCenter(new GeoPoint(CENTRO_LATITUD, CENTRO_LONGITUD));

        capaCalor = new CalorOverlay(this);
        capaPuntos = new PuntosOverlay(this, this::abrirDetalle);
        capaPosicion = new PosicionOverlay(this);
        mapa.getOverlays().add(capaCalor);
        mapa.getOverlays().add(capaPuntos);
        mapa.getOverlays().add(capaPosicion);

        configurarBuscador();

        // H26-T1: permiso de ubicación y botón «centrar en mí».
        ubicacion = new UbicacionUsuario(this);
        permisosUbicacion = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                resultado -> {
                    boolean concedido = false;
                    for (Boolean valor : resultado.values()) {
                        if (Boolean.TRUE.equals(valor)) {
                            concedido = true;
                        }
                    }
                    if (concedido) {
                        iniciarUbicacion(true);
                    } else {
                        mostrarAvisoSinPermiso();
                    }
                });
        findViewById(R.id.mapa_ubicacion).setOnClickListener(v -> centrarEnMi());

        // La URL base es la misma que usa el login (campo «Servidor»).
        cliente = new ClienteMapa(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        reintentar.setOnClickListener(v -> cargarPuntos());

        // Navegación inferior y acceso rápido al perfil desde la cabecera.
        BottomNavigationView barra = findViewById(R.id.nav_barra);
        Navegacion.configurar(this, barra, R.id.nav_mapa);
        findViewById(R.id.btn_perfil).setOnClickListener(v -> {
            startActivity(new Intent(this, PerfilActivity.class));
            finish();
        });

        MaterialButton botonSensor = findViewById(R.id.btn_mi_sensor);
        botonSensor.setOnClickListener(v -> startActivity(new Intent(this, MiSensorActivity.class)));
        findViewById(R.id.btn_filtros).setOnClickListener(v -> abrirFiltros());

        cargarPuntos();

        // Si ya hay permiso, se empieza a escuchar sin pedir nada al usuario.
        if (UbicacionUsuario.tienePermiso(this)) {
            iniciarUbicacion(false);
        }
    }

    /**
     * --------------------
     * centrar --> iniciar_ubicacion() -->
     * --------------------
     */
    private void iniciarUbicacion(boolean centrar) {
        if (ubicacion == null || !UbicacionUsuario.tienePermiso(this)) {
            return;
        }
        if (!UbicacionUsuario.ubicacionActivada(this)) {
            Toast.makeText(this, R.string.ubicacion_desactivada_texto, Toast.LENGTH_LONG).show();
            return;
        }
        if (centrar) {
            Toast.makeText(this, R.string.ubicacion_buscando, Toast.LENGTH_SHORT).show();
            programarAvisoSinUbicacion();
        }
        if (escuchandoUbicacion) {
            centrarEnPosicion();
            return;
        }

        escuchandoUbicacion = true;
        ubicacion.iniciar(new UbicacionUsuario.Escucha() {
            /** -------------------- lat, lon, precision --> () -------------------- */
            @Override
            public void onUbicacion(double latitud, double longitud, float precisionMetros) {
                capaPosicion.setUbicacion(latitud, longitud, precisionMetros);
                mapa.invalidate();
                cancelarAvisoSinUbicacion();
                if (!centradoInicial && centrar) {
                    centrarEnPosicion();
                    centradoInicial = true;
                }
            }

            /** -------------------- mensaje: Text --> () -------------------- */
            @Override
            public void onError(String mensaje) {
                cancelarAvisoSinUbicacion();
                Toast.makeText(MainActivity.this, mensaje, Toast.LENGTH_LONG).show();
            }
        });
    }

    /**
     * --------------------
     * () --> centrar_en_mi() -->
     * --------------------
     */
    private void centrarEnMi() {
        if (!UbicacionUsuario.tienePermiso(this)) {
            permisosUbicacion.launch(new String[]{
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION});
            return;
        }
        if (!escuchandoUbicacion) {
            iniciarUbicacion(true);
        } else {
            centrarEnPosicion();
            if (capaPosicion.getUbicacion() == null) {
                Toast.makeText(this, R.string.ubicacion_buscando, Toast.LENGTH_SHORT).show();
                programarAvisoSinUbicacion();
            }
        }
    }

    /** -------------------- () --> () -------------------- */
    private void centrarEnPosicion() {
        if (capaPosicion == null || capaPosicion.getUbicacion() == null || mapa == null) {
            return;
        }
        if (mapa.getZoomLevelDouble() < 15) {
            mapa.getController().setZoom(16.0);
        }
        mapa.getController().animateTo(capaPosicion.getUbicacion());
    }

    /** -------------------- () --> () -------------------- */
    private void programarAvisoSinUbicacion() {
        cancelarAvisoSinUbicacion();
        avisoSinUbicacion = () -> Toast.makeText(this, R.string.ubicacion_error, Toast.LENGTH_LONG).show();
        manejador.postDelayed(avisoSinUbicacion, 25000L);
    }

    /** -------------------- () --> () -------------------- */
    private void cancelarAvisoSinUbicacion() {
        if (avisoSinUbicacion != null) {
            manejador.removeCallbacks(avisoSinUbicacion);
            avisoSinUbicacion = null;
        }
    }

    /** -------------------- () --> aviso_sin_permiso() --> () -------------------- */
    private void mostrarAvisoSinPermiso() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.ubicacion_sin_permiso_titulo)
                .setMessage(R.string.ubicacion_sin_permiso_texto)
                .setPositiveButton(R.string.ubicacion_abrir_ajustes, (dialogo, cual) -> {
                    Intent ajustes = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(ajustes);
                })
                .setNegativeButton(R.string.dialog_cancelar, null)
                .show();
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
        // Al volver a la pantalla se reanuda la escucha si ya hay permiso.
        if (ubicacion != null && UbicacionUsuario.tienePermiso(this) && !escuchandoUbicacion) {
            iniciarUbicacion(false);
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
        // Se deja de escuchar la ubicación al salir de la pantalla (batería).
        if (ubicacion != null) {
            ubicacion.detener();
        }
        escuchandoUbicacion = false;
        cancelarAvisoSinUbicacion();
    }

    /**
     * --------------------
     * () --> () -->
     * --------------------
     */
    @Override
    protected void onDestroy() {
        if (cliente != null) {
            cliente.cerrar();
        }
        if (buscador != null) {
            buscador.cerrar();
        }
        if (ubicacion != null) {
            ubicacion.detener();
        }
        cancelarAvisoSinUbicacion();
        super.onDestroy();
    }

    /** -------------------- () --> configurar_buscador() -------------------- */
    private void configurarBuscador() {
        buscarInput = findViewById(R.id.mapa_buscar_input);
        buscarBoton = findViewById(R.id.mapa_buscar_btn);
        buscarSugerencias = findViewById(R.id.mapa_buscar_sugerencias);
        if (buscarInput == null || buscarBoton == null || buscarSugerencias == null) {
            return;
        }
        buscador = new BuscadorUbicacion();
        buscarAdaptador = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        buscarSugerencias.setAdapter(buscarAdaptador);
        buscarSugerencias.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= buscarResultados.size()) return;
            BuscadorUbicacion.Resultado elegido = buscarResultados.get(position);
            ocultarSugerenciasBusqueda();
            ocultarTecladoBusqueda();
            buscarInput.setText(elegido.nombre);
            buscarInput.setSelection(buscarInput.getText().length());
            centrarEnBusqueda(elegido.latitud, elegido.longitud, elegido.zoom);
        });

        buscarBoton.setOnClickListener(v -> ejecutarBusqueda());
        buscarInput.setOnEditorActionListener((v, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE || enter) {
                ejecutarBusqueda();
                return true;
            }
            return false;
        });
    }

    /** -------------------- () --> ejecutar_busqueda() -------------------- */
    private void ejecutarBusqueda() {
        if (buscador == null || buscarInput == null) return;
        String texto = String.valueOf(buscarInput.getText()).trim();
        if (texto.length() < 3) {
            ocultarSugerenciasBusqueda();
            Toast.makeText(this, R.string.mapa_buscar_min_chars, Toast.LENGTH_SHORT).show();
            return;
        }
        final int seq = ++buscarSeq;
        buscarBoton.setEnabled(false);
        ocultarTecladoBusqueda();
        buscador.buscar(texto, new BuscadorUbicacion.Callback() {
            @Override
            public void onExito(List<BuscadorUbicacion.Resultado> resultados) {
                if (seq != buscarSeq || isFinishing() || isDestroyed()) return;
                buscarBoton.setEnabled(true);
                if (resultados == null || resultados.isEmpty()) {
                    ocultarSugerenciasBusqueda();
                    Toast.makeText(MainActivity.this, R.string.mapa_buscar_sin_resultados, Toast.LENGTH_SHORT).show();
                    return;
                }
                mostrarSugerenciasBusqueda(resultados);
                if (resultados.size() == 1) {
                    BuscadorUbicacion.Resultado unico = resultados.get(0);
                    ocultarSugerenciasBusqueda();
                    buscarInput.setText(unico.nombre);
                    buscarInput.setSelection(buscarInput.getText().length());
                    centrarEnBusqueda(unico.latitud, unico.longitud, unico.zoom);
                }
            }

            @Override
            public void onError(String mensaje) {
                if (seq != buscarSeq || isFinishing() || isDestroyed()) return;
                buscarBoton.setEnabled(true);
                ocultarSugerenciasBusqueda();
                Toast.makeText(MainActivity.this,
                        mensaje == null || mensaje.trim().isEmpty() ? getString(R.string.mapa_buscar_error) : mensaje,
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** -------------------- resultados: [ Resultado ] --> mostrar_sugerencias_busqueda() -------------------- */
    private void mostrarSugerenciasBusqueda(List<BuscadorUbicacion.Resultado> resultados) {
        buscarResultados.clear();
        buscarResultados.addAll(resultados);
        buscarAdaptador.clear();
        for (BuscadorUbicacion.Resultado r : resultados) {
            buscarAdaptador.add(r.nombre);
        }
        buscarAdaptador.notifyDataSetChanged();
        buscarSugerencias.setVisibility(View.VISIBLE);
    }

    /** -------------------- () --> ocultar_sugerencias_busqueda() -------------------- */
    private void ocultarSugerenciasBusqueda() {
        if (buscarSugerencias == null) return;
        buscarResultados.clear();
        if (buscarAdaptador != null) {
            buscarAdaptador.clear();
            buscarAdaptador.notifyDataSetChanged();
        }
        buscarSugerencias.setVisibility(View.GONE);
    }

    /** -------------------- lat: R, lon: R, zoom: N --> centrar_en_busqueda() -------------------- */
    private void centrarEnBusqueda(double latitud, double longitud, double zoom) {
        if (mapa == null) return;
        if (zoom > 0) {
            mapa.getController().setZoom(zoom);
        }
        mapa.getController().animateTo(new GeoPoint(latitud, longitud));
    }

    /** -------------------- () --> ocultar_teclado_busqueda() -------------------- */
    private void ocultarTecladoBusqueda() {
        if (buscarInput == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(buscarInput.getWindowToken(), 0);
        }
    }

    /** -------------------- () --> FiltrosMapaDialog -------------------- */
    private void abrirFiltros() {
        FiltrosMapaDialog dialogo = FiltrosMapaDialog.nuevaInstancia(filtros, capas);
        dialogo.setOnFiltrosAplicados((nuevosFiltros, nuevasCapas) -> {
            filtros = nuevosFiltros;
            capas = nuevasCapas;
            cargarPuntos();
        });
        dialogo.show(getSupportFragmentManager(), "filtros_mapa");
    }

    /** -------------------- () --> GET /api/mapa -------------------- */
    private void cargarPuntos() {
        int seq = ++cargarSeq;
        estado.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        cargando.setVisibility(View.VISIBLE);

        cliente.puntos(filtros, new ClienteMapa.PuntosCallback() {
            /** -------------------- puntos: [ PuntoMapa ] --> () -------------------- */
            @Override
            public void onExito(List<PuntoMapa> puntos) {
                if (seq != cargarSeq || isFinishing() || isDestroyed()) return;
                cargando.setVisibility(View.GONE);
                puntosCargados = puntos == null ? new ArrayList<>() : new ArrayList<>(puntos);
                aplicarCapas();
            }

            /** -------------------- mensaje:Text, noAutorizado:B --> () -------------------- */
            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                if (seq != cargarSeq || isFinishing() || isDestroyed()) return;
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

    /** -------------------- () --> () -------------------- */
    private void aplicarCapas() {
        FiltrosMapa.ResultadoCapas resultado = FiltrosMapa.separarCapas(puntosCargados, capas);
        capaCalor.setPuntos(resultado.calor);
        capaPuntos.setPuntos(resultado.marcadores);
        boolean hayOficiales = false;
        for (PuntoMapa punto : resultado.marcadores) {
            if (FiltrosMapa.esOficial(punto)) {
                hayOficiales = true;
                break;
            }
        }
        leyenda.actualizar(resultado.visibles, hayOficiales);
        mapa.invalidate();

        if (resultado.visibles.isEmpty()) {
            estado.setText(R.string.filtros_sin_datos);
            estado.setVisibility(View.VISIBLE);
            reintentar.setVisibility(View.GONE);
            actualizacion.setText("● Sin datos");
            return;
        }
        estado.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        String ultima = Formato.maximaFecha(resultado.visibles);
        actualizacion.setText(ultima == null
                ? "● Sin datos"
                : "● Última actualización: " + Formato.fecha(ultima));
    }

    /** -------------------- punto: PuntoMapa --> detalle según origen -------------------- */
    private void abrirDetalle(com.grupo1.biometria.mapa.model.PuntoMapa punto) {
        if (punto.esOficial()) {
            abrirDetalleEstacion(punto.getIdEstacion());
        } else {
            abrirDetalle(punto.getIdNodo());
        }
    }

    /** -------------------- idEstacion:N --> GET /api/mapa/estacion/{id} -------------------- */
    private void abrirDetalleEstacion(int idEstacion) {
        cargando.setVisibility(View.VISIBLE);
        cliente.estacion(idEstacion, new ClienteMapa.ZonaCallback() {
            @Override
            public void onExito(ZonaDetalle zona) {
                cargando.setVisibility(View.GONE);
                DetalleZonaBottomSheet.nuevaInstancia(zona)
                        .show(getSupportFragmentManager(), "detalle_zona");
            }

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

    /**
     * --------------------
     * idNodo: N --> refrescar_zona() -->
     * --------------------
     *
     * Botón «Actualizar» del panel: cierra el detalle y vuelve a pedir la zona.
     */
    @Override
    public void refrescarZona(int idNodo) {
        Fragment actual = getSupportFragmentManager().findFragmentByTag("detalle_zona");
        if (actual instanceof DialogFragment) {
            ((DialogFragment) actual).dismiss();
        }
        abrirDetalle(idNodo);
    }

    @Override
    public void refrescarEstacion(int idEstacion) {
        Fragment actual = getSupportFragmentManager().findFragmentByTag("detalle_zona");
        if (actual instanceof DialogFragment) {
            ((DialogFragment) actual).dismiss();
        }
        abrirDetalleEstacion(idEstacion);
    }

    /** -------------------- mensaje:Text --> () -------------------- */
    private void mostrarEstado(String mensaje) {        estado.setText(mensaje);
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
}
