package edu.upc.campusnest.service;

import edu.upc.campusnest.dto.response.PriceReferenceResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.exception.ResourceNotFoundException;
import edu.upc.campusnest.model.District;
import edu.upc.campusnest.model.Room;
import edu.upc.campusnest.model.RoomStatus;
import edu.upc.campusnest.repository.DistrictRepository;
import edu.upc.campusnest.repository.RoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * US 19: precio de referencia para una habitacion, calculado con habitaciones similares
 * (mismo distrito y, si se indican, mismas caracteristicas). Toda la matematica vive aqui:
 * la herramienta del agente solo llama a este servicio y el modelo se limita a redactar.
 */
@Service
@RequiredArgsConstructor
public class PriceReferenceService {

    /** Con menos habitaciones similares la referencia no es confiable. */
    static final int MIN_COMPARABLES = 3;
    /** El rango sugerido es el promedio -5% / +5%. */
    private static final BigDecimal RANGE_MARGIN = new BigDecimal("0.05");
    /** Se considera "muy por encima del mercado" si supera el promedio en mas de 30%. */
    private static final BigDecimal OVERPRICED_MARGIN = new BigDecimal("0.30");

    private final DistrictRepository districtRepository;
    private final RoomRepository roomRepository;

    @Transactional(readOnly = true)
    public PriceReferenceResponse referencePrice(String districtName, Boolean furnished,
                                                 Boolean privateBathroom, BigDecimal declaredPrice) {
        District district = findDistrict(districtName);

        List<BigDecimal> prices = roomRepository
                .findByProperty_District_IdAndStatusIn(district.getId(),
                        List.of(RoomStatus.AVAILABLE, RoomStatus.OCCUPIED))
                .stream()
                .filter(r -> furnished == null || r.isFurnished() == furnished)
                .filter(r -> privateBathroom == null || r.isPrivateBathroom() == privateBathroom)
                .map(Room::getMonthlyPrice)
                .sorted()
                .toList();

        if (prices.size() < MIN_COMPARABLES) {
            throw new BusinessRuleException(String.format(
                    "Solo hay %d habitaciones similares registradas en %s con esas caracteristicas; "
                            + "se necesitan al menos %d para calcular una referencia confiable",
                    prices.size(), district.getName(), MIN_COMPARABLES));
        }

        BigDecimal sum = prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal average = sum.divide(BigDecimal.valueOf(prices.size()), 0, RoundingMode.HALF_UP);
        BigDecimal suggestedMin = roundToTen(average.multiply(BigDecimal.ONE.subtract(RANGE_MARGIN)));
        BigDecimal suggestedMax = roundToTen(average.multiply(BigDecimal.ONE.add(RANGE_MARGIN)));

        Integer percentAbove = null;
        boolean aboveMarket = false;
        if (declaredPrice != null && average.signum() > 0) {
            percentAbove = declaredPrice.subtract(average).multiply(BigDecimal.valueOf(100))
                    .divide(average, 0, RoundingMode.HALF_UP).intValue();
            aboveMarket = declaredPrice.compareTo(average.multiply(BigDecimal.ONE.add(OVERPRICED_MARGIN))) > 0;
        }

        return new PriceReferenceResponse(district.getName(), prices.size(), average,
                prices.get(0), prices.get(prices.size() - 1), suggestedMin, suggestedMax,
                percentAbove, aboveMarket);
    }

    /** Acepta nombres sin tilde, en mayusculas o parciales ("Surco" -> "Santiago de Surco"). */
    private District findDistrict(String name) {
        if (name == null || name.isBlank()) {
            throw new BusinessRuleException("Falta indicar el distrito");
        }
        String wanted = normalize(name);
        List<District> all = districtRepository.findAll();

        List<District> exact = all.stream().filter(d -> normalize(d.getName()).equals(wanted)).toList();
        if (exact.size() == 1) return exact.get(0);

        List<District> partial = all.stream().filter(d -> normalize(d.getName()).contains(wanted)).toList();
        if (partial.size() == 1) return partial.get(0);
        if (partial.size() > 1) {
            throw new BusinessRuleException("El distrito '" + name + "' es ambiguo; puede ser: " + names(partial));
        }
        throw new ResourceNotFoundException(
                "No reconozco el distrito '" + name + "'. Distritos disponibles: " + names(all));
    }

    private static String names(List<District> districts) {
        return districts.stream().map(District::getName).collect(Collectors.joining(", "));
    }

    private static String normalize(String s) {
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private static BigDecimal roundToTen(BigDecimal value) {
        return value.divide(BigDecimal.TEN, 0, RoundingMode.HALF_UP).multiply(BigDecimal.TEN);
    }
}
