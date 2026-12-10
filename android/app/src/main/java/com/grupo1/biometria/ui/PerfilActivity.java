package com.grupo1.biometria.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.Usuario;
import com.grupo1.biometria.util.Rol;

import java.util.Locale;

/**
 * Pantalla «Perfil»: cuenta en sesión y cierre de sesión.
 *
 * Equivale a `perfil.html` de la web. La edición de datos llega en la tarea
 * siguiente; esta pantalla ya deja la estructura y el acceso.
 */
public class PerfilActivity extends AppCompatActivity {

    private AuthRepository repositorio;
    private MaterialButton botonLogout;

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

        setContentView(R.layout.activity_perfil);

        View cabecera = findViewById(R.id.perfil_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        pintarUsuario(repositorio.usuario());

        BottomNavigationView barra = findViewById(R.id.nav_barra);
        Navegacion.configurar(this, barra, R.id.nav_perfil);

        botonLogout = findViewById(R.id.btn_perfil_logout);
        botonLogout.setOnClickListener(v -> {
            botonLogout.setEnabled(false);
            // La sesión local se borra en el repositorio antes de avisar al
            // servidor; el callback solo sirve para volver al login.
            repositorio.cerrarSesion(respuesta -> irALogin());
        });
    }

    /**
     * --------------------
     * usuario: Usuario --> pintar_usuario() -->
     * --------------------
     */
    private void pintarUsuario(Usuario usuario) {
        if (usuario == null) {
            return;
        }
        TextView nombre = findViewById(R.id.perfil_nombre);
        TextView email = findViewById(R.id.perfil_email);
        TextView rol = findViewById(R.id.perfil_rol);
        TextView avatar = findViewById(R.id.perfil_avatar);

        nombre.setText(usuario.nombreCompleto());
        email.setText(usuario.email);
        rol.setText(etiquetaRol(usuario.rol));
        avatar.setText(iniciales(usuario));
    }

    /** -------------------- rol: Text --> etiqueta: Text -------------------- */
    private String etiquetaRol(String rol) {
        if (Rol.esAdmin(rol)) {
            return getString(R.string.perfil_rol_admin);
        }
        if (rol != null && "tecnico".equalsIgnoreCase(rol.trim())) {
            return getString(R.string.perfil_rol_tecnico);
        }
        return getString(R.string.perfil_rol_usuario);
    }

    /** -------------------- usuario --> iniciales: Text -------------------- */
    private static String iniciales(Usuario usuario) {
        String nombre = usuario.nombre == null ? "" : usuario.nombre.trim();
        String apellidos = usuario.apellidos == null ? "" : usuario.apellidos.trim();
        String primera = nombre.isEmpty() ? "" : nombre.substring(0, 1);
        String segunda = apellidos.isEmpty() ? "" : apellidos.substring(0, 1);
        String resultado = (primera + segunda).toUpperCase(Locale.ROOT);
        if (resultado.isEmpty() && usuario.email != null && !usuario.email.isEmpty()) {
            resultado = usuario.email.substring(0, 1).toUpperCase(Locale.ROOT);
        }
        return resultado;
    }

    /** -------------------- () --> () -------------------- */
    private void irALogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }
}
