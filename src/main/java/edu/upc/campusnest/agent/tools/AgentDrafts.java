package edu.upc.campusnest.agent.tools;

import edu.upc.campusnest.dto.response.ApplicationDraftResponse;
import edu.upc.campusnest.dto.response.ListingDraftResponse;

/**
 * Guarda, durante UNA peticion al agente, el ultimo borrador que preparo una herramienta
 * (publicacion del anfitrion o postulacion del estudiante). Asi la tarjeta con los botones la decide el
 * backend (dato real) y no el texto que escriba el modelo. Funciona porque las herramientas se ejecutan
 * en el mismo hilo de la peticion (llamada .call()), igual que AgentActions y AgentSearchResults.
 */
public final class AgentDrafts {

    private static final ThreadLocal<ListingDraftResponse> LISTING = new ThreadLocal<>();
    private static final ThreadLocal<ApplicationDraftResponse> APPLICATION = new ThreadLocal<>();

    private AgentDrafts() {}

    public static void setListing(ListingDraftResponse draft) {
        LISTING.set(draft);
    }

    /** Devuelve el borrador de publicacion de este turno (o null) y limpia el registro. */
    public static ListingDraftResponse consumeListing() {
        ListingDraftResponse draft = LISTING.get();
        LISTING.remove();
        return draft;
    }

    public static void setApplication(ApplicationDraftResponse draft) {
        APPLICATION.set(draft);
    }

    /** Devuelve el borrador de postulacion de este turno (o null) y limpia el registro. */
    public static ApplicationDraftResponse consumeApplication() {
        ApplicationDraftResponse draft = APPLICATION.get();
        APPLICATION.remove();
        return draft;
    }

    public static void reset() {
        LISTING.remove();
        APPLICATION.remove();
    }
}
