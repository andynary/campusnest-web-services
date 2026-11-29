package edu.upc.campusnest.agent.dto;

import edu.upc.campusnest.dto.response.ListingDraftResponse;

/**
 * Respuesta del endpoint del agente (la arma el backend).
 * message: texto que se muestra al anfitrion.
 * roomsChanged: lo calcula el backend (true solo si una accion cambio habitaciones en este turno);
 *   el frontend lo usa para refrescar el panel.
 * draft: borrador de publicacion preparado en este turno (US 23), o null. El frontend lo muestra como
 *   tarjeta con los botones "Publicar ahora" y "Editar datos".
 */
public record HostAgentReply(String message, boolean roomsChanged, ListingDraftResponse draft) {

    public HostAgentReply(String message, boolean roomsChanged) {
        this(message, roomsChanged, null);
    }
}
