package edu.upc.campusnest.service;

import edu.upc.campusnest.dto.response.ApplicationDraftResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.exception.ResourceNotFoundException;
import edu.upc.campusnest.model.District;
import edu.upc.campusnest.model.Property;
import edu.upc.campusnest.model.Room;
import edu.upc.campusnest.model.RoomStatus;
import edu.upc.campusnest.model.User;
import edu.upc.campusnest.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {
    @Mock ApplicationRepository applicationRepository;
    @Mock RoomRepository roomRepository;
    @Mock UserRepository userRepository;
    @Mock StudentProfileRepository profileRepository;
    @InjectMocks ApplicationService service;

    @Test
    void noPermitePostularAUnaHabitacionOculta() {
        Room room = Room.builder().id(1L).status(RoomStatus.HIDDEN).build();
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        assertThrows(BusinessRuleException.class, () -> service.apply("maria@upc.edu.pe", 1L));
    }

    @Test
    void noPermitePostularDosVecesALaMismaHabitacion() {
        Room room = Room.builder().id(1L).status(RoomStatus.AVAILABLE).build();
        User user = User.builder().id(2L).email("maria@upc.edu.pe").build();
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(userRepository.findByEmail("maria@upc.edu.pe")).thenReturn(Optional.of(user));
        when(applicationRepository.existsByRoomIdAndApplicantId(1L, 2L)).thenReturn(true);
        assertThrows(BusinessRuleException.class, () -> service.apply("maria@upc.edu.pe", 1L));
    }

    // ---- US 22: vista previa de la postulacion (no guarda nada) ----

    private Room availableRoom() {
        Property property = Property.builder().id(10L)
                .district(District.builder().id(1L).name("Santiago de Surco").build()).build();
        return Room.builder().id(1L).name("Cuarto del fondo").property(property)
                .monthlyPrice(new BigDecimal("780")).furnished(true).privateBathroom(false)
                .status(RoomStatus.AVAILABLE).build();
    }

    @Test
    void laVistaPreviaArmaElBorradorSinGuardarLaPostulacion() {
        User user = User.builder().id(2L).email("maria@upc.edu.pe").build();
        when(roomRepository.findById(1L)).thenReturn(Optional.of(availableRoom()));
        when(userRepository.findByEmail("maria@upc.edu.pe")).thenReturn(Optional.of(user));
        when(applicationRepository.existsByRoomIdAndApplicantId(1L, 2L)).thenReturn(false);

        ApplicationDraftResponse draft = service.previewApplication("maria@upc.edu.pe", 1L);

        assertEquals(1L, draft.roomId());
        assertEquals("Cuarto del fondo", draft.roomName());
        assertEquals("Santiago de Surco", draft.district());
        verify(applicationRepository, never()).save(any());
    }

    @Test
    void laVistaPreviaAvisaSiYaPostulaste() {
        User user = User.builder().id(2L).email("maria@upc.edu.pe").build();
        when(roomRepository.findById(1L)).thenReturn(Optional.of(availableRoom()));
        when(userRepository.findByEmail("maria@upc.edu.pe")).thenReturn(Optional.of(user));
        when(applicationRepository.existsByRoomIdAndApplicantId(1L, 2L)).thenReturn(true);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.previewApplication("maria@upc.edu.pe", 1L));

        assertEquals("Ya postulaste a esta habitacion", ex.getMessage());
    }

    @Test
    void laVistaPreviaAvisaSiLaHabitacionYaNoEstaDisponible() {
        Room room = availableRoom();
        room.setStatus(RoomStatus.OCCUPIED);
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));

        assertThrows(BusinessRuleException.class, () -> service.previewApplication("maria@upc.edu.pe", 1L));
    }

    @Test
    void laVistaPreviaFallaSiLaHabitacionNoExiste() {
        when(roomRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.previewApplication("maria@upc.edu.pe", 99L));
    }
}
