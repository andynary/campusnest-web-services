package edu.upc.campusnest.service;

import edu.upc.campusnest.dto.response.RoomFilterResponse;
import edu.upc.campusnest.dto.response.RoomResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.model.StudentProfile;
import edu.upc.campusnest.model.User;
import edu.upc.campusnest.repository.DistrictRepository;
import edu.upc.campusnest.repository.IncludedServiceRepository;
import edu.upc.campusnest.repository.StudentProfileRepository;
import edu.upc.campusnest.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * US 21: busqueda de habitaciones disponibles con filtros (distrito, presupuesto, amoblado, bano
 * propio, servicios). Parte de SearchService, asi el porcentaje de compatibilidad sale del perfil
 * del estudiante con la misma regla de siempre. Toda la logica vive aqui: la herramienta del agente
 * solo llama a este servicio.
 */
@Service
@RequiredArgsConstructor
public class RoomFilterService {

    /** Si no hay coincidencias exactas se prueba una vez mas con el presupuesto +10%. */
    private static final BigDecimal BUDGET_EXTENSION = new BigDecimal("1.10");

    private final SearchService searchService;
    private final UserRepository userRepository;
    private final StudentProfileRepository profileRepository;
    private final DistrictRepository districtRepository;
    private final IncludedServiceRepository serviceRepository;

    @Transactional(readOnly = true)
    public RoomFilterResponse search(String seekerEmail, String district, BigDecimal maxPrice,
                                     Boolean furnished, Boolean privateBathroom, List<String> services) {
        List<String> rawServices = services == null ? List.of()
                : services.stream().filter(s -> s != null && !s.isBlank()).toList();
        List<String> wantedServices = rawServices.stream().map(RoomFilterService::normalize).toList();
        String wantedDistrict = (district == null || district.isBlank()) ? null : normalize(district);

        if (wantedDistrict == null && maxPrice == null && furnished == null
                && privateBathroom == null && wantedServices.isEmpty()) {
            throw new BusinessRuleException(
                    "Indica al menos un criterio de busqueda: distrito, presupuesto maximo o servicios");
        }
        if (maxPrice != null && maxPrice.signum() <= 0) {
            throw new BusinessRuleException("El presupuesto maximo debe ser mayor a cero");
        }
        if (wantedDistrict != null) checkDistrict(wantedDistrict, district);
        if (!wantedServices.isEmpty()) checkServices(rawServices);

        List<RoomResponse> available = availableFor(seekerEmail);
        List<RoomResponse> found = filter(available, wantedDistrict, maxPrice, furnished, privateBathroom, wantedServices);

        if (found.isEmpty() && maxPrice != null) {
            BigDecimal wider = maxPrice.multiply(BUDGET_EXTENSION)
                    .divide(BigDecimal.TEN, 0, RoundingMode.CEILING).multiply(BigDecimal.TEN);
            List<RoomResponse> extended = filter(available, wantedDistrict, wider, furnished, privateBathroom, wantedServices);
            if (!extended.isEmpty()) {
                return new RoomFilterResponse(extended, true, wider);
            }
        }
        return new RoomFilterResponse(found, false, maxPrice);
    }

    /**
     * US 22: habitaciones DISPONIBLES cuyo nombre (y distrito, si se indica) coinciden, sin importar
     * tildes ni mayusculas. Devuelve como maximo 5, para que el agente pueda pedir que aclare cual.
     */
    @Transactional(readOnly = true)
    public List<RoomResponse> findAvailableByName(String seekerEmail, String roomName, String district) {
        if (roomName == null || roomName.isBlank()) {
            throw new BusinessRuleException("Indica el nombre de la habitacion");
        }
        String wantedName = normalize(roomName);
        String wantedDistrict = (district == null || district.isBlank()) ? null : normalize(district);
        return availableFor(seekerEmail).stream()
                .filter(r -> normalize(r.name()).contains(wantedName))
                .filter(r -> wantedDistrict == null || normalize(r.district()).contains(wantedDistrict))
                .sorted(Comparator.comparing(RoomResponse::name).thenComparing(RoomResponse::monthlyPrice))
                .limit(5)
                .toList();
    }

    /** Habitaciones AVAILABLE con el % de compatibilidad del estudiante (si no tiene perfil, valor neutro). */
    private List<RoomResponse> availableFor(String seekerEmail) {
        User user = userRepository.findByEmail(seekerEmail).orElse(null);
        StudentProfile profile = user == null ? null : profileRepository.findByUserId(user.getId()).orElse(null);
        return searchService.searchRooms(
                profile == null ? null : profile.getCleanlinessLevel(),
                profile == null ? null : profile.getNoiseLevel());
    }

    /** Mejor match primero; a igual match, la mas barata. */
    private static List<RoomResponse> filter(List<RoomResponse> rooms, String district, BigDecimal maxPrice,
                                             Boolean furnished, Boolean privateBathroom, List<String> services) {
        return rooms.stream()
                .filter(r -> district == null || normalize(r.district()).contains(district))
                .filter(r -> maxPrice == null || r.monthlyPrice().compareTo(maxPrice) <= 0)
                .filter(r -> furnished == null || r.furnished() == furnished)
                .filter(r -> privateBathroom == null || r.privateBathroom() == privateBathroom)
                .filter(r -> r.services().stream().map(RoomFilterService::normalize).toList().containsAll(services))
                .sorted(Comparator.comparingInt((RoomResponse r) -> r.compatibilityScore() == null ? 0 : r.compatibilityScore())
                        .reversed()
                        .thenComparing(RoomResponse::monthlyPrice))
                .toList();
    }

    private void checkDistrict(String wanted, String original) {
        var all = districtRepository.findAll();
        if (all.stream().noneMatch(d -> normalize(d.getName()).contains(wanted))) {
            throw new BusinessRuleException("No reconozco el distrito '" + original + "'. Distritos disponibles: "
                    + all.stream().map(d -> d.getName()).collect(Collectors.joining(", ")));
        }
    }

    private void checkServices(List<String> rawServices) {
        var catalog = serviceRepository.findAll();
        List<String> known = catalog.stream().map(s -> normalize(s.getName())).toList();
        for (String s : rawServices) {
            if (!known.contains(normalize(s))) {
                throw new BusinessRuleException("Servicio no reconocido: '" + s + "'. Servicios disponibles: "
                        + catalog.stream().map(c -> c.getName()).collect(Collectors.joining(", ")));
            }
        }
    }

    /** Sin tildes ni mayusculas: "Jesús María" y "jesus maria" son lo mismo. */
    private static String normalize(String s) {
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
