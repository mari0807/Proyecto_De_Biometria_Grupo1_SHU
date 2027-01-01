package com.grupo1.biometria.mapa;

import com.grupo1.biometria.mapa.model.PuntoMapa;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * --------------------
 * CD: FiltrosMapa = ( Filtros --> consulta: Text ), ( [ PuntoMapa ] x Capas --> [ PuntoMapa ] )
 * CC: Catálogo local de CONTAMINANTE/UMBRAL (`bd/plesk/seed.sql:48-81`) y validación de
 *     `ApiMapa.php` / `filtrosMapa.js`; filtro de capas independiente de H32.
 * GR: Clase inmutable y pura, sin dependencias Android; segura entre hilos.
 * --------------------
 */
public final class FiltrosMapa {
    public static final List<String> CONTAMINANTES =
            java.util.Collections.unmodifiableList(Arrays.asList("CO2", "PM2.5", "NO2", "O3"));
    public static final List<String> ORIGENES =
            java.util.Collections.unmodifiableList(Arrays.asList("ambos", "portador", "oficial"));
    public static final List<String> CATEGORIAS =
            java.util.Collections.unmodifiableList(
                    Arrays.asList("buena", "moderada", "mala", "muy_mala", "sin_datos"));
    public static final List<String> ANTIGUEDADES =
            java.util.Collections.unmodifiableList(Arrays.asList("todo", "24h", "7d", "30d"));

    private static final Map<String, Long> HORAS = Map.of(
            "todo", 0L, "24h", 24L, "7d", 168L, "30d", 720L);

    private final String contaminante;
    private final String origen;
    private final String categoria;
    private final String antiguedad;

    /** -------------------- contaminante, origen, categoria, antiguedad: Text --> FiltrosMapa -------------------- */
    public FiltrosMapa(String contaminante, String origen, String categoria, String antiguedad) {
        this.contaminante = contaminante == null ? "" : contaminante.trim();
        this.origen = origen == null || origen.trim().isEmpty() ? "ambos" : origen.trim().toLowerCase(Locale.ROOT);
        this.categoria = categoria == null ? "" : categoria.trim().toLowerCase(Locale.ROOT);
        this.antiguedad = antiguedad == null || antiguedad.trim().isEmpty() ? "todo" : antiguedad.trim();
    }

    /** -------------------- () --> FiltrosMapa -------------------- */
    public static FiltrosMapa vacios() {
        return new FiltrosMapa("", "ambos", "", "todo");
    }

    public String contaminante() { return contaminante; }
    public String origen() { return origen; }
    public String categoria() { return categoria; }
    public String antiguedad() { return antiguedad; }

    /** -------------------- () --> consulta: Text -------------------- */
    public String consulta() {
        StringBuilder consulta = new StringBuilder();
        anadir(consulta, "contaminante", contaminanteValido() ? contaminante : "");
        anadir(consulta, "origen", ORIGENES.contains(origen) && !"ambos".equals(origen) ? origen : "");
        anadir(consulta, "categoria", CATEGORIAS.contains(categoria) ? categoria : "");
        Long horas = HORAS.get(antiguedad);
        anadir(consulta, "desde", horas == null || horas == 0L ? "" : desdeUtc(horas, System.currentTimeMillis()));
        return consulta.toString();
    }

    /** -------------------- horas: N, ahoraMs: N --> UTC: Text -------------------- */
    public static String desdeUtc(long horas, long ahoraMs) {
        SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        formato.setTimeZone(TimeZone.getTimeZone("UTC"));
        return formato.format(new Date(ahoraMs - horas * 3600000L));
    }

    /** -------------------- consulta, clave, valor: Text --> () -------------------- */
    private static void anadir(StringBuilder consulta, String clave, String valor) {
        if (valor == null || valor.isEmpty()) return;
        if (consulta.length() > 0) consulta.append('&');
        consulta.append(clave).append('=').append(codificar(valor));
    }

    /** -------------------- texto: Text --> codificado: Text -------------------- */
    private static String codificar(String texto) {
        try {
            return URLEncoder.encode(texto, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return texto;
        }
    }

    private boolean contaminanteValido() {
        for (String catalogo : CONTAMINANTES) {
            if (catalogo.equalsIgnoreCase(contaminante)) return true;
        }
        return false;
    }

    /** -------------------- () --> Capas -------------------- */
    public static Capas capasPorDefecto() {
        return new Capas(true, true, true);
    }

    /** -------------------- punto: PuntoMapa --> esOficial: B -------------------- */
    public static boolean esOficial(PuntoMapa punto) {
        return punto != null && punto.esOficial();
    }

    /** -------------------- puntos: [ PuntoMapa ], capas: Capas --> ResultadoCapas -------------------- */
    public static ResultadoCapas separarCapas(List<PuntoMapa> puntos, Capas capas) {
        List<PuntoMapa> lista = puntos == null ? java.util.Collections.emptyList() : puntos;
        Capas visiblesCapas = capas == null ? capasPorDefecto() : capas;
        List<PuntoMapa> calor = visiblesCapas.calor ? new ArrayList<>(lista) : new ArrayList<>();
        List<PuntoMapa> marcadores = new ArrayList<>();
        for (PuntoMapa punto : lista) {
            boolean oficial = esOficial(punto);
            if ((visiblesCapas.marcadores && !oficial) || (visiblesCapas.estaciones && oficial)) {
                marcadores.add(punto);
            }
        }
        Set<PuntoMapa> union = new LinkedHashSet<>(calor);
        union.addAll(marcadores);
        return new ResultadoCapas(calor, marcadores, new ArrayList<>(union));
    }

    /** -------------------- calor, marcadores, estaciones: B --> Capas -------------------- */
    public static final class Capas {
        public final boolean calor;
        public final boolean marcadores;
        public final boolean estaciones;

        public Capas(boolean calor, boolean marcadores, boolean estaciones) {
            this.calor = calor;
            this.marcadores = marcadores;
            this.estaciones = estaciones;
        }
    }

    /** -------------------- calor, marcadores, visibles: [ PuntoMapa ] --> ResultadoCapas -------------------- */
    public static final class ResultadoCapas {
        public final List<PuntoMapa> calor;
        public final List<PuntoMapa> marcadores;
        public final List<PuntoMapa> visibles;

        public ResultadoCapas(List<PuntoMapa> calor, List<PuntoMapa> marcadores, List<PuntoMapa> visibles) {
            this.calor = java.util.Collections.unmodifiableList(calor);
            this.marcadores = java.util.Collections.unmodifiableList(marcadores);
            this.visibles = java.util.Collections.unmodifiableList(visibles);
        }
    }
}
