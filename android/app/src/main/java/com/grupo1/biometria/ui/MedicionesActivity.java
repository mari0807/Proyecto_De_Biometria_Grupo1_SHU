package com.grupo1.biometria.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepository;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.SesionManager;
import com.grupo1.biometria.data.UrlServidor;
import com.grupo1.biometria.mapa.ClienteRecorridos;
import com.grupo1.biometria.mapa.Formato;
import com.grupo1.biometria.mapa.Paleta;
import com.grupo1.biometria.mapa.model.PuntoRecorrido;
import com.grupo1.biometria.mapa.model.RecorridoRespuesta;
import com.grupo1.biometria.util.Rol;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * H25: historial de mediciones del portador por día, como mediciones.html.
 * Un admin puede abrir el historial de otro usuario con EXTRA_ID_USUARIO.
 */
public class MedicionesActivity extends AppCompatActivity {

    private AuthRepository repositorio;
    private ClienteRecorridos cliente;

    private Spinner diasSpinner;
    private ProgressBar cargando;
    private TextView estado;
    private TextView resumen;
    private LinearLayout lista;
    private TextView subtitulo;

    private final List<String> dias = new ArrayList<>();
    private boolean cargandoDias;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repositorio = AuthRepositoryProvider.obtener(this);

        if (!repositorio.haySesion()) {
            irAlLogin();
            return;
        }
        int idUsuario = getIntent().getIntExtra(RecorridosActivity.EXTRA_ID_USUARIO, 0);
        if (Rol.esAdmin(repositorio.usuario()) && idUsuario <= 0) {
            startActivity(new Intent(this, AdminActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_mediciones);

        View cabecera = findViewById(R.id.mediciones_cabecera);
        Navegacion.aplicarInsetSuperior(cabecera, Navegacion.dp(cabecera, 8));

        diasSpinner = findViewById(R.id.mediciones_dia_spinner);
        cargando = findViewById(R.id.mediciones_cargando);
        estado = findViewById(R.id.mediciones_estado);
        resumen = findViewById(R.id.mediciones_resumen);
        lista = findViewById(R.id.mediciones_lista);
        subtitulo = findViewById(R.id.mediciones_subtitulo);

        if (idUsuario > 0) {
            subtitulo.setText(getIntent().getStringExtra(RecorridosActivity.EXTRA_NOMBRE_USUARIO) != null
                    ? "Historial de " + getIntent().getStringExtra(RecorridosActivity.EXTRA_NOMBRE_USUARIO)
                    : "Historial de otro portador");
        }

        cliente = new ClienteRecorridos(UrlServidor.url(this), () -> {
            SesionManager sesion = AuthRepositoryProvider.sesion();
            return sesion == null ? null : sesion.token();
        }, idUsuario > 0 ? idUsuario : null);

        findViewById(R.id.btn_volver_mediciones).setOnClickListener(v -> finish());
        diasSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (!cargandoDias) {
                    cargarDia(dias.get(position));
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        estado.setOnClickListener(v -> {
            if (estado.getVisibility() == View.VISIBLE) {
                cargarDias();
            }
        });

        cargarDias();
    }

    private void cargarDias() {
        cargandoDias = true;
        cargando.setVisibility(View.VISIBLE);
        estado.setVisibility(View.GONE);
        resumen.setVisibility(View.GONE);
        lista.removeAllViews();

        cliente.dias(new ClienteRecorridos.DiasCallback() {
            @Override
            public void onExito(List<String> recibidos) {
                cargando.setVisibility(View.GONE);
                dias.clear();
                if (recibidos != null) {
                    dias.addAll(recibidos);
                }
                if (dias.isEmpty()) {
                    cargandoDias = false;
                    mostrarEstado(getString(R.string.mediciones_sin_dias));
                    return;
                }
                cargandoDias = true;
                ArrayAdapter<String> adaptador = new ArrayAdapter<>(
                        MedicionesActivity.this, android.R.layout.simple_spinner_item, dias);
                adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                diasSpinner.setAdapter(adaptador);
                diasSpinner.setSelection(0);
                cargandoDias = false;
                cargarDia(dias.get(0));
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                cargandoDias = false;
                cargando.setVisibility(View.GONE);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irAlLogin();
                    return;
                }
                mostrarEstado(mensaje);
            }
        });
    }

    private void cargarDia(String dia) {
        if (dia == null || dia.trim().isEmpty()) {
            return;
        }
        cargando.setVisibility(View.VISIBLE);
        estado.setVisibility(View.GONE);
        resumen.setVisibility(View.GONE);
        lista.removeAllViews();

        cliente.recorrido(dia, dia, new ClienteRecorridos.RecorridoCallback() {
            @Override
            public void onExito(RecorridoRespuesta respuesta) {
                cargando.setVisibility(View.GONE);
                List<PuntoRecorrido> mediciones = respuesta.getMediciones();
                if (mediciones == null || mediciones.isEmpty()) {
                    mostrarEstado(getString(R.string.mediciones_sin_datos));
                    return;
                }
                mostrarResumen(mediciones);
                for (PuntoRecorrido punto : mediciones) {
                    lista.addView(fila(punto));
                }
            }

            @Override
            public void onError(String mensaje, boolean noAutorizado) {
                cargando.setVisibility(View.GONE);
                if (noAutorizado) {
                    cerrarSesionLocal();
                    irAlLogin();
                    return;
                }
                mostrarEstado(mensaje);
            }
        });
    }

    private void mostrarResumen(List<PuntoRecorrido> mediciones) {
        double suma = 0;
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (PuntoRecorrido p : mediciones) {
            suma += p.getValor();
            min = Math.min(min, p.getValor());
            max = Math.max(max, p.getValor());
        }
        double media = suma / mediciones.size();
        resumen.setText(getString(
                R.string.mediciones_resumen,
                mediciones.size(),
                Formato.valor(media),
                Formato.valor(min),
                Formato.valor(max)));
        resumen.setVisibility(View.VISIBLE);
    }

    private View fila(PuntoRecorrido punto) {
        TextView vista = new TextView(this);
        String categoria = Paleta.etiqueta(punto.getCategoria());
        String texto = Formato.fecha(punto.getFechaHora())
                + " | " + (punto.getNombreNodo().isEmpty() ? "Nodo " + punto.getIdNodo() : punto.getNombreNodo())
                + " | " + punto.getContaminante()
                + " | " + Formato.valor(punto.getValor()) + " " + punto.getUnidad()
                + " | " + categoria;
        vista.setText(texto);
        vista.setTextSize(12f);
        vista.setTextColor(getColor(R.color.ink));
        vista.setPadding(8, 8, 8, 8);
        return vista;
    }

    private void mostrarEstado(String mensaje) {
        estado.setText(mensaje == null ? "" : mensaje);
        estado.setVisibility(mensaje == null || mensaje.isEmpty() ? View.GONE : View.VISIBLE);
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
