package edu.upc.campusnest.service;

import edu.upc.campusnest.dto.response.RoomFilterResponse;
import edu.upc.campusnest.dto.response.RoomResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.model.District;
import edu.upc.campusnest.model.IncludedService;
import edu.upc.campusnest.model.RoomStatus;
import edu.upc.campusnest.repository.DistrictRepository;
import edu.upc.campusnest.repository.IncludedServiceRepository;
import edu.upc.campusnest.repository.StudentProfileRepository;
import edu.upc.campusnest.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

/** US 21: reglas de busqueda con filtros (las que usa la herramienta search_rooms del agente). */
@ExtendWith(MockitoExtension.class)
class RoomFilterServiceTest {
    @Mock SearchService searchService;
    @Mock UserRepository userRepository;
    @Mock StudentProfileRepository profileRepository;
    @Mock DistrictRepository districtRepository;
    @Mock IncludedServiceRepository serviceRepository;
    @InjectMocks RoomFilterService service;

    private static RoomResponse room(long id, String district, String price, boolean furnished,
                                     boolean bath, List<String> services, int match) {
        return new RoomResponse(id, 1L, "Habitacion " + id, "", new BigDecimal(price), furnished, bath,
                RoomStatus.AVAILABLE, services, district, match);
    }

    /** Catalogo de distritos y servicios + las habitaciones disponibles que devuelve SearchService. */
    private void givenAvailable(RoomResponse... rooms) {
        lenient().when(districtRepository.findAll()).thenReturn(List.of(
                District.builder().id(1L).name("Jesus Maria").build(),
                District.builder().id(2L).name("San Miguel").build()));
        lenient().when(serviceRepository.findAll()).thenReturn(List.of(
                IncludedService.builder().id(1L).name("Agua").build(),
                IncludedService.builder().id(2L).name("Luz").build(),
                IncludedService.builder().id(3L).name("Internet").build()));
        lenient().when(userRepository.findByEmail(any())).thenReturn(Optional.empty());
        lenient().when(searchService.searchRooms(any(), any())).thenReturn(List.of(rooms));
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    @Test
    void filtraPorDistritoPresupuestoAmobladoYServicios() {
        givenAvailable(
                room(1, "Jesus Maria", "750", true, false, List.of("Agua", "Luz"), 80),
                room(2, "Jesus Maria", "900", true, false, List.of("Agua", "Luz"), 80),     // muy cara
                room(3, "Jesus Maria", "700", false, false, List.of("Agua", "Luz"), 80),   // no amoblada
                room(4, "San Miguel", "600", true, false, List.of("Agua", "Luz"), 80),     // otro distrito
                room(5, "Jesus Maria", "700", true, false, List.of("Agua"), 80));          // le falta la luz

        RoomFilterResponse r = service.search("ana@upc.edu.pe", "Jesús María", new BigDecimal("800"),
                true, null, List.of("agua", "Luz"));

        assertEquals(1, r.rooms().size());
        assertEquals(1L, r.rooms().get(0).id());
        assertFalse(r.budgetExtended());
        assertMoney("800", r.maxPriceUsed());
    }

    @Test
    void siNoHayCoincidenciasExactasAmpliaElPresupuestoDiezPorCiento() {
        givenAvailable(room(1, "Jesus Maria", "850", true, false, List.of("Agua", "Luz"), 80));

        RoomFilterResponse r = service.search("ana@upc.edu.pe", "Jesus Maria", new BigDecimal("800"), null, null, null);

        assertEquals(1, r.rooms().size());
        assertTrue(r.budgetExtended());
        assertMoney("880", r.maxPriceUsed());
    }

    @Test
    void sinResultadosAunAmpliandoDevuelveListaVacia() {
        givenAvailable(room(1, "Jesus Maria", "1200", true, false, List.of("Agua"), 80));

        RoomFilterResponse r = service.search("ana@upc.edu.pe", "Jesus Maria", new BigDecimal("800"), null, null, null);

        assertTrue(r.rooms().isEmpty());
        assertFalse(r.budgetExtended());
        assertMoney("800", r.maxPriceUsed());
    }

    @Test
    void ordenaPorMejorMatchYLuegoPorPrecio() {
        givenAvailable(
                room(1, "Jesus Maria", "700", true, false, List.of("Agua"), 90),
                room(2, "Jesus Maria", "600", true, false, List.of("Agua"), 90),
                room(3, "Jesus Maria", "800", true, false, List.of("Agua"), 95));

        RoomFilterResponse r = service.search("ana@upc.edu.pe", "Jesus Maria", null, null, null, null);

        assertEquals(List.of(3L, 2L, 1L), r.rooms().stream().map(RoomResponse::id).toList());
    }

    @Test
    void exigeAlMenosUnCriterio() {
        assertThrows(BusinessRuleException.class,
                () -> service.search("ana@upc.edu.pe", null, null, null, null, List.of()));
        assertThrows(BusinessRuleException.class,
                () -> service.search("ana@upc.edu.pe", "  ", null, null, null, null));
    }

    @Test
    void avisaSiElDistritoNoSeReconoce() {
        givenAvailable();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.search("ana@upc.edu.pe", "Narnia", null, null, null, null));

        assertTrue(ex.getMessage().contains("No reconozco el distrito"));
    }

    @Test
    void avisaSiUnServicioNoSeReconoce() {
        givenAvailable();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.search("ana@upc.edu.pe", null, null, null, null, List.of("Piscina")));

        assertTrue(ex.getMessage().contains("Servicio no reconocido"));
    }

    @Test
    void buscaPorNombreIgnorandoTildesYMayusculas() {
        givenAvailable(
                room(1, "Jesus Maria", "700", true, false, List.of("Agua"), 80),
                room(2, "San Miguel", "650", true, false, List.of("Agua"), 80));

        List<RoomResponse> r = service.findAvailableByName("ana@upc.edu.pe", "HABITACIÓN 2", null);

        assertEquals(1, r.size());
        assertEquals(2L, r.get(0).id());
    }

    @Test
    void buscaPorNombreYDistritoParaDistinguirNombresRepetidos() {
        // dos habitaciones con el mismo nombre en distritos distintos
        givenAvailable(
                new RoomResponse(1L, 1L, "Cuarto del fondo", "", new BigDecimal("700"), true, false,
                        RoomStatus.AVAILABLE, List.of(), "Santiago de Surco", 80),
                new RoomResponse(2L, 2L, "Cuarto del fondo", "", new BigDecimal("650"), true, false,
                        RoomStatus.AVAILABLE, List.of(), "San Miguel", 80));

        assertEquals(2, service.findAvailableByName("ana@upc.edu.pe", "cuarto del fondo", null).size());
        List<RoomResponse> surco = service.findAvailableByName("ana@upc.edu.pe", "cuarto del fondo", "Surco");
        assertEquals(1, surco.size());
        assertEquals(1L, surco.get(0).id());
    }

    @Test
    void buscarPorNombreExigeUnNombre() {
        assertThrows(BusinessRuleException.class, () -> service.findAvailableByName("ana@upc.edu.pe", " ", null));
    }

    @Test
    void rechazaUnPresupuestoNoPositivo() {
        assertThrows(BusinessRuleException.class,
                () -> service.search("ana@upc.edu.pe", "Jesus Maria", BigDecimal.ZERO, null, null, null));
    }
}
