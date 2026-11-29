package edu.upc.campusnest.agent.dto;

import java.math.BigDecimal;
import java.util.List;

/** Habitacion tal como la ve el agente del estudiante y como se muestra en la tarjeta del chat. */
public record SeekerRoomOption(Long roomId, Long propertyId, String name, String district,
                               BigDecimal monthlyPrice, boolean furnished, boolean privateBathroom,
                               List<String> services, int matchPercent) {}
