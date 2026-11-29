package edu.upc.campusnest.agent.dto;

import edu.upc.campusnest.dto.response.ListingDraftResponse;

/**
 * Resultado de prepare_room_listing para el agente. IMPORTANTE: success verdadero significa que el
 * BORRADOR quedo listo, NO que la habitacion este publicada (eso solo ocurre al confirmar con el boton).
 * code: OK | RULE | NOT_FOUND | FORBIDDEN | ERROR
 */
public record ListingDraftResult(boolean success, String code, String message, ListingDraftResponse draft) {

    public static ListingDraftResult ok(ListingDraftResponse draft) {
        return new ListingDraftResult(true, "OK",
                "Borrador preparado. Aun NO esta publicado: el anfitrion debe confirmar con el boton Publicar ahora", draft);
    }

    public static ListingDraftResult fail(String code, String message) {
        return new ListingDraftResult(false, code, message, null);
    }
}
