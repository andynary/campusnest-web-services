package edu.upc.campusnest.service;

import edu.upc.campusnest.dto.request.RoomRequest;
import edu.upc.campusnest.dto.request.RoomServicesRequest;
import edu.upc.campusnest.dto.response.ListingDraftResponse;
import edu.upc.campusnest.dto.response.PropertyResponse;
import edu.upc.campusnest.dto.response.RoomResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.exception.ResourceNotFoundException;
import edu.upc.campusnest.model.IncludedService;
import edu.upc.campusnest.model.RoomStatus;
import edu.upc.campusnest.repository.IncludedServiceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** US 23: publicacion asistida. Preparar el borrador NO guarda nada; publicar crea la habitacion con sus servicios. */
@ExtendWith(MockitoExtension.class)
class ListingServiceTest {
    @Mock PropertyService propertyService;
    @Mock IncludedServiceRepository serviceRepository;
    @InjectMocks ListingService service;

    private static final String HOST = "ana@upc.edu.pe";

    private static RoomResponse room(long id, String name) {
        return new RoomResponse(id, 10L, name, "", new BigDecimal("650"), false, false,
                RoomStatus.AVAILABLE, List.of(), "San Miguel", null);
    }

    /** El anfitrion tiene una propiedad en San Miguel con una habitacion, y el catalogo de servicios. */
    private void givenHostWithProperty() {
        lenient().when(propertyService.myProperties(HOST)).thenReturn(List.of(
                new PropertyResponse(10L, "Casa San Miguel", "San Miguel", List.of(room(1, "Habitacion 1")))));
        lenient().when(serviceRepository.findAll()).thenReturn(List.of(
                IncludedService.builder().id(1L).name("Agua").build(),
                IncludedService.builder().id(2L).name("Luz").build(),
                IncludedService.builder().id(3L).name("Internet").build()));
    }

    @Test
    void preparaElBorradorConLosServiciosIgnorandoTildesYMayusculas() {
        givenHostWithProperty();

        ListingDraftResponse draft = service.prepare(HOST, 10L, "Cuarto del fondo", new BigDecimal("650"),
                false, false, List.of("internet", "LUZ"), null);

        assertEquals(10L, draft.propertyId());
        assertEquals("San Miguel", draft.district());
        assertEquals("Cuarto del fondo", draft.roomName());
        assertEquals(0, new BigDecimal("650").compareTo(draft.monthlyPrice()));
        assertFalse(draft.privateBathroom());
        assertEquals(List.of("Internet", "Luz"), draft.services());
        assertEquals(List.of(3L, 2L), draft.serviceIds());
        assertFalse(draft.id().isBlank());
    }

    @Test
    void prepararNoCreaNingunaHabitacion() {
        givenHostWithProperty();

        service.prepare(HOST, 10L, "Cuarto", new BigDecimal("650"), true, true, List.of("Agua"), null);

        verify(propertyService, never()).addRoom(any(), any(), any());
        verify(propertyService, never()).setRoomServices(any(), any(), any());
    }

    @Test
    void sinNombreLeAsignaElSiguienteNumeroDeHabitacion() {
        givenHostWithProperty();

        ListingDraftResponse draft = service.prepare(HOST, 10L, "  ", new BigDecimal("650"), null, null, null, null);

        assertEquals("Habitación 2", draft.roomName());
        assertTrue(draft.services().isEmpty());
    }

    @Test
    void exigeLaTarifaMensual() {
        givenHostWithProperty();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.prepare(HOST, 10L, "Cuarto", null, null, null, null, null));

        assertTrue(ex.getMessage().contains("tarifa"));
    }

    @Test
    void rechazaUnaTarifaMenorACien() {
        givenHostWithProperty();

        assertThrows(BusinessRuleException.class,
                () -> service.prepare(HOST, 10L, "Cuarto", new BigDecimal("50"), null, null, null, null));
    }

    @Test
    void noPermitePrepararEnUnaPropiedadQueNoEsDelAnfitrion() {
        givenHostWithProperty();

        assertThrows(ResourceNotFoundException.class,
                () -> service.prepare(HOST, 99L, "Cuarto", new BigDecimal("650"), null, null, null, null));
    }

    @Test
    void avisaSiUnServicioNoSeReconoce() {
        givenHostWithProperty();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.prepare(HOST, 10L, "Cuarto", new BigDecimal("650"), null, null, List.of("Piscina"), null));

        assertTrue(ex.getMessage().contains("Servicio no reconocido"));
        assertTrue(ex.getMessage().contains("Agua"));
    }

    @Test
    void publicarCreaLaHabitacionYLeAsignaSusServicios() {
        ListingDraftResponse draft = new ListingDraftResponse("d1", 10L, "Casa San Miguel", "San Miguel",
                "Cuarto del fondo", "Con ventana", new BigDecimal("650"), true, false,
                List.of("Agua", "Luz"), List.of(1L, 2L));
        when(propertyService.addRoom(eq(HOST), eq(10L), any(RoomRequest.class))).thenReturn(room(5, "Cuarto del fondo"));
        when(propertyService.setRoomServices(eq(HOST), eq(5L), any(RoomServicesRequest.class)))
                .thenReturn(room(5, "Cuarto del fondo"));

        RoomResponse result = service.publish(HOST, draft);

        assertEquals(5L, result.id());
        ArgumentCaptor<RoomRequest> roomReq = ArgumentCaptor.forClass(RoomRequest.class);
        verify(propertyService).addRoom(eq(HOST), eq(10L), roomReq.capture());
        assertEquals("Cuarto del fondo", roomReq.getValue().name());
        assertTrue(roomReq.getValue().furnished());
        assertFalse(roomReq.getValue().privateBathroom());
        ArgumentCaptor<RoomServicesRequest> svcReq = ArgumentCaptor.forClass(RoomServicesRequest.class);
        verify(propertyService).setRoomServices(eq(HOST), eq(5L), svcReq.capture());
        assertEquals(List.of(1L, 2L), svcReq.getValue().serviceIds());
    }

    @Test
    void publicarSinServiciosNoLlamaALaAsignacionDeServicios() {
        ListingDraftResponse draft = new ListingDraftResponse("d1", 10L, "Casa San Miguel", "San Miguel",
                "Cuarto", null, new BigDecimal("650"), false, false, List.of(), List.of());
        when(propertyService.addRoom(eq(HOST), eq(10L), any(RoomRequest.class))).thenReturn(room(5, "Cuarto"));

        service.publish(HOST, draft);

        verify(propertyService, never()).setRoomServices(any(), any(), any());
    }
}
