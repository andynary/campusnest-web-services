package edu.upc.campusnest.agent.dto;

/** Propiedad del anfitrion tal como la ve el agente (DTO propio del agente). */
public record PropertyOption(Long propertyId, String title, String district, int roomCount) {}
