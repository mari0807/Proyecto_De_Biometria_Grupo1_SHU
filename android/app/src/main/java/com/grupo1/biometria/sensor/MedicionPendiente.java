package com.grupo1.biometria.sensor;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Medición BLE pendiente de enviar. La ubicación puede ser null si aún no hay
 * fix GPS; se rellena cuando llega.
 */
public final class MedicionPendiente {
    public final String uuid;
    public final int major;
    public final int minor;
    public final String fechaHora;
    public Double latitud;
    public Double longitud;

    public MedicionPendiente(String uuid, int major, int minor, String fechaHora,
                             Double latitud, Double longitud) {
        this.uuid = uuid == null ? "" : uuid;
        this.major = major;
        this.minor = minor;
        this.fechaHora = fechaHora == null ? "" : fechaHora;
        this.latitud = latitud;
        this.longitud = longitud;
    }

    public JSONObject aJson() throws JSONException {
        return new JSONObject()
                .put("uuid", uuid)
                .put("major", major)
                .put("minor", minor)
                .put("fecha_hora", fechaHora)
                .put("latitud", latitud == null ? JSONObject.NULL : latitud)
                .put("longitud", longitud == null ? JSONObject.NULL : longitud);
    }

    public static MedicionPendiente desdeJson(JSONObject objeto) {
        return new MedicionPendiente(
                objeto.optString("uuid", ""),
                objeto.optInt("major", 0),
                objeto.optInt("minor", 0),
                objeto.optString("fecha_hora", ""),
                objeto.isNull("latitud") ? null : objeto.optDouble("latitud"),
                objeto.isNull("longitud") ? null : objeto.optDouble("longitud")
        );
    }
}
