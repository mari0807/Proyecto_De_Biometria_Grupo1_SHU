package com.grupo1.biometria.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.ClienteNotificaciones;
import com.grupo1.biometria.data.Notificacion;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;

import java.util.List;

/**
 * Pantalla «Avisos» (H30): bandeja de notificaciones del usuario y borrado
 * con confirmación.
 *
 * Las dudas/incidencias se envían desde Soporte (Comunicaciones). Aquí solo
 * se reciben avisos (mensaje nuevo, sensor, suscripción, etc.).
 *
 * Endpoints: `GET /api/notificaciones`, `POST /api/notificaciones/{id}/leida`,
 * `DELETE /api/notificaciones`.
 */
public class NotificacionesActivity extends AppCompatActivity {

    private AuthRepository repositorio;
    private ClienteNotificaciones cliente;
    private AdaptadorNotificaciones adaptador;

    private ProgressBar cargando;
    private TextView resumen;
    private TextView vacio;
    private TextView mensaje;
    private MaterialButton borrar;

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
            irALogin();
            return;
        }

        setContentView(R.layout.activity_notificaciones);

        View cabecera = findViewById(R.id.avisos_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        cargando = findViewById(R.id.avisos_cargando);
        resumen = findViewById(R.id.avisos_resumen);
        vacio = findViewById(R.id.avisos_vacio);
        mensaje = findViewById(R.id.avisos_mensaje);
        borrar = findViewById(R.id.avisos_borrar);

        RecyclerView lista = findViewById(R.id.avisos_lista);
        adaptador = new AdaptadorNotificaciones(this::abrirNotificacion);
        lista.setLayoutManager(new LinearLayoutManager(this));
        lista.setAdapter(adaptador);

        BottomNavigationView barra = findViewById(R.id.nav_barra);
        Navegacion.configurar(this, barra, R.id.nav_avisos);

        cliente = new ClienteNotificaciones(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        borrar.setOnClickListener(v -> confirmarBorrado());

        cargar();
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
        super.onDestroy();
    }

    /** -------------------- () --> GET /api/notificaciones -------------------- */
    private void cargar() {
        cargando.setVisibility(View.VISIBLE);
        mensaje.setVisibility(View.GONE);

        cliente.listar(new ClienteNotificaciones.ListadoCallback() {
            /** -------------------- lista, sin_leer --> () -------------------- */
            @Override
            public void onExito(List<Notificacion> notificaciones, int sinLeer) {
                cargando.setVisibility(View.GONE);
                adaptador.setNotificaciones(notificaciones);
                vacio.setVisibility(notificaciones.isEmpty() ? View.VISIBLE : View.GONE);
                borrar.setEnabled(!notificaciones.isEmpty());
                resumen.setText(sinLeer > 0
                        ? getString(R.string.avisos_sin_leer, sinLeer)
                        : getString(R.string.avisos_al_dia));
            }

            /** -------------------- texto, noAutorizado --> () -------------------- */
            @Override
            public void onError(String texto, boolean noAutorizado) {
                cargando.setVisibility(View.GONE);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irALogin();
                    return;
                }
                mensaje.setText(texto);
                mensaje.setVisibility(View.VISIBLE);
            }
        });
    }

    /**
     * --------------------
     * notificacion: Notificacion --> marcar leida + abrir mensaje si aplica -->
     * --------------------
     */
    private void abrirNotificacion(Notificacion notificacion) {
        Runnable irAlMensaje = () -> {
            String tipo = notificacion.getTipo() == null ? "" : notificacion.getTipo();
            boolean esMensaje = "mensaje".equals(tipo) || "incidencia".equals(tipo);
            if (!esMensaje) {
                cargar();
                return;
            }
            Intent intent;
            if (notificacion.getIdReferencia() > 0) {
                intent = new Intent(this, ChatActivity.class);
                intent.putExtra(ChatActivity.EXTRA_ID, notificacion.getIdReferencia());
                intent.putExtra(ChatActivity.EXTRA_ASUNTO, notificacion.getTitulo());
            } else {
                intent = new Intent(this, SoporteActivity.class);
            }
            startActivity(intent);
        };

        if (notificacion.isLeida()) {
            irAlMensaje.run();
            return;
        }
        cliente.marcarLeida(notificacion.getId(), new ClienteNotificaciones.AccionCallback() {
            /** -------------------- mensaje: Text --> () -------------------- */
            @Override
            public void onExito(String texto) {
                irAlMensaje.run();
            }

            /** -------------------- texto, noAutorizado --> () -------------------- */
            @Override
            public void onError(String texto, boolean noAutorizado) {
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irALogin();
                    return;
                }
                irAlMensaje.run();
            }
        });
    }

    /**
     * --------------------
     * () --> confirmar_borrado() --> DELETE /api/notificaciones
     * --------------------
     */
    private void confirmarBorrado() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.avisos_confirmar_borrar_titulo)
                .setMessage(R.string.avisos_confirmar_borrar_texto)
                .setPositiveButton(R.string.dialog_aceptar, (dialogo, cual) -> {
                    borrar.setEnabled(false);
                    cliente.borrarTodas(new ClienteNotificaciones.AccionCallback() {
                        /** -------------------- mensaje: Text --> () -------------------- */
                        @Override
                        public void onExito(String texto) {
                            Toast.makeText(NotificacionesActivity.this, texto, Toast.LENGTH_SHORT).show();
                            cargar();
                        }

                        /** -------------------- texto, noAutorizado --> () -------------------- */
                        @Override
                        public void onError(String texto, boolean noAutorizado) {
                            borrar.setEnabled(true);
                            if (noAutorizado) {
                                cerrarSesionLocal();
                                irALogin();
                                return;
                            }
                            Toast.makeText(NotificacionesActivity.this, texto, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton(R.string.dialog_cancelar, null)
                .show();
    }

    /** -------------------- () --> () -------------------- */
    private void cerrarSesionLocal() {
        SesionManager sesion = AuthRepositoryProvider.sesion();
        if (sesion != null) {
            sesion.cerrar();
        }
    }

    /** -------------------- () --> () -------------------- */
    private void irALogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }
}
