const RADIO_TIERRA_M = 6378137;
const METROS_REFERENCIA = 30;
const TAMANO_TESELA = 256;

/** metros, latitud, zoom --> pixeles */
export function metrosAPixeles(metros, latitud, zoom) {
  const radianes = (Math.max(-85, Math.min(85, latitud)) * Math.PI) / 180;
  const metrosPorPixel = (Math.cos(radianes) * 2 * Math.PI * RADIO_TIERRA_M) / (TAMANO_TESELA * 2 ** zoom);
  return Math.max(1, metros / metrosPorPixel);
}

/** latitud, zoom --> pixeles de la referencia de 30 m */
export function pixelesReferencia(latitud, zoom) {
  return metrosAPixeles(METROS_REFERENCIA, latitud, zoom);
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
