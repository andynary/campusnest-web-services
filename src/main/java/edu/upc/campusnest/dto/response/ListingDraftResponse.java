package edu.upc.campusnest.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * US 23: borrador de publicacion de una habitacion. NO esta guardado en la base: solo existe hasta que
 * el anfitrion lo confirma con el boton "Publicar ahora". serviceIds son los ids reales de los servicios.
 */
public record ListingDraftResponse(String id, Long propertyId, String propertyTitle, String district,
                                   String roomName, String description, BigDecimal monthlyPrice,
                                   boolean furnished, boolean privateBathroom,
                                   List<String> services, List<Long> serviceIds) {}
