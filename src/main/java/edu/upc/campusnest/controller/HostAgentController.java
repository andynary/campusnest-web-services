package edu.upc.campusnest.controller;

import edu.upc.campusnest.agent.dto.HostAgentReply;
import edu.upc.campusnest.agent.dto.HostAgentRequest;
import edu.upc.campusnest.agent.service.HostAgentService;
import edu.upc.campusnest.dto.response.RoomResponse;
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

/** US 23 y 24: chat del agente de IA para anfitriones. Solo rol HOST; el usuario sale del token. */
@RestController
@RequestMapping("/api/agent/host")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
public class HostAgentController {

    private final HostAgentService hostAgentService;

    @PostMapping("/chat")
    public HostAgentReply chat(Authentication auth, @Valid @RequestBody HostAgentRequest req) {
        return hostAgentService.chat(auth.getName(), req.message());
    }

    /** US 23: confirma el borrador de publicacion (boton "Publicar ahora"). La accion real la dispara la persona. */
    @PostMapping("/listings/{draftId}/confirm")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomResponse confirmListing(Authentication auth, @PathVariable String draftId) {
        return hostAgentService.confirmListing(auth.getName(), draftId);
    }
}
