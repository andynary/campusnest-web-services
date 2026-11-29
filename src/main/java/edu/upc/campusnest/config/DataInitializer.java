package edu.upc.campusnest.config;

import edu.upc.campusnest.model.District;
import edu.upc.campusnest.model.IncludedService;
import edu.upc.campusnest.model.Property;
import edu.upc.campusnest.model.Role;
import edu.upc.campusnest.model.Room;
import edu.upc.campusnest.model.RoomStatus;
import edu.upc.campusnest.model.User;
import edu.upc.campusnest.repository.DistrictRepository;
import edu.upc.campusnest.repository.IncludedServiceRepository;
import edu.upc.campusnest.repository.PropertyRepository;
import edu.upc.campusnest.repository.RoomRepository;
import edu.upc.campusnest.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Carga inicial: catalogo de distritos y servicios (si estan vacios) y habitaciones de ejemplo
 * de un anfitrion demo (si ese anfitrion aun no existe). Las habitaciones de ejemplo permiten
 * que la sugerencia de precio de la IA (US 19) y la busqueda tengan datos con los que trabajar.
 */
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {
    private final DistrictRepository districtRepository;
    private final IncludedServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final PropertyRepository propertyRepository;
    private final RoomRepository roomRepository;
    private final PasswordEncoder passwordEncoder;

    static final String DEMO_HOST_EMAIL = "anfitrion.demo@upc.edu.pe";
    static final String DEMO_HOST_PASSWORD = "Demo12345";

    /** Precio base mensual (S/) por distrito para las habitaciones de ejemplo. */
    private static final Map<String, Integer> BASE_PRICE = Map.of(
            "San Miguel", 600, "Jesus Maria", 650, "Pueblo Libre", 580, "Santiago de Surco", 750,
            "Lince", 620, "Los Olivos", 500, "La Molina", 780, "Cercado de Lima", 480,
            "Brena", 560, "San Martin de Porres", 470);

    /** Variantes por distrito: {amoblada, bano propio, suma al precio base, ocupada}. */
    private static final List<Object[]> VARIANTS = List.of(
            new Object[]{true, true, 150, false},
            new Object[]{true, true, 120, false},
            new Object[]{true, true, 100, false},
            new Object[]{true, false, 60, false},
            new Object[]{false, true, 60, false},
            new Object[]{false, false, 0, true});

    /** Servicios incluidos en las habitaciones de ejemplo (US 21: buscar por servicios). */
    private static final Map<String, List<String>> DEMO_SERVICES = Map.of(
            "Habitacion 1", List.of("Agua", "Luz", "Internet", "Limpieza"),
            "Habitacion 2", List.of("Agua", "Luz", "Internet"),
            "Habitacion 3", List.of("Agua", "Luz"),
            "Habitacion 4", List.of("Agua", "Luz", "Internet"),
            "Habitacion 5", List.of("Agua", "Luz"),
            "Habitacion 6", List.of("Agua"));

    @Override
    @Transactional
    public void run(String... args) {
        if (districtRepository.count() == 0) {
            List.of("San Miguel", "Jesus Maria", "Pueblo Libre", "Santiago de Surco", "Lince",
                    "Los Olivos", "La Molina", "Cercado de Lima", "Brena", "San Martin de Porres")
                .forEach(n -> districtRepository.save(District.builder().name(n).build()));
        }

        if (serviceRepository.count() == 0) {
            List.of("Agua", "Luz", "Internet", "Gas", "Limpieza", "Lavanderia", "Cable")
                .forEach(n -> serviceRepository.save(IncludedService.builder().name(n).build()));
        }

        seedDemoListings();
        seedDemoServices();
    }

    /** Completa los servicios de las habitaciones demo que aun no tienen (tambien en bases ya creadas). */
    private void seedDemoServices() {
        Map<String, IncludedService> catalog = serviceRepository.findAll().stream()
                .collect(Collectors.toMap(IncludedService::getName, Function.identity(), (a, b) -> a));
        for (Room room : roomRepository.findByProperty_Owner_Email(DEMO_HOST_EMAIL)) {
            if (room.getServices() != null && !room.getServices().isEmpty()) continue;
            List<String> names = DEMO_SERVICES.get(room.getName());
            if (names == null) continue;
            Set<IncludedService> services = names.stream().map(catalog::get)
                    .filter(Objects::nonNull).collect(Collectors.toSet());
            room.setServices(services);
            roomRepository.save(room);
        }
    }

    /** Un anfitrion demo con una propiedad por distrito y 6 habitaciones en cada una. */
    private void seedDemoListings() {
        if (userRepository.existsByEmail(DEMO_HOST_EMAIL)) return;

        User host = userRepository.save(User.builder()
                .fullName("Anfitrion Demo")
                .email(DEMO_HOST_EMAIL)
                .password(passwordEncoder.encode(DEMO_HOST_PASSWORD))
                .role(Role.HOST)
                .emailVerified(true)
                .enabled(true)
                .createdAt(LocalDateTime.now())
                .build());

        for (District district : districtRepository.findAll()) {
            Integer base = BASE_PRICE.get(district.getName());
            if (base == null) continue;
            Property property = propertyRepository.save(Property.builder()
                    .owner(host).district(district)
                    .title("Casa de ejemplo en " + district.getName())
                    .exactAddress("Direccion de ejemplo")
                    .createdAt(LocalDateTime.now())
                    .build());
            int n = 1;
            for (Object[] v : VARIANTS) {
                roomRepository.save(Room.builder()
                        .property(property)
                        .name("Habitacion " + n++)
                        .description("Habitacion de ejemplo")
                        .monthlyPrice(BigDecimal.valueOf(base + (int) v[2]))
                        .furnished((boolean) v[0])
                        .privateBathroom((boolean) v[1])
                        .status((boolean) v[3] ? RoomStatus.OCCUPIED : RoomStatus.AVAILABLE)
                        .build());
            }
        }
    }
}
