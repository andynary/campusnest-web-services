package edu.upc.campusnest.agent.dto;

import edu.upc.campusnest.dto.response.ApplicationDraftResponse;

import java.util.List;

/**
 * Respuesta del endpoint del agente del estudiante (la arma el backend).
 * message: texto del modelo.
 * rooms: habitaciones encontradas en este turno por la herramienta (datos reales de la base, nunca
 *   escritos por el modelo). El frontend las muestra como tarjetas debajo del mensaje.
 * draft: postulacion preparada en este turno (US 22), o null. El frontend la muestra como tarjeta con
 *   los botones "Confirmar postulacion" y "Cancelar".
 */
public record SeekerAgentReply(String message, List<SeekerRoomOption> rooms, ApplicationDraftResponse draft) {

    public SeekerAgentReply(String message, List<SeekerRoomOption> rooms) {
        this(message, rooms, null);
    }
}
