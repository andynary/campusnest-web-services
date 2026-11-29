package edu.upc.campusnest.service;

import edu.upc.campusnest.agent.service.AgentDraftStore;
import edu.upc.campusnest.dto.response.ApplicationDraftResponse;
import edu.upc.campusnest.dto.response.ListingDraftResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * US 22 y 23: el borrador es lo que impide que el modelo ejecute una accion sensible por su cuenta. Solo se
 * confirma UNA vez, solo lo confirma su duenio y solo si es el ultimo que se preparo.
 */
class AgentDraftStoreTest {

    private final AgentDraftStore store = new AgentDraftStore();

    private static ListingDraftResponse listing(String id) {
        return new ListingDraftResponse(id, 10L, "Casa San Miguel", "San Miguel", "Cuarto", null,
                new BigDecimal("650"), false, false, List.of(), List.of());
    }

    private static ApplicationDraftResponse application(String id) {
        return new ApplicationDraftResponse(id, 7L, "Cuarto del fondo", "Santiago de Surco",
                new BigDecimal("780"), true, false);
    }

    @Test
    void elBorradorDeUnaPublicacionSeConfirmaUnaSolaVez() {
        store.saveListing("ana@upc.edu.pe", listing("d1"));

        assertEquals("d1", store.takeListing("ana@upc.edu.pe", "d1").orElseThrow().id());
        assertTrue(store.takeListing("ana@upc.edu.pe", "d1").isEmpty());
    }

    @Test
    void elBorradorDeUnaPostulacionSeConfirmaUnaSolaVez() {
        store.saveApplication("maria@upc.edu.pe", application("a1"));

        assertEquals(7L, store.takeApplication("maria@upc.edu.pe", "a1").orElseThrow().roomId());
        assertTrue(store.takeApplication("maria@upc.edu.pe", "a1").isEmpty());
    }

    @Test
    void otraPersonaNoPuedeConfirmarElBorradorAjeno() {
        store.saveListing("ana@upc.edu.pe", listing("d1"));
        store.saveApplication("maria@upc.edu.pe", application("a1"));

        assertTrue(store.takeListing("otro@upc.edu.pe", "d1").isEmpty());
        assertTrue(store.takeApplication("otra@upc.edu.pe", "a1").isEmpty());
        // el borrador del duenio sigue intacto
        assertTrue(store.takeListing("ana@upc.edu.pe", "d1").isPresent());
    }

    @Test
    void unIdDistintoNoConfirmaElBorrador() {
        store.saveListing("ana@upc.edu.pe", listing("d1"));

        assertTrue(store.takeListing("ana@upc.edu.pe", "otro-id").isEmpty());
        assertTrue(store.takeListing("ana@upc.edu.pe", null).isEmpty());
    }

    @Test
    void unBorradorNuevoReemplazaAlAnterior() {
        store.saveListing("ana@upc.edu.pe", listing("d1"));
        store.saveListing("ana@upc.edu.pe", listing("d2"));

        assertTrue(store.takeListing("ana@upc.edu.pe", "d1").isEmpty());
        assertEquals("d2", store.takeListing("ana@upc.edu.pe", "d2").orElseThrow().id());
    }

    @Test
    void losBorradoresDePublicacionYPostulacionDeLaMismaPersonaNoSeMezclan() {
        store.saveListing("ana@upc.edu.pe", listing("x"));
        store.saveApplication("ana@upc.edu.pe", application("x"));

        assertTrue(store.takeListing("ana@upc.edu.pe", "x").isPresent());
        assertTrue(store.takeApplication("ana@upc.edu.pe", "x").isPresent());
    }
}
