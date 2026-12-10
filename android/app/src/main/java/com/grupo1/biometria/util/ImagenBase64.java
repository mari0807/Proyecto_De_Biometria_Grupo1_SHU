package com.grupo1.biometria.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Convierte una imagen elegida en el móvil a `data:image/jpeg;base64,...`,
 * que es el formato que acepta `PUT /api/perfil` (máx. 2 MB según el backend).
 *
 * La imagen se reduce antes de codificar: una foto de cámara de varios MB no
 * debe viajar entera desde el móvil.
 */
public final class ImagenBase64 {

    private static final int LADO_MAXIMO = 900;
    private static final int LIMITE_BYTES = 1_900_000;

    private ImagenBase64() {
    }

    /**
     * --------------------
     * contexto, uri --> dataUrl: Text | NULL
     * --------------------
     *
     * @return el data URL listo para la API, o {@code null} si no se pudo leer.
     */
    public static String deUri(Context contexto, Uri uri) {
        if (uri == null) {
            return null;
        }
        try {
            byte[] reducida = reducir(contexto, uri);
            if (reducida == null) {
                return null;
            }
            return "data:image/jpeg;base64,"
                    + Base64.encodeToString(reducida, Base64.NO_WRAP);
        } catch (IOException | OutOfMemoryError e) {
            return null;
        }
    }

    /** -------------------- contexto, uri --> jpeg: bytes | NULL -------------------- */
    private static byte[] reducir(Context contexto, Uri uri) throws IOException {
        BitmapFactory.Options medidas = new BitmapFactory.Options();
        medidas.inJustDecodeBounds = true;
        try (InputStream entrada = contexto.getContentResolver().openInputStream(uri)) {
            if (entrada == null) {
                return null;
            }
            BitmapFactory.decodeStream(entrada, null, medidas);
        }
        if (medidas.outWidth <= 0 || medidas.outHeight <= 0) {
            return null;
        }

        int escala = 1;
        while (medidas.outWidth / escala > LADO_MAXIMO * 2
                || medidas.outHeight / escala > LADO_MAXIMO * 2) {
            escala *= 2;
        }

        BitmapFactory.Options opciones = new BitmapFactory.Options();
        opciones.inSampleSize = escala;
        Bitmap original;
        try (InputStream entrada = contexto.getContentResolver().openInputStream(uri)) {
            if (entrada == null) {
                return null;
            }
            original = BitmapFactory.decodeStream(entrada, null, opciones);
        }
        if (original == null) {
            return null;
        }

        Bitmap ajustada = ajustar(original);
        byte[] datos = comprimir(ajustada, 82);
        if (datos != null && datos.length > LIMITE_BYTES) {
            datos = comprimir(ajustada, 55);
        }
        return datos;
    }

    /** -------------------- bitmap --> bitmapAjustado -------------------- */
    private static Bitmap ajustar(Bitmap original) {
        int ancho = original.getWidth();
        int alto = original.getHeight();
        int mayor = Math.max(ancho, alto);
        if (mayor <= LADO_MAXIMO) {
            return original;
        }
        float factor = LADO_MAXIMO / (float) mayor;
        Bitmap escalada = Bitmap.createScaledBitmap(original,
                Math.round(ancho * factor), Math.round(alto * factor), true);
        if (escalada != original) {
            original.recycle();
        }
        return escalada;
    }

    /** -------------------- bitmap, calidad --> jpeg: bytes -------------------- */
    private static byte[] comprimir(Bitmap bitmap, int calidad) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, calidad, salida);
        return salida.toByteArray();
    }
}
