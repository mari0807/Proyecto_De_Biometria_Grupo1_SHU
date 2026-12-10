package com.grupo1.biometria.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.ClienteCuenta;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.util.Validador;

/**
 * Recuperación de contraseña: misma mecánica que la web
 * (`POST /api/recuperar`) y mismo envío de correo, que hace el **servidor**
 * (config.php → correo_modo php/smtp). La app no envía correos.
 *
 * El enlace del correo abre la página del hosting (`restablecer.html`), donde
 * se elige la contraseña nueva; después se vuelve al login de la app.
 */
public class RecuperarActivity extends AppCompatActivity {

    private ClienteCuenta cliente;
    private TextInputLayout inputEmail;
    private TextInputEditText campoEmail;
    private MaterialButton boton;
    private ProgressBar cargando;
    private TextView mensaje;

    /**
     * --------------------
     * savedInstanceState: Text? --> onCreate() -->
     * --------------------
     */
    @Override
    protected void onCreate(Bundle savedInstanceStateGuardado) {
        super.onCreate(savedInstanceStateGuardado);
        setContentView(R.layout.activity_recuperar);

        View cabecera = findViewById(R.id.recuperar_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        cliente = new ClienteCuenta(UrlServidor.url(this));

        inputEmail = findViewById(R.id.input_recuperar_email);
        campoEmail = findViewById(R.id.campo_recuperar_email);
        boton = findViewById(R.id.btn_recuperar);
        cargando = findViewById(R.id.recuperar_cargando);
        mensaje = findViewById(R.id.recuperar_mensaje);

        boton.setOnClickListener(v -> solicitar());
        findViewById(R.id.recuperar_volver).setOnClickListener(v -> finish());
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

    /** -------------------- () --> POST /api/recuperar -------------------- */
    private void solicitar() {
        String email = campoEmail.getText() == null ? "" : campoEmail.getText().toString().trim();
        inputEmail.setError(null);
        mensaje.setVisibility(View.GONE);

        if (Validador.estaVacio(email)) {
            inputEmail.setError(getString(R.string.error_campo_obligatorio));
            return;
        }
        if (!Validador.emailValido(email)) {
            inputEmail.setError(getString(R.string.error_email_invalido));
            return;
        }

        boton.setEnabled(false);
        cargando.setVisibility(View.VISIBLE);
        cliente.solicitarRecuperacion(email, new ClienteCuenta.MensajeCallback() {
            /** -------------------- mensaje: Text --> () -------------------- */
            @Override
            public void onExito(String textoExito) {
                boton.setEnabled(true);
                cargando.setVisibility(View.GONE);
                mostrar(textoExito);
            }

            /** -------------------- mensaje: Text --> () -------------------- */
            @Override
            public void onError(String textoError) {
                boton.setEnabled(true);
                cargando.setVisibility(View.GONE);
                mostrar(textoError);
            }
        });
    }

    /** -------------------- mensaje: Text --> () -------------------- */
    private void mostrar(String texto) {
        mensaje.setText(texto);
        mensaje.setVisibility(View.VISIBLE);
    }
}
