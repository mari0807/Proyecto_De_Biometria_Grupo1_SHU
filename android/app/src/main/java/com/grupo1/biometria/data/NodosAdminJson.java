package com.grupo1.biometria.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Parser de las respuestas de /api/nodos para el panel de administración.
 */
public final class NodosAdminJson {
    private NodosAdminJson() {
    }

    public static boolean ok(String json) {
        try {
            return new JSONObject(json).optBoolean("ok", false);
        } catch (JSONException e) {
            return false;
        }
    }

    public static String mensaje(String json, String porDefecto) {
        try {
            String mensaje = new JSONObject(json).optString("mensaje", "");
            return mensaje.isEmpty() ? porDefecto : mensaje;
        } catch (JSONException e) {
            return porDefecto;
        }
    }

    public static List<NodoAdmin> nodos(String json) throws JSONException {
        JSONObject obj = new JSONObject(json);
        JSONArray arr = obj.optJSONArray("nodos");
        List<NodoAdmin> nodos = new ArrayList<>();
        if (arr == null) {
            return nodos;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject n = arr.optJSONObject(i);
            if (n == null) {
                continue;
            }
            nodos.add(new NodoAdmin(
                    n.optInt("id_nodo", 0),
                    n.optString("uuid", ""),
                    n.optInt("major", 0),
                    n.optString("nombre", ""),
                    n.optInt("id_contaminante", 0),
                    n.isNull("id_usuario") ? null : n.optInt("id_usuario", 0),
                    n.optString("portador", ""),
                    n.optBoolean("activo", false),
                    n.optString("estado_bd", n.optString("estado", "")),
                    n.optString("ubicacion", "")
            ));
        }
        return nodos;
    }

    public static List<Contaminante> contaminantes(String json) throws JSONException {
        JSONObject obj = new JSONObject(json);
        JSONArray arr = obj.optJSONArray("contaminantes");
        List<Contaminante> lista = new ArrayList<>();
        if (arr == null) {
            return lista;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject c = arr.optJSONObject(i);
            if (c == null) {
                continue;
            }
            lista.add(new Contaminante(
                    c.optInt("id_contaminante", 0),
                    c.optString("nombre", ""),
                    c.optString("unidad_medida", "")
            ));
        }
        return lista;
    }
}
