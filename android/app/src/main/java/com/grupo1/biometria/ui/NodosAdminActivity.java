package com.grupo1.biometria.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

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
import com.grupo1.biometria.data.ClienteAdmin;
import com.grupo1.biometria.data.ClienteNodosAdmin;
import com.grupo1.biometria.data.Contaminante;
import com.grupo1.biometria.data.NodoAdmin;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.data.UsuarioAdmin;
import com.grupo1.biometria.util.Rol;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * H27: gestión de sensores del panel de administración.
 */
public class NodosAdminActivity extends AppCompatActivity implements AdaptadorNodosAdmin.Acciones {

    private static final String[] ESTADOS = {"activo", "inactivo", "mantenimiento"};
    private static final Pattern UUID_BEACON = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private AuthRepository repositorio;
    private ClienteNodosAdmin cliente;
    private ClienteAdmin clienteUsuarios;
    private AdaptadorNodosAdmin adaptador;

    private ProgressBar cargando;
    private TextView estado;
    private TextView vacio;
    private RecyclerView lista;
    private MaterialButton nuevo;

    private final List<Contaminante> contaminantes = new ArrayList<>();
    private final List<UsuarioAdmin> usuarios = new ArrayList<>();
    private boolean catalogosCargados;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        repositorio = AuthRepositoryProvider.obtener(this);
        if (!repositorio.haySesion() || !Rol.esAdmin(repositorio.usuario())) {
            irAlLogin();
            return;
        }

        setContentView(R.layout.activity_nodos_admin);

        View cabecera = findViewById(R.id.nodos_admin_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        cargando = findViewById(R.id.nodos_admin_cargando);
        estado = findViewById(R.id.nodos_admin_estado);
        vacio = findViewById(R.id.nodos_admin_vacio);
        lista = findViewById(R.id.lista_nodos_admin);
        nuevo = findViewById(R.id.btn_nuevo_nodo_admin);

        adaptador = new AdaptadorNodosAdmin(this);
        lista.setLayoutManager(new LinearLayoutManager(this));
        lista.setAdapter(adaptador);

        cliente = new ClienteNodosAdmin(UrlServidor.url(this), this::token);
        clienteUsuarios = new ClienteAdmin(UrlServidor.url(this), this::token);

        findViewById(R.id.btn_volver_nodos_admin).setOnClickListener(v -> finish());
        nuevo.setOnClickListener(v -> abrirFormulario(null));
        estado.setOnClickListener(v -> {
            if (estado.getVisibility() == View.VISIBLE) {
                cargar();
            }
        });

        cargar();
    }

    private String token() {
        SesionManager sesion = AuthRepositoryProvider.sesion();
        return sesion == null ? null : sesion.token();
    }

    private void cargar() {
        cargando.setVisibility(View.VISIBLE);
        estado.setVisibility(View.GONE);
        vacio.setVisibility(View.GONE);
        nuevo.setEnabled(false);

        cliente.listar(new ClienteNodosAdmin.ListadoCallback() {
            @Override
            public void onExito(List<NodoAdmin> nodos) {
                cargando.setVisibility(View.GONE);
                nuevo.setEnabled(true);
                adaptador.actualizar(nodos);
                vacio.setVisibility(nodos.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                cargando.setVisibility(View.GONE);
                nuevo.setEnabled(true);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irAlLogin();
                    return;
                }
                mostrarEstado(mensaje);
            }
        });
    }

    private void cargarCatalogos(Runnable alTerminar) {
        if (catalogosCargados) {
            alTerminar.run();
            return;
        }

        final int[] pendientes = {2};
        cliente.contaminantes(new ClienteNodosAdmin.ContaminantesCallback() {
            @Override
            public void onExito(List<Contaminante> lista) {
                contaminantes.clear();
                contaminantes.addAll(lista);
                if (--pendientes[0] == 0) {
                    catalogosCargados = true;
                    alTerminar.run();
                }
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irAlLogin();
                    return;
                }
                mostrarEstado(mensaje);
                if (--pendientes[0] == 0) {
                    catalogosCargados = true;
                    alTerminar.run();
                }
            }
        });

        clienteUsuarios.listar(new ClienteAdmin.ListadoCallback() {
            @Override
            public void onExito(List<UsuarioAdmin> lista) {
                usuarios.clear();
                usuarios.addAll(lista);
                if (--pendientes[0] == 0) {
                    catalogosCargados = true;
                    alTerminar.run();
                }
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irAlLogin();
                    return;
                }
                usuarios.clear();
                if (--pendientes[0] == 0) {
                    catalogosCargados = true;
                    alTerminar.run();
                }
            }
        });
    }

    private void abrirFormulario(NodoAdmin nodo) {
        cargarCatalogos(() -> mostrarFormulario(nodo));
    }

    private void mostrarFormulario(NodoAdmin nodo) {
        View vista = LayoutInflater.from(this).inflate(R.layout.dialog_nodo_admin, null, false);
        TextInputEditText uuid = vista.findViewById(R.id.nodo_dialog_uuid);
        TextInputEditText major = vista.findViewById(R.id.nodo_dialog_major);
        TextInputEditText nombre = vista.findViewById(R.id.nodo_dialog_nombre);
        Spinner contaminante = vista.findViewById(R.id.nodo_dialog_contaminante);
        Spinner portador = vista.findViewById(R.id.nodo_dialog_portador);
        Spinner estadoSpinner = vista.findViewById(R.id.nodo_dialog_estado);
        CheckBox activo = vista.findViewById(R.id.nodo_dialog_activo);
        TextView mensaje = vista.findViewById(R.id.nodo_dialog_mensaje);
        TextView subtitulo = vista.findViewById(R.id.nodo_dialog_subtitulo);
        MaterialButton guardar = vista.findViewById(R.id.btn_nodo_dialog_guardar);

        List<String> etiquetasContaminantes = new ArrayList<>();
        for (Contaminante c : contaminantes) {
            etiquetasContaminantes.add(c.etiqueta());
        }
        contaminante.setAdapter(adaptadorSpinner(etiquetasContaminantes));

        List<String> etiquetasUsuarios = new ArrayList<>();
        etiquetasUsuarios.add("Sin portador");
        for (UsuarioAdmin u : usuarios) {
            etiquetasUsuarios.add((u.getNombre() + " " + u.getApellidos()).trim() + " · " + u.getEmail());
        }
        portador.setAdapter(adaptadorSpinner(etiquetasUsuarios));

        estadoSpinner.setAdapter(adaptadorSpinner(java.util.Arrays.asList(ESTADOS)));

        boolean edicion = nodo != null;
        subtitulo.setText(edicion
                ? "UUID y major no se modifican."
                : "Registra el nodo por su identidad BLE.");
        if (edicion) {
            uuid.setText(nodo.uuid);
            major.setText(String.valueOf(nodo.major));
            uuid.setEnabled(false);
            major.setEnabled(false);
            nombre.setText(nodo.nombre);
            seleccionarContaminante(contaminante, nodo.idContaminante);
            seleccionarUsuario(portador, nodo.idUsuario);
            seleccionarEstado(estadoSpinner, nodo.estadoBd);
            activo.setChecked(nodo.activo);
        } else {
            activo.setChecked(true);
            seleccionarEstado(estadoSpinner, "activo");
        }

        AlertDialog dialogo = new AlertDialog.Builder(this)
                .setTitle(edicion ? "Editar sensor #" + nodo.idNodo : "Nuevo sensor")
                .setView(vista)
                .setNegativeButton("Cancelar", null)
                .create();

        guardar.setOnClickListener(v -> {
            String textoUuid = texto(uuid).trim();
            String textoMajor = texto(major).trim();
            String textoNombre = texto(nombre).trim();
            int idContaminante = idSeleccionado(contaminante);
            Integer idUsuario = idUsuarioSeleccionado(portador);
            String estadoTexto = estadoSpinner.getSelectedItem() == null
                    ? "activo" : estadoSpinner.getSelectedItem().toString();

            if (textoNombre.isEmpty()) {
                mostrarMensaje(mensaje, "El nombre es obligatorio.");
                return;
            }
            if (idContaminante < 1) {
                mostrarMensaje(mensaje, "Selecciona un contaminante.");
                return;
            }
            int majorNumero = 0;
            if (!edicion) {
                if (!UUID_BEACON.matcher(textoUuid).matches()) {
                    mostrarMensaje(mensaje, "El UUID del beacon no es válido.");
                    return;
                }
                try {
                    majorNumero = Integer.parseInt(textoMajor);
                } catch (NumberFormatException e) {
                    majorNumero = 0;
                }
                if (majorNumero < 1 || majorNumero > 65535) {
                    mostrarMensaje(mensaje, "El major debe estar entre 1 y 65535.");
                    return;
                }
            }

            guardar.setEnabled(false);
            ClienteNodosAdmin.MensajeCallback callback = new ClienteNodosAdmin.MensajeCallback() {
                @Override
                public void onExito(String textoRespuesta) {
                    dialogo.dismiss();
                    mostrarEstado(textoRespuesta);
                    cargar();
                }

                @Override
                public void onError(String textoError, boolean noAutorizado) {
                    guardar.setEnabled(true);
                    if (noAutorizado) {
                        dialogo.dismiss();
                        cerrarSesionLocal();
                        irAlLogin();
                        return;
                    }
                    mostrarMensaje(mensaje, textoError);
                }
            };

            if (edicion) {
                cliente.actualizar(nodo.idNodo, textoNombre, idContaminante, idUsuario,
                        estadoTexto, activo.isChecked(), callback);
            } else {
                cliente.crear(textoUuid, majorNumero, textoNombre, idContaminante, idUsuario,
                        estadoTexto, activo.isChecked(), callback);
            }
        });

        dialogo.show();
    }

    @Override
    public void editar(NodoAdmin nodo) {
        abrirFormulario(nodo);
    }

    @Override
    public void desactivar(NodoAdmin nodo) {
        new AlertDialog.Builder(this)
                .setTitle("Desactivar sensor")
                .setMessage("¿Desactivar «" + nodo.nombre + "»? Sus mediciones se conservan.")
                .setPositiveButton("Desactivar", (dialogo, opcion) -> {
                    cliente.desactivar(nodo.idNodo, new ClienteNodosAdmin.MensajeCallback() {
                        @Override
                        public void onExito(String mensaje) {
                            mostrarEstado(mensaje);
                            cargar();
                        }

                        @Override
                        public void onError(String mensaje, boolean noAutorizado) {
                            if (noAutorizado) {
                                cerrarSesionLocal();
                                irAlLogin();
                                return;
                            }
                            mostrarEstado(mensaje);
                        }
                    });
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private ArrayAdapter<String> adaptadorSpinner(List<String> etiquetas) {
        ArrayAdapter<String> adaptador = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, etiquetas);
        adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adaptador;
    }

    private void seleccionarContaminante(Spinner spinner, int id) {
        for (int i = 0; i < contaminantes.size(); i++) {
            if (contaminantes.get(i).idContaminante == id) {
                spinner.setSelection(i);
                return;
            }
        }
    }

    private void seleccionarUsuario(Spinner spinner, Integer id) {
        if (id == null) {
            spinner.setSelection(0);
            return;
        }
        for (int i = 0; i < usuarios.size(); i++) {
            if (usuarios.get(i).getId() == id) {
                spinner.setSelection(i + 1);
                return;
            }
        }
    }

    private void seleccionarEstado(Spinner spinner, String estado) {
        for (int i = 0; i < ESTADOS.length; i++) {
            if (ESTADOS[i].equalsIgnoreCase(estado)) {
                spinner.setSelection(i);
                return;
            }
        }
    }

    private int idSeleccionado(Spinner spinner) {
        int posicion = spinner.getSelectedItemPosition();
        if (posicion < 0 || posicion >= contaminantes.size()) {
            return 0;
        }
        return contaminantes.get(posicion).idContaminante;
    }

    private Integer idUsuarioSeleccionado(Spinner spinner) {
        int posicion = spinner.getSelectedItemPosition();
        if (posicion <= 0 || posicion > usuarios.size()) {
            return null;
        }
        return usuarios.get(posicion - 1).getId();
    }

    private static String texto(TextInputEditText campo) {
        return campo.getText() == null ? "" : campo.getText().toString();
    }

    private void mostrarEstado(String mensaje) {
        if (mensaje == null || mensaje.trim().isEmpty()) {
            estado.setVisibility(View.GONE);
            return;
        }
        estado.setText(mensaje);
        estado.setVisibility(View.VISIBLE);
    }

    private static void mostrarMensaje(TextView vista, String mensaje) {
        vista.setText(mensaje == null ? "" : mensaje);
        vista.setVisibility(mensaje == null || mensaje.isEmpty() ? View.GONE : View.VISIBLE);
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
        if (clienteUsuarios != null) {
            clienteUsuarios.cerrar();
        }
        super.onDestroy();
    }
}
