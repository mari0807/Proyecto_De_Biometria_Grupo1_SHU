/*
 * Catálogo de categorías, consejos por perfil y explicación de calibración (H35).
 * Notación: Software_Engineering_Spec.md. Sin dependencias de red ni de BD.
 */

export const CATEGORIAS_CALIDAD = [
  { clave: "buena", etiqueta: "Buena", descripcion: "Niveles bajos; disfruta del aire libre con normalidad." },
  { clave: "moderada", etiqueta: "Moderada", descripcion: "Niveles intermedios; reduce el esfuerzo prolongado al aire libre." },
  { clave: "mala", etiqueta: "Mala", descripcion: "Niveles elevados; conviene limitar la actividad física exterior." },
  { clave: "muy_mala", etiqueta: "Muy mala", descripcion: "Niveles muy elevados; evita permanecer al aire libre." },
  { clave: "sin_datos", etiqueta: "Sin datos", descripcion: "Todavía no hay una medición válida para esta zona." },
];

export const PERFILES_CALIDAD = [
  { clave: "general", etiqueta: "Público general" },
  { clave: "ninos_mayores", etiqueta: "Niños y mayores" },
  { clave: "respiratorio", etiqueta: "Problemas respiratorios" },
];

const CONSEJOS = {
  buena: {
    general: "Aire favorable: puedes caminar, correr o jugar al aire libre sin precauciones especiales.",
    ninos_mayores: "Aire favorable: momento adecuado para paseos y juegos al aire libre, con descansos habituales.",
    respiratorio: "Aire favorable: puedes salir con normalidad; sigue tu plan de tratamiento si lo tienes prescrito.",
  },
  moderada: {
    general: "Aire aceptable: reduces la intensidad o la duración del ejercicio si notas molestias.",
    ninos_mayores: "Aire aceptable: prefiere paseos tranquilos y evita esfuerzos largos en horas de más tráfico o sol.",
    respiratorio: "Aire aceptable: modera el esfuerzo y lleva tu inhalador por si aparecen síntomas.",
  },
  mala: {
    general: "Aire desfavorable: evita correr o hacer deporte intenso al aire libre y elige rutas menos transitadas.",
    ninos_mayores: "Aire desfavorable: limita la actividad exterior de niños y mayores y prioriza espacios interiores.",
    respiratorio: "Aire desfavorable: permanece preferiblemente en interior y limita el esfuerzo; consulta si empeoran los síntomas.",
  },
  muy_mala: {
    general: "Aire muy desfavorable: evita salir al aire libre y mantén cerradas las ventanas en horas punta.",
    ninos_mayores: "Aire muy desfavorable: no realices actividades exteriores con niños ni personas mayores.",
    respiratorio: "Aire muy desfavorable: quédate en interior, evita esfuerzos y sigue las indicaciones de tu profesional de salud.",
  },
  sin_datos: {
    general: "Sin medición reciente: consulta de nuevo más tarde o elige otra zona del mapa.",
    ninos_mayores: "Sin medición reciente: no hay datos para recomendar actividad; vuelve a consultar más tarde.",
    respiratorio: "Sin medición reciente: no hay datos para valorar el riesgo; actúa con prudencia hasta nueva lectura.",
  },
};

/*
 * --------------------
 * categoria: Text --> categoriaConocida() --> B
 * --------------------
 */
export function categoriaConocida(categoria) {
  return Object.prototype.hasOwnProperty.call(CONSEJOS, String(categoria || ""));
}

/*
 * --------------------
 * perfil: Text --> perfilConocido() --> B
 * --------------------
 */
export function perfilConocido(perfil) {
  return PERFILES_CALIDAD.some((p) => p.clave === perfil);
}

/*
 * --------------------
 * categoria: Text, perfil: Text -->
 *   consejoPara() --> Text
 * --------------------
 */
export function consejoPara(categoria, perfil = "general") {
  const claveCategoria = categoriaConocida(categoria) ? categoria : "sin_datos";
  const clavePerfil = perfilConocido(perfil) ? perfil : "general";
  return CONSEJOS[claveCategoria][clavePerfil];
}

/*
 * --------------------
 * categoria: Text --> etiquetaCategoria() --> Text
 * --------------------
 */
export function etiquetaCategoria(categoria) {
  return CATEGORIAS_CALIDAD.find((c) => c.clave === categoria)?.etiqueta || "Sin datos";
}

/*
 * --------------------
 * () --> explicacionCalibracion() --> { bruto, calibrado, oficiales }
 * --------------------
 */
export function explicacionCalibracion() {
  return {
    bruto: "Valor bruto: lectura directa del sensor sin suavizar.",
    calibrado: "Valor calibrado: media móvil exponencial (EMA, α = 0,3) sobre las lecturas del sensor portador; es el valor que determina el color y la categoría.",
    oficiales: "Las estaciones oficiales muestran su valor publicado sin suavizar: no se les aplica la EMA.",
  };
}
