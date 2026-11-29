package edu.upc.campusnest.service;

import edu.upc.campusnest.dto.response.PriceReferenceResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.exception.ResourceNotFoundException;
import edu.upc.campusnest.model.District;
import edu.upc.campusnest.model.Room;
import edu.upc.campusnest.model.RoomStatus;
import edu.upc.campusnest.repository.DistrictRepository;
import edu.upc.campusnest.repository.RoomRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** US 19: reglas del precio de referencia (las que usa la herramienta get_market_reference_price). */
@ExtendWith(MockitoExtension.class)
class PriceReferenceServiceTest {
    @Mock DistrictRepository districtRepository;
    @Mock RoomRepository roomRepository;
    @InjectMocks PriceReferenceService service;

    private final District surco = District.builder().id(1L).name("Santiago de Surco").build();
    private final District sanMiguel = District.builder().id(2L).name("San Miguel").build();
    private final District sanMartin = District.builder().id(3L).name("San Martin de Porres").build();

    private static Room room(String price, boolean furnished, boolean privateBathroom) {
        return Room.builder().monthlyPrice(new BigDecimal(price)).furnished(furnished)
                .privateBathroom(privateBathroom).status(RoomStatus.AVAILABLE).build();
    }

    private void districtsExist() {
        when(districtRepository.findAll()).thenReturn(List.of(surco, sanMiguel, sanMartin));
    }

    private void surcoRooms(Room... rooms) {
        when(roomRepository.findByProperty_District_IdAndStatusIn(eq(1L), anyCollection()))
                .thenReturn(List.of(rooms));
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    @Test
    void calculaPromedioMinimoMaximoYRangoSugerido() {
        districtsExist();
        surcoRooms(room("800", true, true), room("900", true, true), room("1000", true, true));

        PriceReferenceResponse r = service.referencePrice("Santiago de Surco", null, null, null);

        assertEquals(3, r.comparableCount());
        assertMoney("900", r.averagePrice());
        assertMoney("800", r.minPrice());
        assertMoney("1000", r.maxPrice());
        assertMoney("860", r.suggestedMin());   // 900 - 5% = 855 -> 860
        assertMoney("950", r.suggestedMax());   // 900 + 5% = 945 -> 950
        assertNull(r.percentAboveAverage());
        assertFalse(r.aboveMarket());
    }

    @Test
    void reconoceElDistritoSinTildeEnMayusculasOParcial() {
        districtsExist();
        surcoRooms(room("800", true, true), room("900", true, true), room("1000", true, true));

        assertEquals("Santiago de Surco", service.referencePrice("SANTIAGO DE SURCO", null, null, null).district());
        assertEquals("Santiago de Surco", service.referencePrice("surco", null, null, null).district());
    }

    @Test
    void filtraPorAmobladoYBanoPropio() {
        districtsExist();
        surcoRooms(room("700", false, false), room("800", true, true), room("900", true, true),
                room("1000", true, true), room("500", false, true));

        PriceReferenceResponse r = service.referencePrice("Surco", true, true, null);

        assertEquals(3, r.comparableCount());
        assertMoney("900", r.averagePrice());
    }

    @Test
    void avisaSiHayMenosDeTresHabitacionesSimilares() {
        districtsExist();
        surcoRooms(room("800", true, true), room("900", true, true), room("500", false, false));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.referencePrice("Surco", true, true, null));

        assertTrue(ex.getMessage().contains("Solo hay 2 habitaciones similares"));
    }

    @Test
    void fallaSiElDistritoNoSeReconoce() {
        districtsExist();

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> service.referencePrice("Narnia", null, null, null));

        assertTrue(ex.getMessage().contains("Distritos disponibles"));
    }

    @Test
    void pideAclararSiElDistritoEsAmbiguo() {
        districtsExist();

        assertThrows(BusinessRuleException.class, () -> service.referencePrice("San", null, null, null));
    }

    @Test
    void pideElDistritoSiNoSeIndico() {
        assertThrows(BusinessRuleException.class, () -> service.referencePrice(" ", null, null, null));
    }

    @Test
    void marcaPrecioMuyPorEncimaDelPromedioSoloSiSuperaElTreintaPorCiento() {
        districtsExist();
        surcoRooms(room("800", true, true), room("900", true, true), room("1000", true, true));

        PriceReferenceResponse alto = service.referencePrice("Surco", null, null, new BigDecimal("1200"));
        PriceReferenceResponse moderado = service.referencePrice("Surco", null, null, new BigDecimal("1100"));

        assertTrue(alto.aboveMarket());           // 1200 es 33% sobre 900
        assertEquals(33, alto.percentAboveAverage());
        assertFalse(moderado.aboveMarket());      // 1100 es 22% sobre 900
        assertEquals(22, moderado.percentAboveAverage());
    }
}
