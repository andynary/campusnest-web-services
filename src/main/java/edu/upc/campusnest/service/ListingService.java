package edu.upc.campusnest.service;

import edu.upc.campusnest.dto.request.RoomRequest;
import edu.upc.campusnest.dto.request.RoomServicesRequest;
import edu.upc.campusnest.dto.response.ListingDraftResponse;
import edu.upc.campusnest.dto.response.PropertyResponse;
import edu.upc.campusnest.dto.response.RoomResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.exception.ResourceNotFoundException;
import edu.upc.campusnest.model.IncludedService;
import edu.upc.campusnest.repository.IncludedServiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * US 23: publicacion asistida de habitaciones. Dos pasos separados a proposito:
 * 1) prepare: valida y arma un BORRADOR (no guarda nada);
 * 2) publish: solo se llama cuando el anfitrion confirma, y crea la habitacion con sus servicios
 *    en UNA sola transaccion (si algo falla, no queda una habitacion a medias).
 * Reutiliza PropertyService, que ya valida que la propiedad sea del anfitrion.
 */
@Service
@RequiredArgsConstructor
public class ListingService {

    private static final BigDecimal MIN_PRICE = new BigDecimal("100");

    private final PropertyService propertyService;
    private final IncludedServiceRepository serviceRepository;

    @Transactional(readOnly = true)
    public ListingDraftResponse prepare(String hostEmail, Long propertyId, String roomName, BigDecimal monthlyPrice,
                                        Boolean furnished, Boolean privateBathroom, List<String> services,
                                        String description) {
        PropertyResponse property = propertyService.myProperties(hostEmail).stream()
                .filter(p -> p.id().equals(propertyId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("No encontre esa propiedad entre las tuyas"));

        if (monthlyPrice == null) {
            throw new BusinessRuleException("Falta indicar la tarifa mensual del cuarto");
        }
        if (monthlyPrice.compareTo(MIN_PRICE) < 0) {
            throw new BusinessRuleException("La tarifa mensual debe ser de al menos S/ 100");
        }

        String name = (roomName == null || roomName.isBlank())
                ? "Habitación " + (property.rooms().size() + 1)
                : roomName.trim();

        List<IncludedService> chosen = resolveServices(services);

        return new ListingDraftResponse(
                UUID.randomUUID().toString(), property.id(), property.title(), property.district(),
                name, (description == null || description.isBlank()) ? null : description.trim(), monthlyPrice,
                Boolean.TRUE.equals(furnished), Boolean.TRUE.equals(privateBathroom),
                chosen.stream().map(IncludedService::getName).toList(),
                chosen.stream().map(IncludedService::getId).toList());
    }

    /** Crea la habitacion y sus servicios de una vez (transaccional). Solo se llama tras confirmar. */
    @Transactional
    public RoomResponse publish(String hostEmail, ListingDraftResponse draft) {
        RoomResponse room = propertyService.addRoom(hostEmail, draft.propertyId(), new RoomRequest(
                draft.roomName(), draft.description(), draft.monthlyPrice(),
                draft.furnished(), draft.privateBathroom()));
        if (draft.serviceIds().isEmpty()) {
            return room;
        }
        return propertyService.setRoomServices(hostEmail, room.id(), new RoomServicesRequest(draft.serviceIds()));
    }

    /** Nombres de servicios (sin importar tildes ni mayusculas) -> servicios reales del catalogo. */
    private List<IncludedService> resolveServices(List<String> names) {
        if (names == null || names.isEmpty()) return List.of();
        List<IncludedService> catalog = serviceRepository.findAll();
        Map<String, IncludedService> byName = catalog.stream()
                .collect(Collectors.toMap(s -> normalize(s.getName()), s -> s, (a, b) -> a));
        Map<String, IncludedService> chosen = new LinkedHashMap<>();
        for (String raw : names) {
            if (raw == null || raw.isBlank()) continue;
            IncludedService found = byName.get(normalize(raw));
            if (found == null) {
                throw new BusinessRuleException("Servicio no reconocido: '" + raw + "'. Servicios disponibles: "
                        + catalog.stream().map(IncludedService::getName).collect(Collectors.joining(", ")));
            }
            chosen.put(normalize(found.getName()), found);
        }
        return List.copyOf(chosen.values());
    }

    private static String normalize(String s) {
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
