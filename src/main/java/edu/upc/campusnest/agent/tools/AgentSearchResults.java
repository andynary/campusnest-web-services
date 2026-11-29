package edu.upc.campusnest.agent.tools;

import edu.upc.campusnest.agent.dto.SeekerRoomOption;

import java.util.List;

/**
 * Guarda, durante UNA peticion al agente del estudiante, las habitaciones que devolvio la ultima
 * busqueda exitosa. Asi las tarjetas del chat las decide el backend (datos reales) y no el texto
 * del modelo. Funciona porque las herramientas se ejecutan en el mismo hilo de la peticion (.call()).
 */
public final class AgentSearchResults {

    private static final ThreadLocal<List<SeekerRoomOption>> LAST = ThreadLocal.withInitial(List::of);

    private AgentSearchResults() {}

    public static void set(List<SeekerRoomOption> rooms) {
        LAST.set(rooms);
    }

    /** Devuelve las habitaciones del ultimo resultado y limpia el registro. */
    public static List<SeekerRoomOption> consume() {
        List<SeekerRoomOption> rooms = LAST.get();
        LAST.remove();
        return rooms;
    }

    public static void reset() {
        LAST.remove();
    }
}
