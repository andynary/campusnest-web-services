package edu.upc.campusnest.controller;

import edu.upc.campusnest.agent.dto.SeekerAgentReply;
import edu.upc.campusnest.agent.dto.SeekerAgentRequest;
import edu.upc.campusnest.agent.service.SeekerAgentService;
import edu.upc.campusnest.dto.response.ApplicationResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** US 21 y 22: chat del agente de IA para estudiantes buscadores. Solo rol SEEKER; el usuario sale del token. */
@RestController
@RequestMapping("/api/agent/seeker")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SEEKER')")
public class SeekerAgentController {

    private final SeekerAgentService seekerAgentService;

    @PostMapping("/chat")
    public SeekerAgentReply chat(Authentication auth, @Valid @RequestBody SeekerAgentRequest req) {
        return seekerAgentService.chat(auth.getName(), req.message());
    }

    /** US 22: confirma el borrador de postulacion (boton "Confirmar postulacion"). La accion real la dispara la persona. */
    @PostMapping("/applications/{draftId}/confirm")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse confirmApplication(Authentication auth, @PathVariable String draftId) {
        return seekerAgentService.confirmApplication(auth.getName(), draftId);
    }
}
