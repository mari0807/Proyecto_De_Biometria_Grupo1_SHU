package com.grupo1.biometria.mapa;

import com.grupo1.biometria.mapa.model.PuntoRecorrido;
import com.grupo1.biometria.mapa.model.RecorridoRespuesta;
import com.grupo1.biometria.mapa.model.TramoRecorrido;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * --------------------
 * CD: RecorridosJson = ( json: Text --> [ Text ], json: Text --> RecorridoRespuesta )
 * CC: Espejo del contrato ApiRecorridos.php; ok=false se traduce a mensaje.
 * GR: Sin estado; se ejecuta en el hilo de red.
 * --------------------
 */
public final class RecorridosJson {
    private RecorridosJson() {
    }

    /** -------------------- json: Text --> ok: B -------------------- */
    public static boolean ok(String json) {
        try {
            return new JSONObject(json).optBoolean("ok", false);
        } catch (JSONException e) {
            return false;
        }
    }

    /** -------------------- json: Text --> mensaje: Text -------------------- */
    public static String mensaje(String json, String porDefecto) {
        try {
            String mensaje = new JSONObject(json).optString("mensaje", "");
            return mensaje == null || mensaje.isEmpty() ? porDefecto : mensaje;
        } catch (JSONException e) {
            return porDefecto;
        }
    }

    /** -------------------- json: Text --> dias: [ Text ] -------------------- */
    public static List<String> dias(String json) throws JSONException {
        JSONArray array = new JSONObject(json).optJSONArray("dias");
        List<String> dias = new ArrayList<>();
        if (array == null) {
            return dias;
        }
        for (int i = 0; i < array.length(); i++) {
            String dia = array.optString(i, "");
            if (dia != null && !dia.isEmpty()) {
                dias.add(dia);
            }
        }
        return dias;
    }

    /** -------------------- json: Text --> recorrido: RecorridoRespuesta -------------------- */
    public static RecorridoRespuesta respuesta(String json) throws JSONException {
        JSONObject obj = new JSONObject(json);
        List<TramoRecorrido> tramos = new ArrayList<>();
        JSONArray tramosJson = obj.optJSONArray("tramos");
        if (tramosJson != null) {
            for (int i = 0; i < tramosJson.length(); i++) {
                JSONObject item = tramosJson.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                tramos.add(new TramoRecorrido(
                        item.optInt("id", i + 1),
                        numero(item, "distancia_m"),
                        puntos(item.optJSONArray("puntos"))
                ));
            }
        }

        return new RecorridoRespuesta(
                obj.optBoolean("ok", false),
                texto(obj, "mensaje"),
                dias(json),
                textoNulo(obj, "desde"),
                textoNulo(obj, "hasta"),
                numero(obj, "distancia_total_m"),
                tramos,
                puntos(obj.optJSONArray("mediciones"))
        );
    }

    /** -------------------- array: JSONArray? --> puntos: [ PuntoRecorrido ] -------------------- */
    private static List<PuntoRecorrido> puntos(JSONArray array) throws JSONException {
        List<PuntoRecorrido> puntos = new ArrayList<>();
        if (array == null) {
            return puntos;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) {
                continue;
            }
            puntos.add(new PuntoRecorrido(
                    item.optInt("id_medicion"),
                    item.optInt("id_nodo"),
                    texto(item, "nombre_nodo"),
                    numero(item, "valor"),
                    texto(item, "fecha_hora"),
                    numero(item, "latitud"),
                    numero(item, "longitud"),
                    texto(item, "contaminante"),
                    texto(item, "unidad"),
                    texto(item, "categoria"),
                    textoNulo(item, "color")
            ));
        }
        return puntos;
    }

    /** -------------------- obj: JSONObject, clave: Text --> numero: R -------------------- */
    private static double numero(JSONObject obj, String clave) {
        Object valor = obj.opt(clave);
        if (valor instanceof Number) {
            double numero = ((Number) valor).doubleValue();
            return Double.isFinite(numero) ? numero : 0d;
        }
        if (valor instanceof String) {
            try {
                double numero = Double.parseDouble(((String) valor).trim());
                return Double.isFinite(numero) ? numero : 0d;
            } catch (NumberFormatException e) {
                return 0d;
            }
        }
        return 0d;
    }

    /** -------------------- obj: JSONObject, clave: Text --> texto: Text -------------------- */
    private static String texto(JSONObject obj, String clave) {
        String valor = textoNulo(obj, clave);
        return valor == null ? "" : valor;
    }

    /** -------------------- obj: JSONObject, clave: Text --> texto: Text? -------------------- */
    private static String textoNulo(JSONObject obj, String clave) {
        Object valor = obj.opt(clave);
        if (valor == null || valor == JSONObject.NULL) {
            return null;
        }
        String texto = String.valueOf(valor);
        return texto.isEmpty() ? null : texto;
    }
}
