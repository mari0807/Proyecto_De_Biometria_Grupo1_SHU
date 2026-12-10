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
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.ClienteComunicaciones;
import com.grupo1.biometria.data.Conversacion;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;

import java.util.List;

/**
 * Pantalla «Soporte» (H31): consultas de soporte del usuario o, si eres
 * administrador, todas las recibidas. Permite abrir una nueva consulta.
 */
public class SoporteActivity extends AppCompatActivity {

    private AuthRepository repositorio;
    private ClienteComunicaciones cliente;
    private AdaptadorConversaciones adaptador;

    private ProgressBar cargando;
    private TextView vacio;
    private TextView mensaje;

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

        setContentView(R.layout.activity_soporte);

        View cabecera = findViewById(R.id.soporte_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        cargando = findViewById(R.id.soporte_cargando);
        vacio = findViewById(R.id.soporte_vacio);
        mensaje = findViewById(R.id.soporte_mensaje);

        RecyclerView lista = findViewById(R.id.soporte_lista);
        adaptador = new AdaptadorConversaciones(this::abrirChat);
        lista.setLayoutManager(new LinearLayoutManager(this));
        lista.setAdapter(adaptador);

        BottomNavigationView barra = findViewById(R.id.nav_barra);
        Navegacion.configurar(this, barra, R.id.nav_soporte);

        cliente = new ClienteComunicaciones(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        findViewById(R.id.soporte_nueva).setOnClickListener(v -> abrirNuevaConsulta());

        cargar();
    }

    /**
     * --------------------
     * () --> () -->
     * --------------------
     */
    @Override
    protected void onResume() {
        super.onResume();
        // Al volver del chat se refrescan estado y último mensaje.
        if (cliente != null) {
            cargar();
        }
    }

    /**
     * --------------------
     * () --> () -->
     * --------------------
     */
    @Override
    protected void onDestroy() {
        if (cliente != null) {
            cliente.cerrarCliente();
        }
        super.onDestroy();
    }

    /** -------------------- () --> GET /api/comunicaciones -------------------- */
    private void cargar() {
        cargando.setVisibility(View.VISIBLE);
        mensaje.setVisibility(View.GONE);

        cliente.listar(new ClienteComunicaciones.ListaCallback() {
            /** -------------------- conversaciones --> () -------------------- */
            @Override
            public void onExito(List<Conversacion> conversaciones) {
                cargando.setVisibility(View.GONE);
                adaptador.setConversaciones(conversaciones);
                vacio.setVisibility(conversaciones.isEmpty() ? View.VISIBLE : View.GONE);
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

    /** -------------------- conversacion: Conversacion --> ChatActivity -------------------- */
    private void abrirChat(Conversacion conversacion) {
        Intent intent = new Intent(this, ChatActivity.class);
        intent.putExtra(ChatActivity.EXTRA_ID, conversacion.getId());
        intent.putExtra(ChatActivity.EXTRA_ASUNTO, conversacion.getAsunto());
        startActivity(intent);
    }

    /**
     * --------------------
     * () --> dialogo de nueva consulta --> POST /api/comunicaciones
     * --------------------
     */
    private void abrirNuevaConsulta() {
        View formulario = LayoutInflater.from(this).inflate(R.layout.dialog_incidencia, null);
        TextInputLayout inputAsunto = formulario.findViewById(R.id.input_incidencia_asunto);
        TextInputLayout inputMensaje = formulario.findViewById(R.id.input_incidencia_mensaje);
        TextInputEditText asunto = formulario.findViewById(R.id.campo_incidencia_asunto);
        TextInputEditText cuerpo = formulario.findViewById(R.id.campo_incidencia_mensaje);
        TextView error = formulario.findViewById(R.id.incidencia_mensaje);

        AlertDialog dialogo = new AlertDialog.Builder(this)
                .setTitle(R.string.soporte_nueva)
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
                cliente.crear(textoAsunto, textoCuerpo, new ClienteComunicaciones.CrearCallback() {
                    /** -------------------- id, mensaje --> () -------------------- */
                    @Override
                    public void onExito(int idConversacion, String textoOk) {
                        dialogo.dismiss();
                        Toast.makeText(SoporteActivity.this, textoOk, Toast.LENGTH_SHORT).show();
                        cargar();
                        if (idConversacion > 0) {
                            Intent intent = new Intent(SoporteActivity.this, ChatActivity.class);
                            intent.putExtra(ChatActivity.EXTRA_ID, idConversacion);
                            intent.putExtra(ChatActivity.EXTRA_ASUNTO, textoAsunto);
                            startActivity(intent);
                        }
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
