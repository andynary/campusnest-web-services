package edu.upc.campusnest.dto.response;

import java.math.BigDecimal;

/**
 * US 19: referencia de precio calculada con habitaciones similares ya registradas.
 * percentAboveAverage solo viene si el anfitrion indico el precio que piensa cobrar
 * (positivo = por encima del promedio, negativo = por debajo).
 */
public record PriceReferenceResponse(
        String district,
        int comparableCount,
        BigDecimal averagePrice,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        BigDecimal suggestedMin,
        BigDecimal suggestedMax,
        Integer percentAboveAverage,
        boolean aboveMarket) {}
