package edu.upc.campusnest.agent.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resultado de search_rooms para el agente.
 * code: OK | RULE | FORBIDDEN | ERROR
 * totalFound: cuantas habitaciones cumplen (rooms trae como maximo las primeras 6).
 * budgetExtended: true si no habia coincidencias exactas y se amplio el presupuesto a maxPriceUsed.
 */
public record RoomSearchResult(boolean success, String code, String message, int totalFound,
                               boolean budgetExtended, BigDecimal maxPriceUsed,
                               List<SeekerRoomOption> rooms) {

    public static RoomSearchResult ok(int totalFound, boolean budgetExtended, BigDecimal maxPriceUsed,
                                      List<SeekerRoomOption> rooms) {
        return new RoomSearchResult(true, "OK", "Busqueda realizada", totalFound, budgetExtended, maxPriceUsed, rooms);
    }

    public static RoomSearchResult fail(String code, String message) {
        return new RoomSearchResult(false, code, message, 0, false, null, List.of());
    }
}
