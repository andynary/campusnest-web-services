package edu.upc.campusnest.agent.dto;

import edu.upc.campusnest.dto.response.PriceReferenceResponse;

/**
 * Resultado de get_market_reference_price para el agente.
 * code: OK | RULE | NOT_FOUND | FORBIDDEN | ERROR
 * Si success es false, message explica la razon (pocas referencias, distrito no reconocido, etc.).
 */
public record PriceReferenceResult(boolean success, String code, String message,
                                   PriceReferenceResponse reference) {

    public static PriceReferenceResult ok(PriceReferenceResponse reference) {
        return new PriceReferenceResult(true, "OK", "Referencia calculada", reference);
    }

    public static PriceReferenceResult fail(String code, String message) {
        return new PriceReferenceResult(false, code, message, null);
    }
}
