package com.grupo1.biometria.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.ClientePerfil;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.data.Usuario;
import com.grupo1.biometria.mapa.GuiaCalidadDialog;
import com.grupo1.biometria.util.ImagenBase64;
import com.grupo1.biometria.util.ImagenRemota;
import com.grupo1.biometria.util.Rol;
import com.grupo1.biometria.util.Validador;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pantalla «Perfil»: consulta y edición de la cuenta en sesión.
 *
 * Igual que `perfil.html` + `perfilPagina.js`: cada dato se cambia por separado
 * y el backend exige la **contraseña actual** como confirmación (`PUT /api/perfil`).
 */
public class PerfilActivity extends AppCompatActivity {

    private static final String CAMPO_NOMBRE = "nombre";
    private static final String CAMPO_APELLIDOS = "apellidos";
    private static final String CAMPO_EMAIL = "email";
    private static final String CAMPO_PASSWORD = "password";
    private static final String CAMPO_FOTO = "foto";

    private AuthRepository repositorio;
    private ClientePerfil cliente;
    private MaterialButton botonLogout;

    private final ExecutorService imagenes = Executors.newSingleThreadExecutor();

    private ActivityResultLauncher<String> selectorImagen;
    private String fotoBase64 = "";
    private boolean quitarFoto = false;
    private ShapeableImageView vistaFotoDialogo;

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

        cliente = new ClientePerfil(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        });

        pintarUsuario(repositorio.usuario());

        BottomNavigationView barra = findViewById(R.id.nav_barra);
        Navegacion.configurar(this, barra, R.id.nav_perfil);

        findViewById(R.id.btn_editar_nombre).setOnClickListener(v -> abrirEditor(CAMPO_NOMBRE));
        findViewById(R.id.btn_editar_apellidos).setOnClickListener(v -> abrirEditor(CAMPO_APELLIDOS));
        findViewById(R.id.btn_editar_email).setOnClickListener(v -> abrirEditor(CAMPO_EMAIL));
        findViewById(R.id.btn_editar_password).setOnClickListener(v -> abrirEditor(CAMPO_PASSWORD));
        findViewById(R.id.btn_editar_foto).setOnClickListener(v -> abrirEditor(CAMPO_FOTO));

        findViewById(R.id.btn_perfil_recorridos).setOnClickListener(v ->
                startActivity(new Intent(this, RecorridosActivity.class)));
        findViewById(R.id.btn_perfil_mediciones).setOnClickListener(v ->
                startActivity(new Intent(this, MedicionesActivity.class)));
        findViewById(R.id.btn_perfil_mi_sensor).setOnClickListener(v ->
                startActivity(new Intent(this, MiSensorActivity.class)));
        findViewById(R.id.btn_perfil_manual).setOnClickListener(v ->
                GuiaCalidadDialog.nuevaInstancia(null, true)
                        .show(getSupportFragmentManager(), "guia_calidad"));

        botonLogout = findViewById(R.id.btn_perfil_logout);
        botonLogout.setOnClickListener(v -> {
            botonLogout.setEnabled(false);
            // La sesión local se borra en el repositorio antes de avisar al
            // servidor; el callback solo sirve para volver al login.
            repositorio.cerrarSesion(respuesta -> irALogin());
        });

        findViewById(R.id.btn_perfil_borrar_cuenta).setOnClickListener(v -> abrirBorradoCuenta());

        selectorImagen = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        prepararFoto(uri);
                    }
                });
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
        imagenes.shutdownNow();
        super.onDestroy();
    }

    /**
     * --------------------
     * campo: Text --> dialogo de edicion -->
     * --------------------
     */
    private void abrirEditor(String campo) {
        Usuario usuario = repositorio.usuario();
        if (usuario == null) {
            return;
        }

        View formulario = LayoutInflater.from(this).inflate(R.layout.dialog_editar_perfil, null);
        TextView subtitulo = formulario.findViewById(R.id.editar_subtitulo);
        TextView mensaje = formulario.findViewById(R.id.editar_mensaje);
        TextInputLayout inputValor = formulario.findViewById(R.id.input_valor);
        TextInputLayout inputValor2 = formulario.findViewById(R.id.input_valor2);
        TextInputEditText valor = formulario.findViewById(R.id.campo_valor);
        TextInputEditText valor2 = formulario.findViewById(R.id.campo_valor2);
        TextInputEditText confirmar = formulario.findViewById(R.id.campo_confirmar);
        View bloqueFoto = formulario.findViewById(R.id.bloque_foto);
        View avisoFoto = formulario.findViewById(R.id.editar_aviso_foto);
        MaterialButton elegirFoto = formulario.findViewById(R.id.btn_elegir_foto);
        MaterialButton quitar = formulario.findViewById(R.id.btn_quitar_foto);

        fotoBase64 = "";
        quitarFoto = false;
        vistaFotoDialogo = formulario.findViewById(R.id.foto_preview);

        // Configuración por campo (qué se pide y qué se oculta).
        switch (campo) {
            case CAMPO_NOMBRE:
                subtitulo.setText(R.string.perfil_sub_nombre);
                inputValor.setHint(getString(R.string.perfil_nombre_nuevo));
                valor.setText(usuario.nombre);
                break;
            case CAMPO_APELLIDOS:
                subtitulo.setText(R.string.perfil_sub_apellidos);
                inputValor.setHint(getString(R.string.perfil_apellidos_nuevos));
                valor.setText(usuario.apellidos);
                break;
            case CAMPO_EMAIL:
                subtitulo.setText(R.string.perfil_sub_email);
                inputValor.setHint(getString(R.string.perfil_email_nuevo));
                valor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
                valor.setText(usuario.email);
                break;
            case CAMPO_PASSWORD:
                subtitulo.setText(R.string.perfil_sub_password);
                inputValor.setHint(getString(R.string.perfil_password_nueva));
                valor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                inputValor2.setVisibility(View.VISIBLE);
                inputValor2.setHint(getString(R.string.perfil_password_repetir));
                valor2.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                break;
            case CAMPO_FOTO:
            default:
                subtitulo.setText(R.string.perfil_sub_foto);
                inputValor.setVisibility(View.GONE);
                bloqueFoto.setVisibility(View.VISIBLE);
                avisoFoto.setVisibility(View.VISIBLE);
                pintarFotoDialogo(usuario);
                quitar.setVisibility(tieneFoto(usuario) ? View.VISIBLE : View.GONE);
                break;
        }

        AlertDialog dialogo = new AlertDialog.Builder(this)
                .setTitle(tituloDe(campo))
                .setView(formulario)
                .setNegativeButton(R.string.dialog_cancelar, null)
                .setPositiveButton(R.string.btn_guardar_cambios, null)
                .create();

        dialogo.setOnShowListener(ignorado -> {
            android.widget.Button boton = dialogo.getButton(AlertDialog.BUTTON_POSITIVE);
            boton.setOnClickListener(v -> {
                boton.setEnabled(false);
                guardar(campo, usuario, valor, valor2, confirmar, mensaje, boton::setEnabled, dialogo);
            });

            if (CAMPO_FOTO.equals(campo)) {
                elegirFoto.setOnClickListener(v -> selectorImagen.launch("image/*"));
                quitar.setOnClickListener(v -> {
                    fotoBase64 = "";
                    quitarFoto = true;
                    if (vistaFotoDialogo != null) {
                        vistaFotoDialogo.setImageDrawable(null);
                        vistaFotoDialogo.setBackgroundResource(R.drawable.bg_avatar);
                    }
                    mensaje.setVisibility(View.GONE);
                });
            }
        });

        dialogo.show();
    }

    /**
     * --------------------
     * campo, usuario, campos... --> PUT /api/perfil -->
     * --------------------
     */
    private void guardar(String campo, Usuario usuario,
                         TextInputEditText valor, TextInputEditText valor2,
                         TextInputEditText confirmar, TextView mensaje,
                         java.util.function.Consumer<Boolean> habilitar,
                         AlertDialog dialogo) {

        String password = texto(confirmar);
        if (password.isEmpty()) {
            error(mensaje, getString(R.string.perfil_error_confirmar));
            habilitar.accept(true);
            return;
        }

        String nombre = usuario.nombre;
        String apellidos = usuario.apellidos;
        String email = usuario.email;
        String nueva = "";
        String foto = "";
        boolean quitar = false;

        if (CAMPO_NOMBRE.equals(campo) || CAMPO_APELLIDOS.equals(campo) || CAMPO_EMAIL.equals(campo)) {
            String dato = texto(valor).trim();
            if (dato.isEmpty()) {
                error(mensaje, getString(R.string.error_campo_obligatorio));
                habilitar.accept(true);
                return;
            }
            if (CAMPO_EMAIL.equals(campo) && !Validador.emailValido(dato)) {
                error(mensaje, getString(R.string.error_email_invalido));
                habilitar.accept(true);
                return;
            }
            if (CAMPO_NOMBRE.equals(campo)) {
                nombre = dato;
            } else if (CAMPO_APELLIDOS.equals(campo)) {
                apellidos = dato;
            } else {
                email = dato;
            }
        } else if (CAMPO_PASSWORD.equals(campo)) {
            String a = texto(valor);
            String b = texto(valor2);
            if (!a.equals(b)) {
                error(mensaje, getString(R.string.perfil_password_distintas));
                habilitar.accept(true);
                return;
            }
            String errorPassword = Validador.errorPassword(a);
            if (errorPassword != null) {
                error(mensaje, errorPassword);
                habilitar.accept(true);
                return;
            }
            nueva = a;
        } else {
            if (fotoBase64.isEmpty() && !quitarFoto) {
                error(mensaje, getString(R.string.perfil_error_foto));
                habilitar.accept(true);
                return;
            }
            foto = fotoBase64;
            quitar = quitarFoto;
        }

        cliente.actualizar(nombre, apellidos, email, password, nueva, foto, quitar,
                new ClientePerfil.PerfilCallback() {
                    /** -------------------- usuario, mensaje --> () -------------------- */
                    @Override
                    public void onExito(Usuario actualizado, String textoExito) {
                        SesionManager sesion = AuthRepositoryProvider.sesion();
                        if (sesion != null) {
                            sesion.actualizarUsuario(actualizado);
                        }
                        dialogo.dismiss();
                        pintarUsuario(actualizado);
                        Toast.makeText(PerfilActivity.this, textoExito, Toast.LENGTH_SHORT).show();
                    }

                    /** -------------------- mensaje, noAutorizado --> () -------------------- */
                    @Override
                    public void onError(String textoError, boolean noAutorizado) {
                        habilitar.accept(true);
                        if (noAutorizado) {
                            dialogo.dismiss();
                            irALogin();
                            return;
                        }
                        error(mensaje, textoError);
                    }
                });
    }

    /**
     * --------------------
     * uri --> base64 en segundo plano -->
     * --------------------
     */
    private void prepararFoto(Uri uri) {
        imagenes.execute(() -> {
            String base64 = ImagenBase64.deUri(this, uri);
            runOnUiThread(() -> {
                if (base64 == null) {
                    Toast.makeText(this, R.string.perfil_error_foto_leer, Toast.LENGTH_SHORT).show();
                    return;
                }
                fotoBase64 = base64;
                quitarFoto = false;
                if (vistaFotoDialogo != null) {
                    // Se muestra la imagen elegida antes de guardar.
                    vistaFotoDialogo.setImageURI(uri);
                }
            });
        });
    }

    /**
     * --------------------
     * usuario --> pintar_usuario() -->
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
        TextView valorNombre = findViewById(R.id.valor_nombre);
        TextView valorApellidos = findViewById(R.id.valor_apellidos);
        TextView valorEmail = findViewById(R.id.valor_email);
        TextView valorFoto = findViewById(R.id.valor_foto);
        ShapeableImageView foto = findViewById(R.id.perfil_foto);

        nombre.setText(usuario.nombreCompleto());
        email.setText(usuario.email);
        rol.setText(etiquetaRol(usuario.rol));
        valorNombre.setText(usuario.nombre);
        valorApellidos.setText(usuario.apellidos);
        valorEmail.setText(usuario.email);
        valorFoto.setText(tieneFoto(usuario) ? R.string.perfil_con_foto : R.string.perfil_sin_foto);

        // Avatar: foto si existe; si no, iniciales.
        if (tieneFoto(usuario)) {
            avatar.setVisibility(View.GONE);
            foto.setVisibility(View.VISIBLE);
            ImagenRemota.cargar(urlFoto(usuario), foto, () -> {
                foto.setVisibility(View.GONE);
                avatar.setVisibility(View.VISIBLE);
            });
        } else {
            foto.setVisibility(View.GONE);
            avatar.setVisibility(View.VISIBLE);
            avatar.setText(iniciales(usuario));
        }
    }

    /** -------------------- usuario --> () -------------------- */
    private void pintarFotoDialogo(Usuario usuario) {
        if (vistaFotoDialogo == null) {
            return;
        }
        if (tieneFoto(usuario)) {
            ImagenRemota.cargar(urlFoto(usuario), vistaFotoDialogo, null);
        } else {
            vistaFotoDialogo.setBackgroundResource(R.drawable.bg_avatar);
        }
    }

    /** -------------------- usuario --> tiene_foto: B -------------------- */
    private static boolean tieneFoto(Usuario usuario) {
        return usuario != null && usuario.foto != null && !usuario.foto.trim().isEmpty();
    }

    /** -------------------- usuario --> url: Text -------------------- */
    private String urlFoto(Usuario usuario) {
        if (!tieneFoto(usuario)) {
            return "";
        }
        String foto = usuario.foto.trim();
        if (foto.startsWith("http")) {
            return foto;
        }
        String base = UrlServidor.url(this).replaceAll("/+$", "");
        return foto.startsWith("/") ? base + foto : base + "/" + foto;
    }

    /** -------------------- campo --> titulo: Text -------------------- */
    private String tituloDe(String campo) {
        switch (campo) {
            case CAMPO_NOMBRE:
                return getString(R.string.perfil_edit_titulo_nombre);
            case CAMPO_APELLIDOS:
                return getString(R.string.perfil_edit_titulo_apellidos);
            case CAMPO_EMAIL:
                return getString(R.string.perfil_edit_titulo_email);
            case CAMPO_PASSWORD:
                return getString(R.string.perfil_edit_titulo_password);
            default:
                return getString(R.string.perfil_edit_titulo_foto);
        }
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

    /** -------------------- destino, mensaje --> () -------------------- */
    private static void error(TextView destino, String mensaje) {
        destino.setText(mensaje);
        destino.setVisibility(View.VISIBLE);
    }

    /** -------------------- campo --> texto: Text -------------------- */
    private static String texto(TextInputEditText campo) {
        return campo.getText() == null ? "" : campo.getText().toString();
    }

    /** -------------------- () --> confirmar_borrado_cuenta() -------------------- */
    private void abrirBorradoCuenta() {
        View vista = LayoutInflater.from(this).inflate(R.layout.dialog_borrar_cuenta, null, false);
        TextInputEditText password = vista.findViewById(R.id.borrar_cuenta_password);
        TextView mensaje = vista.findViewById(R.id.borrar_cuenta_mensaje);

        AlertDialog dialogo = new AlertDialog.Builder(this)
                .setTitle(R.string.perfil_borrar_cuenta)
                .setView(vista)
                .setNegativeButton(R.string.sensor_cancelar, null)
                .setPositiveButton(R.string.perfil_borrar_cuenta, null)
                .create();

        dialogo.setOnShowListener(d -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String clave = texto(password);
                    if (clave.isEmpty()) {
                        mensaje.setText(R.string.perfil_borrar_cuenta_falta);
                        mensaje.setVisibility(View.VISIBLE);
                        return;
                    }
                    dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    cliente.borrarCuenta(clave, new ClientePerfil.MensajeCallback() {
                        @Override
                        public void onExito(String textoRespuesta) {
                            dialogo.dismiss();
                            SesionManager sesion = AuthRepositoryProvider.sesion();
                            if (sesion != null) {
                                sesion.cerrar();
                            }
                            Toast.makeText(PerfilActivity.this,
                                    R.string.perfil_borrar_cuenta_ok, Toast.LENGTH_SHORT).show();
                            irALogin();
                        }

                        @Override
                        public void onError(String textoError, boolean noAutorizado) {
                            dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            if (noAutorizado) {
                                dialogo.dismiss();
                                SesionManager sesion = AuthRepositoryProvider.sesion();
                                if (sesion != null) {
                                    sesion.cerrar();
                                }
                                irALogin();
                                return;
                            }
                            mensaje.setText(textoError);
                            mensaje.setVisibility(View.VISIBLE);
                        }
                    });
                }));

        dialogo.show();
    }

    /** -------------------- () --> () -------------------- */
    private void irALogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }
}
