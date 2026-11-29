package edu.upc.campusnest.agent.dto;

import java.util.List;

/**
 * Resultado de list_my_applications para el agente.
 * status: PENDING (pendiente), ACCEPTED (aceptada) o REJECTED (rechazada).
 * code: OK | FORBIDDEN | ERROR
 */
public record MyApplicationsResult(boolean success, String code, String message, List<ApplicationSummary> applications) {

    /** Una postulacion del estudiante tal como la ve el agente. date: dia en que postulo (AAAA-MM-DD). */
    public record ApplicationSummary(Long roomId, String roomName, String status, String date) {}

    public static MyApplicationsResult ok(List<ApplicationSummary> applications) {
        return new MyApplicationsResult(true, "OK", "Consulta realizada", applications);
    }

    public static MyApplicationsResult fail(String code, String message) {
        return new MyApplicationsResult(false, code, message, List.of());
    }
}
