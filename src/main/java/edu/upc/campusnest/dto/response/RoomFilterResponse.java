package edu.upc.campusnest.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * US 21: resultado de buscar habitaciones disponibles segun criterios.
 * budgetExtended: true si no habia coincidencias exactas y se amplio el presupuesto maximo.
 * maxPriceUsed: presupuesto maximo realmente aplicado (el pedido, o el ampliado).
 */
public record RoomFilterResponse(List<RoomResponse> rooms, boolean budgetExtended, BigDecimal maxPriceUsed) {}
