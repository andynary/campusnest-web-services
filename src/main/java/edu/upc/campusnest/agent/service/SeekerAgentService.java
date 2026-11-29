package edu.upc.campusnest.agent.service;

import edu.upc.campusnest.agent.dto.SeekerAgentReply;
import edu.upc.campusnest.agent.dto.SeekerRoomOption;
import edu.upc.campusnest.agent.tools.AgentDrafts;
import edu.upc.campusnest.agent.tools.AgentSearchResults;
import edu.upc.campusnest.dto.response.ApplicationDraftResponse;
import edu.upc.campusnest.dto.response.ApplicationResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.model.User;
import edu.upc.campusnest.repository.UserRepository;
import edu.upc.campusnest.service.ApplicationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * Recibe el mensaje del estudiante, arma la peticion (prompt + memoria) y devuelve la respuesta.
 * El modelo responde TEXTO; el DTO SeekerAgentReply lo arma el backend con las habitaciones reales que
 * encontro la herramienta (US 21) y con el borrador de postulacion que preparo (US 22). Mismo criterio que
 * el agente del anfitrion: sin .entity() junto a herramientas.
 * La postulacion real solo ocurre en confirmApplication, cuando el estudiante pulsa el boton.
 */
@Service
public class SeekerAgentService {

    private static final Logger log = LoggerFactory.getLogger(SeekerAgentService.class);

    private final ChatClient chatClient;
    private final UserRepository userRepository;
    private final ApplicationService applicationService;
    private final AgentDraftStore draftStore;

    public SeekerAgentService(@Qualifier("seekerAgentChatClient") ChatClient chatClient,
                              UserRepository userRepository,
                              ApplicationService applicationService,
                              AgentDraftStore draftStore) {
        this.chatClient = chatClient;
        this.userRepository = userRepository;
        this.applicationService = applicationService;
        this.draftStore = draftStore;
    }

    public SeekerAgentReply chat(String seekerEmail, String message) {
        String name = userRepository.findByEmail(seekerEmail).map(User::getFullName).orElse("estudiante");
        AgentSearchResults.reset();
        AgentDrafts.reset();
        try {
            String text = chatClient.prompt()
                    .system(s -> s.param("today", LocalDate.now().toString()).param("username", name))
                    .user(message)
                    // un hilo de conversacion por usuario (la memoria nunca se mezcla entre personas)
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, "seeker:" + seekerEmail))
                    .call()
                    .content();
            List<SeekerRoomOption> rooms = AgentSearchResults.consume();
            ApplicationDraftResponse draft = AgentDrafts.consumeApplication();
            if (text == null || text.isBlank()) {
                return new SeekerAgentReply("No obtuve respuesta del asistente. Intenta nuevamente.", rooms, draft);
            }
            return new SeekerAgentReply(text.trim(), rooms, draft);
        } catch (Exception e) {
            log.warn("Fallo el agente del estudiante: {}", e.toString());
            AgentSearchResults.reset();
            AgentDrafts.reset();
            return new SeekerAgentReply("No pude completar tu solicitud con el asistente. Intenta nuevamente.", List.of());
        }
    }

    /**
     * US 22: el estudiante pulso "Confirmar postulacion". Recupera SU borrador (solo se confirma una vez, solo
     * el duenio y antes de 30 minutos) y postula con la misma regla de siempre (ApplicationService.apply), que
     * vuelve a validar que la habitacion siga disponible y que no haya postulado antes.
     */
    public ApplicationResponse confirmApplication(String seekerEmail, String draftId) {
        ApplicationDraftResponse draft = draftStore.takeApplication(seekerEmail, draftId)
                .orElseThrow(() -> new BusinessRuleException(
                        "Esa postulacion ya no esta disponible. Pidele al asistente que la prepare de nuevo"));
        return applicationService.apply(seekerEmail, draft.roomId());
    }
}
