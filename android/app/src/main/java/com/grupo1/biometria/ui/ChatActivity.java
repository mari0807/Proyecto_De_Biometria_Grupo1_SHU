package com.grupo1.biometria.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.ClienteComunicaciones;
import com.grupo1.biometria.data.Conversacion;
import com.grupo1.biometria.data.Mensaje;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;

import java.util.List;

/**
 * Chat de una consulta de soporte (H31): historial de mensajes, envío y cierre
 * con confirmación. El usuario ve las suyas y el administrador todas.
 */
public class ChatActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "id_conversacion";
    public static final String EXTRA_ASUNTO = "asunto";

    private int idConversacion;
    private ClienteComunicaciones cliente;
    private AdaptadorMensajes adaptador;

    private TextView asunto;
    private TextView estado;
    private TextView cerradaAviso;
    private View entrada;
    private TextInputEditText texto;
    private MaterialButton enviar;
    private MaterialButton cerrar;
    private RecyclerView lista;

    /**
     * --------------------
     * savedInstanceState: Text? --> onCreate() -->
     * --------------------
     */
    @Override
    protected void onCreate(Bundle savedInstanceStateGuardado) {
        super.onCreate(savedInstanceStateGuardado);

        AuthRepository repositorio = AuthRepositoryProvider.obtener(this);
        if (!repositorio.haySesion()) {
            irALogin();
            return;
        }
        idConversacion = getIntent().getIntExtra(EXTRA_ID, 0);
        if (idConversacion <= 0) {
            finish();
            return;
        }

        setContentView(R.layout.activity_chat);

        View cabecera = findViewById(R.id.chat_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        asunto = findViewById(R.id.chat_asunto);
        estado = findViewById(R.id.chat_estado);
        cerradaAviso = findViewById(R.id.chat_cerrada);
        entrada = findViewById(R.id.chat_entrada);
        texto = findViewById(R.id.chat_texto);
        enviar = findViewById(R.id.chat_enviar);
        cerrar = findViewById(R.id.chat_cerrar);

        asunto.setText(getIntent().getStringExtra(EXTRA_ASUNTO));

        int idUsuario = repositorio.usuario() == null ? 0 : repositorio.usuario().idUsuario;
        lista = findViewById(R.id.chat_lista);
        adaptador = new AdaptadorMensajes(idUsuario);
        LinearLayoutManager gestor = new LinearLayoutManager(this);
        gestor.setStackFromEnd(true);
        lista.setLayoutManager(gestor);
        lista.setAdapter(adaptador);

        // Android 15/16 fuerza edge-to-edge: adjustResize ya no encoge la
        // ventana, así que el teclado tapaba el campo y el botón. Se aplica el
        // alto del teclado como padding inferior para que TODO suba.
        View raiz = findViewById(R.id.chat_raiz);
        ViewCompat.setOnApplyWindowInsetsListener(raiz, (vista, insets) -> {
            int teclado = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            int barraSistema = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            vista.setPadding(vista.getPaddingLeft(), vista.getPaddingTop(),
                    vista.getPaddingRight(), Math.max(teclado, barraSistema));
            if (teclado > 0 && lista != null && adaptador.getItemCount() > 0) {
                lista.scrollToPosition(adaptador.getItemCount() - 1);
            }
            return insets;
        });
        ViewCompat.requestApplyInsets(raiz);

        cliente = new ClienteComunicaciones(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        findViewById(R.id.chat_atras).setOnClickListener(v -> finish());
        enviar.setOnClickListener(v -> enviarMensaje());
        cerrar.setOnClickListener(v -> confirmarQuitar());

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

    /** -------------------- () --> GET /api/comunicaciones/{id} -------------------- */
    private void cargar() {
        cliente.ver(idConversacion, new ClienteComunicaciones.HiloCallback() {
            /** -------------------- conversacion, mensajes --> () -------------------- */
            @Override
            public void onExito(Conversacion conversacion, List<Mensaje> mensajes) {
                adaptador.setMensajes(mensajes);
                estado.setText(conversacion.estaCerrada()
                        ? getString(R.string.soporte_cerrada)
                        : getString(R.string.soporte_abierta));

                boolean abierta = !conversacion.estaCerrada();
                entrada.setVisibility(abierta ? View.VISIBLE : View.GONE);
                cerradaAviso.setVisibility(abierta ? View.GONE : View.VISIBLE);
                cerrar.setVisibility(abierta ? View.VISIBLE : View.GONE);
            }

            /** -------------------- texto, noAutorizado --> () -------------------- */
            @Override
            public void onError(String textoError, boolean noAutorizado) {
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irALogin();
                    return;
                }
                Toast.makeText(ChatActivity.this, textoError, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** -------------------- () --> POST /api/comunicaciones/{id}/mensajes -------------------- */
    private void enviarMensaje() {
        String cuerpo = texto.getText() == null ? "" : texto.getText().toString().trim();
        if (cuerpo.isEmpty()) {
            return;
        }
        enviar.setEnabled(false);
        cliente.enviar(idConversacion, cuerpo, new ClienteComunicaciones.AccionCallback() {
            /** -------------------- mensaje: Text --> () -------------------- */
            @Override
            public void onExito(String textoOk) {
                enviar.setEnabled(true);
                texto.setText("");
                cargar();
            }

            /** -------------------- texto, noAutorizado --> () -------------------- */
            @Override
            public void onError(String textoError, boolean noAutorizado) {
                enviar.setEnabled(true);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irALogin();
                    return;
                }
                Toast.makeText(ChatActivity.this, textoError, Toast.LENGTH_LONG).show();
            }
        });
    }

    /**
     * --------------------
     * () --> confirmar_quitar() --> DELETE /api/comunicaciones/{id}
     * --------------------
     *
     * El backend de develop no tiene «cerrar consulta»: DELETE oculta el hilo
     * de la bandeja del usuario (tabla COMUNICACION_OCULTA), que es lo mismo
     * que hace la web.
     */
    private void confirmarQuitar() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.chat_confirmar_cierre_titulo)
                .setMessage(R.string.chat_confirmar_cierre_texto)
                .setPositiveButton(R.string.dialog_aceptar, (dialogo, cual) -> {
                    cerrar.setEnabled(false);
                    cliente.quitar(idConversacion, new ClienteComunicaciones.AccionCallback() {
                        /** -------------------- mensaje: Text --> () -------------------- */
                        @Override
                        public void onExito(String textoOk) {
                            Toast.makeText(ChatActivity.this, textoOk, Toast.LENGTH_SHORT).show();
                            finish();
                        }

                        /** -------------------- texto, noAutorizado --> () -------------------- */
                        @Override
                        public void onError(String textoError, boolean noAutorizado) {
                            cerrar.setEnabled(true);
                            if (noAutorizado) {
                                cerrarSesionLocal();
                                irALogin();
                                return;
                            }
                            Toast.makeText(ChatActivity.this, textoError, Toast.LENGTH_LONG).show();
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
