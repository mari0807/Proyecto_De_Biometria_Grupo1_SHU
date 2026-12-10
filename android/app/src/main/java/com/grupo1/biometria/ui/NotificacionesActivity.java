package com.grupo1.biometria.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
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
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.ClienteNotificaciones;
import com.grupo1.biometria.data.Notificacion;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;

import java.util.List;

/**
 * Pantalla «Avisos» (H30): lista de notificaciones del usuario, borrado con
 * confirmación y formulario de dudas/incidencias.
 *
 * El correo y los avisos automáticos los genera el **servidor** (igual que la
 * web); la app solo consume `GET /api/notificaciones`, `DELETE /api/notificaciones`
 * y `POST /api/incidencias`.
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
        findViewById(R.id.avisos_incidencia).setOnClickListener(v -> abrirIncidencia());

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
     * notificacion: Notificacion --> marcar leida -->
     * --------------------
     */
    private void abrirNotificacion(Notificacion notificacion) {
        if (notificacion.isLeida()) {
            return;
        }
        cliente.marcarLeida(notificacion.getId(), new ClienteNotificaciones.AccionCallback() {
            /** -------------------- mensaje: Text --> () -------------------- */
            @Override
            public void onExito(String texto) {
                cargar();
            }

            /** -------------------- texto, noAutorizado --> () -------------------- */
            @Override
            public void onError(String texto, boolean noAutorizado) {
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irALogin();
                }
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

    /**
     * --------------------
     * () --> dialogo de incidencia --> POST /api/incidencias
     * --------------------
     */
    private void abrirIncidencia() {
        View formulario = LayoutInflater.from(this).inflate(R.layout.dialog_incidencia, null);
        TextInputLayout inputAsunto = formulario.findViewById(R.id.input_incidencia_asunto);
        TextInputLayout inputMensaje = formulario.findViewById(R.id.input_incidencia_mensaje);
        TextInputEditText asunto = formulario.findViewById(R.id.campo_incidencia_asunto);
        TextInputEditText cuerpo = formulario.findViewById(R.id.campo_incidencia_mensaje);
        TextView error = formulario.findViewById(R.id.incidencia_mensaje);

        AlertDialog dialogo = new AlertDialog.Builder(this)
                .setTitle(R.string.avisos_nueva_incidencia)
                .setView(formulario)
                .setNegativeButton(R.string.dialog_cancelar, null)
                .setPositiveButton(R.string.avisos_enviar, null)
                .create();

        dialogo.setOnShowListener(ignorado -> {
            android.widget.Button enviar = dialogo.getButton(AlertDialog.BUTTON_POSITIVE);
            enviar.setOnClickListener(v -> {
                String textoAsunto = asunto.getText() == null ? "" : asunto.getText().toString().trim();
                String textoCuerpo = cuerpo.getText() == null ? "" : cuerpo.getText().toString().trim();
                inputAsunto.setError(null);
                inputMensaje.setError(null);
                error.setVisibility(View.GONE);

                if (textoAsunto.isEmpty()) {
                    inputAsunto.setError(getString(R.string.error_campo_obligatorio));
                    return;
                }
                if (textoCuerpo.isEmpty()) {
                    inputMensaje.setError(getString(R.string.error_campo_obligatorio));
                    return;
                }

                enviar.setEnabled(false);
                cliente.crearIncidencia(textoAsunto, textoCuerpo, new ClienteNotificaciones.AccionCallback() {
                    /** -------------------- mensaje: Text --> () -------------------- */
                    @Override
                    public void onExito(String texto) {
                        dialogo.dismiss();
                        Toast.makeText(NotificacionesActivity.this, texto, Toast.LENGTH_SHORT).show();
                        cargar();
                    }

                    /** -------------------- texto, noAutorizado --> () -------------------- */
                    @Override
                    public void onError(String texto, boolean noAutorizado) {
                        enviar.setEnabled(true);
                        if (noAutorizado) {
                            dialogo.dismiss();
                            cerrarSesionLocal();
                            irALogin();
                            return;
                        }
                        error.setText(texto);
                        error.setVisibility(View.VISIBLE);
                    }
                });
            });
        });

        dialogo.show();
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
