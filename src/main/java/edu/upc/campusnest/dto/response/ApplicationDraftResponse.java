package edu.upc.campusnest.dto.response;

import java.math.BigDecimal;

/**
 * US 22: vista previa de una postulacion. NO esta guardada en la base: solo existe hasta que el
 * estudiante la confirma con el boton "Confirmar postulacion".
 */
public record ApplicationDraftResponse(String id, Long roomId, String roomName, String district,
                                       BigDecimal monthlyPrice, boolean furnished, boolean privateBathroom) {}
