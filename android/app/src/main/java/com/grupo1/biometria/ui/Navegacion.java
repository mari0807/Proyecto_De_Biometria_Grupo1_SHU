package com.grupo1.biometria.ui;

import android.content.Intent;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.grupo1.biometria.R;
import com.grupo1.biometria.data.AuthRepositoryProvider;
import com.grupo1.biometria.data.Usuario;
import com.grupo1.biometria.util.Rol;

/**
 * Barra de navegación inferior común a las pantallas principales.
 *
 * Pestañas: Mapa · Perfil (+ Usuarios para administradores). Cada pantalla se
 * declara a sí misma con {@link #configurar}, y al cambiar de pestaña se
 * cierra la actual: así el botón "atrás" del móvil no acumula pantallas.
 */
public final class Navegacion {

    private Navegacion() {
    }

    /**
     * --------------------
     * actividad, barra, activo --> configurar_barra() -->
     * --------------------
     */
    public static void configurar(AppCompatActivity actividad,
                                  BottomNavigationView barra,
                                  int pestañaActiva) {
        Usuario usuario = AuthRepositoryProvider.obtener(actividad).usuario();
        boolean admin = Rol.esAdmin(usuario);

        // Un administrador no usa el mapa ciudadano (MainActivity lo redirige),
        // así que se le oculta esa pestaña y se le muestra la de usuarios.
        barra.getMenu().findItem(R.id.nav_mapa).setVisible(!admin);
        barra.getMenu().findItem(R.id.nav_usuarios).setVisible(admin);

        // Primero se fija la pestaña y después el listener, para que al abrir
        // la pantalla no se dispare una navegación.
        barra.setSelectedItemId(pestañaActiva);
        barra.setOnItemSelectedListener(item -> {
            int destino = item.getItemId();
            if (destino == pestañaActiva) {
                return true;
            }
            Class<?> pantalla = destino == R.id.nav_mapa
                    ? MainActivity.class
                    : destino == R.id.nav_avisos
                    ? NotificacionesActivity.class
                    : destino == R.id.nav_soporte
                    ? SoporteActivity.class
                    : destino == R.id.nav_usuarios
                    ? AdminActivity.class
                    : PerfilActivity.class;
            actividad.startActivity(new Intent(actividad, pantalla));
            actividad.finish();
            return true;
        });
    }

    /**
     * --------------------
     * vista, paddingBase --> aplicar_inset_superior() -->
     * --------------------
     *
     * Reserva el alto real de la barra de estado (notificaciones y cámara),
     * que cambia según el dispositivo, sobre el padding indicado en px.
     */
    public static void aplicarInsetSuperior(View vista, int paddingBase) {
        ViewCompat.setOnApplyWindowInsetsListener(vista, (v, insets) -> {
            int barra = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            v.setPadding(v.getPaddingLeft(), paddingBase + barra,
                    v.getPaddingRight(), v.getPaddingBottom());
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(vista);
    }

    /**
     * --------------------
     * vista, valorDp --> pixeles: N --------------------
     */
    public static int dp(View vista, int valorDp) {
        return Math.round(valorDp * vista.getResources().getDisplayMetrics().density);
    }
}
