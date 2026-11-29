package edu.upc.campusnest.agent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Mensaje que el estudiante escribe en el chat del asistente de busqueda. */
public record SeekerAgentRequest(@NotBlank @Size(max = 500) String message) {}
