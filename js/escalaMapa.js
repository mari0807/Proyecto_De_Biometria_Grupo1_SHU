const RADIO_TIERRA_M = 6378137;
/** Marcador del nodo: 30 m reales (alineado con PuntosOverlay Android). */
const METROS_REFERENCIA = 30;
/** Halo de interpolación / calor: 500 m reales para que la zona sea visible. */
const METROS_INTERPOLACION = 500;
const TAMANO_TESELA = 256;

/** metros, latitud, zoom --> pixeles (Web Mercator) */
export function metrosAPixeles(metros, latitud, zoom) {
  const radianes = (Math.max(-85, Math.min(85, latitud)) * Math.PI) / 180;
  const metrosPorPixel =
    (Math.cos(radianes) * 2 * Math.PI * RADIO_TIERRA_M) / (TAMANO_TESELA * 2 ** zoom);
  if (!(metrosPorPixel > 0)) return 0;
  return metros / metrosPorPixel;
}

/** latitud, zoom --> pixeles de la referencia de 30 m (marcador) */
export function pixelesReferencia(latitud, zoom) {
  return metrosAPixeles(METROS_REFERENCIA, latitud, zoom);
}

/** latitud, zoom --> pixeles del radio de interpolación (500 m) */
export function pixelesInterpolacion(latitud, zoom) {
  return metrosAPixeles(METROS_INTERPOLACION, latitud, zoom);
}

/** geolocalización, dos puntos --> metros */
export function distanciaMetros(a, b) {
  const media = ((a[0] + b[0]) / 2) * (Math.PI / 180);
  const dLat = ((b[0] - a[0]) * Math.PI) / 180;
  const dLng = ((b[1] - a[1]) * Math.PI) / 180;
  return (
    2 *
    RADIO_TIERRA_M *
    Math.asin(
      Math.sqrt(
        Math.sin(dLat / 2) ** 2 +
          Math.cos(media) * Math.cos((b[0] * Math.PI) / 180) * Math.sin(dLng / 2) ** 2
      )
    )
  );
}

export const REFERENCIA_METROS = METROS_REFERENCIA;
export const INTERPOLACION_METROS = METROS_INTERPOLACION;
