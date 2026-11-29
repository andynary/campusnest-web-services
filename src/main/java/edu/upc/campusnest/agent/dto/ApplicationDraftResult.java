package edu.upc.campusnest.agent.dto;

import edu.upc.campusnest.dto.response.ApplicationDraftResponse;

/**
 * Resultado de prepare_application para el agente. IMPORTANTE: success verdadero significa que la
 * postulacion quedo lista para confirmar, NO que se haya enviado (eso solo ocurre con el boton).
 * code: OK | RULE | NOT_FOUND | FORBIDDEN | ERROR
 */
public record ApplicationDraftResult(boolean success, String code, String message, ApplicationDraftResponse draft) {

    public static ApplicationDraftResult ok(ApplicationDraftResponse draft) {
        return new ApplicationDraftResult(true, "OK",
                "Postulacion lista para confirmar. Aun NO se envio: el estudiante debe confirmar con el boton", draft);
    }

    public static ApplicationDraftResult fail(String code, String message) {
        return new ApplicationDraftResult(false, code, message, null);
    }
}
