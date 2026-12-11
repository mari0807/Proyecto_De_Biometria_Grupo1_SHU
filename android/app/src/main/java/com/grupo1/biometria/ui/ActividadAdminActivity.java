package com.grupo1.biometria.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.ClienteAdmin;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.data.UsuarioAdmin;
import com.grupo1.biometria.util.Rol;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * H27: actividad de usuarios, como adminActividad.js. Busca una cuenta y abre
 * su historial de recorridos o de mediciones.
 */
public class ActividadAdminActivity extends AppCompatActivity {

    private AuthRepository repositorio;
    private ClienteAdmin cliente;

    private EditText buscar;
    private ProgressBar cargando;
    private TextView estado;
    private TextView vacio;
    private LinearLayout lista;

    private final List<UsuarioAdmin> usuarios = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        repositorio = AuthRepositoryProvider.obtener(this);
        if (!repositorio.haySesion() || !Rol.esAdmin(repositorio.usuario())) {
            irAlLogin();
            return;
        }

        setContentView(R.layout.activity_actividad_admin);

        View cabecera = findViewById(R.id.actividad_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        buscar = findViewById(R.id.actividad_buscar);
        cargando = findViewById(R.id.actividad_cargando);
        estado = findViewById(R.id.actividad_estado);
        vacio = findViewById(R.id.actividad_vacio);
        lista = findViewById(R.id.actividad_lista);

        cliente = new ClienteAdmin(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        findViewById(R.id.btn_volver_actividad).setOnClickListener(v -> finish());
        buscar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                pintar();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        cargar();
    }

    private void cargar() {
        cargando.setVisibility(View.VISIBLE);
        estado.setVisibility(View.GONE);
        vacio.setVisibility(View.GONE);
        lista.removeAllViews();

        cliente.listar(new ClienteAdmin.ListadoCallback() {
            @Override
            public void onExito(List<UsuarioAdmin> recibidos) {
                cargando.setVisibility(View.GONE);
                usuarios.clear();
                if (recibidos != null) {
                    usuarios.addAll(recibidos);
                }
                pintar();
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                cargando.setVisibility(View.GONE);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irAlLogin();
                    return;
                }
                estado.setText(mensaje);
                estado.setVisibility(View.VISIBLE);
            }
        });
    }

    private void pintar() {
        lista.removeAllViews();
        String filtro = buscar.getText() == null
                ? "" : buscar.getText().toString().trim().toLowerCase(Locale.getDefault());

        int visibles = 0;
        for (UsuarioAdmin usuario : usuarios) {
            if (!coincide(usuario, filtro)) {
                continue;
            }
            visibles++;
            lista.addView(fila(usuario));
        }
        vacio.setVisibility(visibles == 0 ? View.VISIBLE : View.GONE);
    }

    private boolean coincide(UsuarioAdmin usuario, String filtro) {
        if (filtro.isEmpty()) {
            return true;
        }
        String texto = (usuario.getNombre() + " " + usuario.getApellidos() + " "
                + usuario.getEmail() + " " + usuario.getId()).toLowerCase(Locale.getDefault());
        return texto.contains(filtro);
    }

    private View fila(UsuarioAdmin usuario) {
        View vista = LayoutInflater.from(this).inflate(R.layout.fila_actividad_usuario, lista, false);
        TextView nombre = vista.findViewById(R.id.actividad_usuario_nombre);
        TextView email = vista.findViewById(R.id.actividad_usuario_email);
        MaterialButton recorridos = vista.findViewById(R.id.actividad_usuario_recorridos);
        MaterialButton mediciones = vista.findViewById(R.id.actividad_usuario_mediciones);
        MaterialButton sensor = vista.findViewById(R.id.actividad_usuario_sensor);

        String nombreCompleto = (usuario.getNombre() + " " + usuario.getApellidos()).trim();
        nombre.setText("#" + usuario.getId() + " · " + (nombreCompleto.isEmpty() ? "Sin nombre" : nombreCompleto));
        email.setText(usuario.getEmail());

        recorridos.setOnClickListener(v -> abrir(usuario, RecorridosActivity.class));
        mediciones.setOnClickListener(v -> abrir(usuario, MedicionesActivity.class));
        sensor.setOnClickListener(v -> abrir(usuario, MiSensorActivity.class));
        return vista;
    }

    private void abrir(UsuarioAdmin usuario, Class<?> destino) {
        Intent intent = new Intent(this, destino);
        intent.putExtra(RecorridosActivity.EXTRA_ID_USUARIO, usuario.getId());
        intent.putExtra(RecorridosActivity.EXTRA_NOMBRE_USUARIO,
                (usuario.getNombre() + " " + usuario.getApellidos()).trim());
        startActivity(intent);
    }

    private void cerrarSesionLocal() {
        SesionManager sesion = AuthRepositoryProvider.sesion();
        if (sesion != null) {
            sesion.cerrar();
        }
    }

    private void irAlLogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        if (cliente != null) {
            cliente.cerrar();
        }
        super.onDestroy();
    }
}
