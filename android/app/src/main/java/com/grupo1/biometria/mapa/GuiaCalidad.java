package com.grupo1.biometria.mapa;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * --------------------
 * CD: GuiaCalidad = (
 *   consejo(Text, Text) --> Text,
 *   etiqueta(Text) --> Text,
 *   perfiles() --> [ Text ],
 *   explicacion() --> Map<Text, Text>
 * )
 * CC: Catálogo local de H35, paralelo a `Pagina web/js/guiaCalidad.js`.
 *     Categoría y color siguen viniendo de UMBRAL en el backend; sin red ni BD.
 * GR: Solo datos inmutables; sin estado mutable ni hilos.
 * --------------------
 */
public final class GuiaCalidad {

    public static final String PERFIL_GENERAL = "general";
    public static final String PERFIL_NINOS_MAYORES = "ninos_mayores";
    public static final String PERFIL_RESPIRATORIO = "respiratorio";

    private static final String[] PERFILES = {
            PERFIL_GENERAL, PERFIL_NINOS_MAYORES, PERFIL_RESPIRATORIO
    };

    private static final Map<String, Map<String, String>> CONSEJOS;

    static {
        Map<String, Map<String, String>> catalogo = new LinkedHashMap<>();
        catalogo.put("buena", consejos(
                "Aire favorable: puedes caminar, correr o jugar al aire libre sin precauciones especiales.",
                "Aire favorable: momento adecuado para paseos y juegos al aire libre, con descansos habituales.",
                "Aire favorable: puedes salir con normalidad; sigue tu plan de tratamiento si lo tienes prescrito."));
        catalogo.put("moderada", consejos(
                "Aire aceptable: reduces la intensidad o la duración del ejercicio si notas molestias.",
                "Aire aceptable: prefiere paseos tranquilos y evita esfuerzos largos en horas de más tráfico o sol.",
                "Aire aceptable: modera el esfuerzo y lleva tu inhalador por si aparecen síntomas."));
        catalogo.put("mala", consejos(
                "Aire desfavorable: evita correr o hacer deporte intenso al aire libre y elige rutas menos transitadas.",
                "Aire desfavorable: limita la actividad exterior de niños y mayores y prioriza espacios interiores.",
                "Aire desfavorable: permanece preferiblemente en interior y limita el esfuerzo; consulta si empeoran los síntomas."));
        catalogo.put("muy_mala", consejos(
                "Aire muy desfavorable: evita salir al aire libre y mantén cerradas las ventanas en horas punta.",
                "Aire muy desfavorable: no realices actividades exteriores con niños ni personas mayores.",
                "Aire muy desfavorable: quédate en interior, evita esfuerzos y sigue las indicaciones de tu profesional de salud."));
        catalogo.put("sin_datos", consejos(
                "Sin medición reciente: consulta de nuevo más tarde o elige otra zona del mapa.",
                "Sin medición reciente: no hay datos para recomendar actividad; vuelve a consultar más tarde.",
                "Sin medición reciente: no hay datos para valorar el riesgo; actúa con prudencia hasta nueva lectura."));
        CONSEJOS = Collections.unmodifiableMap(catalogo);
    }

    private GuiaCalidad() {
    }

    /** -------------------- general, ninos_mayores, respiratorio --> consejos() --> Map -------------------- */
    private static Map<String, String> consejos(String general, String ninosMayores, String respiratorio) {
        Map<String, String> porPerfil = new LinkedHashMap<>();
        porPerfil.put(PERFIL_GENERAL, general);
        porPerfil.put(PERFIL_NINOS_MAYORES, ninosMayores);
        porPerfil.put(PERFIL_RESPIRATORIO, respiratorio);
        return Collections.unmodifiableMap(porPerfil);
    }

    /** -------------------- () --> perfiles() --> [ Text ] -------------------- */
    public static String[] perfiles() {
        return PERFILES.clone();
    }

    /** -------------------- perfil: Text --> etiquetaPerfil() --> Text -------------------- */
    public static String etiquetaPerfil(String perfil) {
        if (PERFIL_NINOS_MAYORES.equals(perfil)) return "Niños y mayores";
        if (PERFIL_RESPIRATORIO.equals(perfil)) return "Problemas respiratorios";
        return "Público general";
    }

    /** -------------------- categoria: Text --> etiquetaCategoria() --> Text -------------------- */
    public static String etiquetaCategoria(String categoria) {
        if (CONSEJOS.containsKey(categoria)) return Paleta.etiqueta(categoria);
        return "Sin datos";
    }

    /** -------------------- categoria: Text, perfil: Text --> consejo() --> Text -------------------- */
    public static String consejo(String categoria, String perfil) {
        Map<String, String> porPerfil = CONSEJOS.get(categoria);
        if (porPerfil == null) porPerfil = CONSEJOS.get("sin_datos");
        String mensaje = porPerfil.get(perfil);
        return mensaje == null ? porPerfil.get(PERFIL_GENERAL) : mensaje;
    }

    /** -------------------- () --> explicacion() --> Map<Text, Text> -------------------- */
    public static Map<String, String> explicacion() {
        Map<String, String> explicacion = new LinkedHashMap<>();
        explicacion.put("bruto", "Valor bruto: lectura directa del sensor sin suavizar.");
        explicacion.put("calibrado", "Valor calibrado: media móvil exponencial (EMA, α = 0,3) sobre las lecturas del sensor portador; es el valor que determina el color y la categoría.");
        explicacion.put("oficiales", "Las estaciones oficiales muestran su valor publicado sin suavizar: no se les aplica la EMA.");
        return Collections.unmodifiableMap(explicacion);
    }
}
