package com.grupo1.biometria.sensor;

import com.grupo1.biometria.sensor.model.MiSensor;
import com.grupo1.biometria.sensor.model.UltimaMedicion;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * --------------------
 * CD: SensorJson = ( json: Text --> MiSensor | NULL, json: Text --> B,
 *                    json: Text --> Text )
 * CC: Espejo del contrato de doc/H18_Android_MiSensor.md; ok=false se traduce
 *     a mensaje en ClienteSensor.
 * GR: Sin estado; se ejecuta en el hilo de red.
 * --------------------
 */
public final class SensorJson {
    private SensorJson() {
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

    /** -------------------- json: Text --> sensor: MiSensor | NULL -------------------- */
    public static MiSensor sensor(String json) throws JSONException {
        JSONObject obj = new JSONObject(json).optJSONObject("sensor");
        if (obj == null) {
            return null;
        }
        JSONObject medicionObj = obj.optJSONObject("ultima_medicion");
        UltimaMedicion ultimaMedicion = medicionObj == null ? null : ultimaMedicion(medicionObj);
        return new MiSensor(
                obj.optInt("id_nodo"),
                obj.optString("uuid", ""),
                obj.optInt("major", 0),
                obj.optString("nombre", ""),
                obj.optBoolean("vinculado", true),
                obj.optBoolean("enchufado", false),
                ultimaMedicion
        );
    }

    /** -------------------- obj: JSONObject --> medicion: UltimaMedicion -------------------- */
    private static UltimaMedicion ultimaMedicion(JSONObject obj) {
        return new UltimaMedicion(
                obj.optDouble("valor", 0),
                obj.optString("unidad", ""),
                obj.optString("contaminante", ""),
                obj.optString("fecha_hora", ""),
                obj.optString("categoria", "sin_datos"),
                obj.optString("color", "")
        );
    }
}
