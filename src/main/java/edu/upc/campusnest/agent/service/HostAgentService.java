package edu.upc.campusnest.agent.service;

import edu.upc.campusnest.agent.dto.HostAgentReply;
import edu.upc.campusnest.agent.tools.AgentActions;
import edu.upc.campusnest.agent.tools.AgentDrafts;
import edu.upc.campusnest.dto.response.ListingDraftResponse;
import edu.upc.campusnest.dto.response.RoomResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.model.User;
import edu.upc.campusnest.repository.UserRepository;
import edu.upc.campusnest.service.ListingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Recibe el mensaje del anfitrion, arma la peticion (prompt + memoria) y devuelve la respuesta.
 * El modelo responde TEXTO; el DTO HostAgentReply lo arma el backend. (Con herramientas activas,
 * el modelo de Groq falla si ademas se le exige un JSON estricto con .entity()).
 * US 23: si el modelo preparo un borrador de publicacion, el backend lo adjunta a la respuesta; la
 * publicacion real solo ocurre en confirmListing, cuando el anfitrion pulsa el boton.
 */
@Service
public class HostAgentService {

    private static final Logger log = LoggerFactory.getLogger(HostAgentService.class);

    private final ChatClient chatClient;
    private final UserRepository userRepository;
    private final ListingService listingService;
    private final AgentDraftStore draftStore;

    public HostAgentService(@Qualifier("hostAgentChatClient") ChatClient chatClient,
                            UserRepository userRepository,
                            ListingService listingService,
                            AgentDraftStore draftStore) {
        this.chatClient = chatClient;
        this.userRepository = userRepository;
        this.listingService = listingService;
        this.draftStore = draftStore;
    }

    public HostAgentReply chat(String hostEmail, String message) {
        String name = userRepository.findByEmail(hostEmail).map(User::getFullName).orElse("anfitrion");
        AgentActions.reset();
        AgentDrafts.reset();
        try {
            String text = chatClient.prompt()
                    .system(s -> s.param("today", LocalDate.now().toString()).param("username", name))
                    .user(message)
                    // un hilo de conversacion por usuario (la memoria nunca se mezcla entre personas)
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, "host:" + hostEmail))
                    .call()
                    .content();
            boolean changed = AgentActions.consumeRoomsChanged();
            ListingDraftResponse draft = AgentDrafts.consumeListing();
            if (text == null || text.isBlank()) {
                return new HostAgentReply("No obtuve respuesta del asistente. Revisa tu panel o intenta nuevamente.", changed, draft);
            }
            return new HostAgentReply(text.trim(), changed, draft);
        } catch (Exception e) {
            log.warn("Fallo el agente del anfitrion: {}", e.toString());
            AgentDrafts.reset();
            return new HostAgentReply(
                    "No pude completar tu solicitud con el asistente. Revisa el estado en tu panel o intenta nuevamente.",
                    AgentActions.consumeRoomsChanged());
        }
    }

    /**
     * US 23: el anfitrion pulso "Publicar ahora". Recupera SU borrador (solo se confirma una vez, solo el
     * duenio y antes de 30 minutos) y crea la habitacion con sus servicios en una sola transaccion.
     */
    public RoomResponse confirmListing(String hostEmail, String draftId) {
        ListingDraftResponse draft = draftStore.takeListing(hostEmail, draftId)
                .orElseThrow(() -> new BusinessRuleException(
                        "Ese borrador ya no esta disponible. Pidele al asistente que lo prepare de nuevo"));
        return listingService.publish(hostEmail, draft);
    }
}
