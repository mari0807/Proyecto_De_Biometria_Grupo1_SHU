package com.grupo1.biometria.data;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NodosAdminJsonTest {
    @Test
    public void parseaNodosYContaminantes() throws Exception {
        String nodosJson = "{\"ok\":true,\"nodos\":["
                + "{\"id_nodo\":1,\"uuid\":\"45505347-2d47-5449-202d-4f3320202020\","
                + "\"major\":1,\"nombre\":\"Beacon-Mari\",\"id_contaminante\":4,"
                + "\"id_usuario\":null,\"portador\":\"Sin portador\",\"activo\":true,"
                + "\"estado_bd\":\"activo\",\"ubicacion\":\"38.99, -0.16\"}]}";

        List<NodoAdmin> nodos = NodosAdminJson.nodos(nodosJson);
        assertEquals(1, nodos.size());
        NodoAdmin nodo = nodos.get(0);
        assertEquals(1, nodo.idNodo);
        assertEquals("45505347-2d47-5449-202d-4f3320202020", nodo.uuid);
        assertEquals(1, nodo.major);
        assertEquals(4, nodo.idContaminante);
        assertNull(nodo.idUsuario);
        assertTrue(nodo.activo);
        assertEquals("activo", nodo.estadoBd);

        String contaminantesJson = "{\"ok\":true,\"contaminantes\":["
                + "{\"id_contaminante\":1,\"nombre\":\"CO2\",\"unidad_medida\":\"ppm\"},"
                + "{\"id_contaminante\":4,\"nombre\":\"O3\",\"unidad_medida\":\"ppb\"}]}";
        List<Contaminante> contaminantes = NodosAdminJson.contaminantes(contaminantesJson);
        assertEquals(2, contaminantes.size());
        assertEquals("O3 (ppb)", contaminantes.get(1).etiqueta());
    }

    @Test
    public void leeMensajesDeError() {
        assertFalse(NodosAdminJson.ok("{\"ok\":false,\"mensaje\":\"Duplicado\"}"));
        assertEquals("Duplicado", NodosAdminJson.mensaje("{\"ok\":false,\"mensaje\":\"Duplicado\"}", "x"));
        assertEquals("x", NodosAdminJson.mensaje("no-json", "x"));
    }
}
