package edu.upc.campusnest.agent.service;

import edu.upc.campusnest.dto.response.ApplicationDraftResponse;
import edu.upc.campusnest.dto.response.ListingDraftResponse;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Guarda en memoria el ULTIMO borrador de cada usuario (uno de publicacion para el anfitrion, uno de
 * postulacion para el estudiante) mientras espera su confirmacion. Esto es lo que hace que el modelo
 * nunca ejecute una accion sensible por su cuenta: solo prepara el borrador, y la accion real ocurre
 * cuando la persona pulsa el boton de la tarjeta y el frontend llama al endpoint de confirmacion.
 * Un borrador se confirma UNA sola vez, solo lo puede confirmar su duenio y vence a los 30 minutos.
 * (Es memoria del servidor: si se reinicia, los borradores pendientes se pierden.)
 */
@Component
public class AgentDraftStore {

    private static final Duration TTL = Duration.ofMinutes(30);

    private record Entry(String id, Object draft, Instant createdAt) {}

    private final Map<String, Entry> drafts = new ConcurrentHashMap<>();

    public void saveListing(String hostEmail, ListingDraftResponse draft) {
        drafts.put("listing:" + hostEmail, new Entry(draft.id(), draft, Instant.now()));
    }

    public Optional<ListingDraftResponse> takeListing(String hostEmail, String draftId) {
        return take("listing:" + hostEmail, draftId, ListingDraftResponse.class);
    }

    public void saveApplication(String seekerEmail, ApplicationDraftResponse draft) {
        drafts.put("application:" + seekerEmail, new Entry(draft.id(), draft, Instant.now()));
    }

    public Optional<ApplicationDraftResponse> takeApplication(String seekerEmail, String draftId) {
        return take("application:" + seekerEmail, draftId, ApplicationDraftResponse.class);
    }

    /** Devuelve y elimina el borrador solo si el id coincide y no ha vencido. */
    private <T> Optional<T> take(String key, String draftId, Class<T> type) {
        Entry entry = drafts.get(key);
        if (entry == null || draftId == null || !entry.id().equals(draftId)) {
            return Optional.empty();
        }
        if (entry.createdAt().plus(TTL).isBefore(Instant.now())) {
            drafts.remove(key, entry);
            return Optional.empty();
        }
        if (!drafts.remove(key, entry)) {   // otra peticion ya lo confirmo
            return Optional.empty();
        }
        return Optional.of(type.cast(entry.draft()));
    }
}
