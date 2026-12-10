package com.grupo1.biometria.sensor;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Cola persistente de mediciones pendientes (SharedPreferences + JSON).
 */
public final class ColaMediciones {
    private static final String PREFS = "cola_mediciones";
    private static final String CLAVE = "pendientes";
    private static final int MAXIMO = 500;

    private final SharedPreferences preferencias;
    private final List<MedicionPendiente> items = new ArrayList<>();

    public ColaMediciones(Context contexto) {
        preferencias = contexto.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        cargar();
    }

    public synchronized void agregar(MedicionPendiente medicion) {
        items.add(medicion);
        while (items.size() > MAXIMO) {
            items.remove(0);
        }
        guardar();
    }

    public synchronized int tamano() {
        return items.size();
    }

    public synchronized MedicionPendiente primera() {
        return items.isEmpty() ? null : items.get(0);
    }

    public synchronized void eliminar(MedicionPendiente medicion) {
        items.remove(medicion);
        guardar();
    }

    /** Rellena la ubicación de las mediciones que esperaban GPS. */
    public synchronized void fijarUbicacion(double latitud, double longitud) {
        boolean cambiado = false;
        for (MedicionPendiente medicion : items) {
            if (medicion.latitud == null || medicion.longitud == null) {
                medicion.latitud = latitud;
                medicion.longitud = longitud;
                cambiado = true;
            }
        }
        if (cambiado) {
            guardar();
        }
    }

    private void cargar() {
        items.clear();
        String crudo = preferencias.getString(CLAVE, "[]");
        try {
            JSONArray array = new JSONArray(crudo);
            for (int i = 0; i < array.length(); i++) {
                JSONObject objeto = array.optJSONObject(i);
                if (objeto != null) {
                    items.add(MedicionPendiente.desdeJson(objeto));
                }
            }
        } catch (Exception ignored) {
            items.clear();
        }
    }

    private void guardar() {
        JSONArray array = new JSONArray();
        for (MedicionPendiente medicion : items) {
            try {
                array.put(medicion.aJson());
            } catch (Exception ignored) {
                // Si falla una, se conserva el resto.
            }
        }
        preferencias.edit().putString(CLAVE, array.toString()).apply();
    }
}
