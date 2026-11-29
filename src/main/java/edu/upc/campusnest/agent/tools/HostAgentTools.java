package edu.upc.campusnest.agent.tools;

import edu.upc.campusnest.agent.dto.ListingDraftResult;
import edu.upc.campusnest.agent.dto.PriceReferenceResult;
import edu.upc.campusnest.agent.dto.PropertyOption;
import edu.upc.campusnest.agent.dto.RoomOption;
import edu.upc.campusnest.agent.dto.RoomStatusResult;
import edu.upc.campusnest.agent.service.AgentDraftStore;
import edu.upc.campusnest.dto.response.ListingDraftResponse;
import edu.upc.campusnest.dto.response.RoomResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.exception.ResourceNotFoundException;
import edu.upc.campusnest.model.RoomStatus;
import edu.upc.campusnest.service.ListingService;
import edu.upc.campusnest.service.PriceReferenceService;
import edu.upc.campusnest.service.PropertyService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * Herramientas del agente del anfitrion. SIN logica de negocio: solo puentes hacia los servicios.
 * El anfitrion NUNCA viene del modelo: se toma del token (SecurityContext), asi el agente no puede
 * actuar sobre habitaciones de otra persona aunque se le pida.
 * La publicacion (US 23) es en dos pasos: la herramienta solo PREPARA el borrador; publicar ocurre cuando
 * el anfitrion pulsa el boton de la tarjeta (endpoint de confirmacion), nunca por decision del modelo.
 */
@Component
@RequiredArgsConstructor
public class HostAgentTools {

    private final PropertyService propertyService;
    private final PriceReferenceService priceReferenceService;
    private final ListingService listingService;
    private final AgentDraftStore draftStore;

    @Tool(name = "list_my_rooms", description = """
            Lista TODAS las habitaciones del anfitrion que esta conversando: id, nombre, propiedad (titulo), \
            distrito, estado (AVAILABLE, OCCUPIED, HIDDEN o SUSPENDED) y precio mensual. \
            Usala siempre antes de cambiar el estado de una habitacion, para identificar cual es.""")
    public List<RoomOption> listMyRooms() {
        String email = currentHostEmail();
        return propertyService.myProperties(email).stream()
                .flatMap(p -> p.rooms().stream().map(r -> toOption(r, p.title(), p.district())))
                .toList();
    }

    @Tool(name = "update_room_status", description = """
            Cambia el estado de UNA habitacion del anfitrion. Por ahora solo admite el estado OCCUPIED \
            (marcar como ocupada), lo que la retira de la busqueda publica. \
            Usala solo cuando ya tengas identificada UNA habitacion concreta (id obtenido con list_my_rooms).""")
    public RoomStatusResult updateRoomStatus(
            @ToolParam(description = "Id numerico de la habitacion, tal como lo devolvio list_my_rooms") Long roomId,
            @ToolParam(description = "Nuevo estado. Solo se admite OCCUPIED") String status) {
        try {
            String email = currentHostEmail();
            if (!isOccupied(status)) {
                return RoomStatusResult.fail("UNSUPPORTED_STATUS",
                        "Por ahora solo se puede marcar una habitacion como ocupada (OCCUPIED)");
            }
            RoomResponse updated = propertyService.markRoomOccupied(email, roomId);
            AgentActions.markRoomsChanged();
            return RoomStatusResult.ok(toOption(updated, null, updated.district()));
        } catch (BusinessRuleException e) {
            return RoomStatusResult.fail("RULE", e.getMessage());
        } catch (ResourceNotFoundException e) {
            return RoomStatusResult.fail("NOT_FOUND", e.getMessage());
        } catch (AccessDeniedException e) {
            return RoomStatusResult.fail("FORBIDDEN", e.getMessage());
        }
    }

    @Tool(name = "get_market_reference_price", description = """
            Calcula una tarifa mensual de referencia para una habitacion a partir de habitaciones similares \
            ya registradas en el mismo distrito: devuelve cuantas encontro, promedio, minimo, maximo y un rango sugerido. \
            Usala cuando el anfitrion pregunte a cuanto alquilar un cuarto o si su precio es adecuado. \
            Necesitas al menos el distrito: si no lo dijo, preguntaselo antes de llamar. \
            Si el anfitrion menciono el precio que quiere cobrar, pasalo en declaredPrice.""")
    public PriceReferenceResult getMarketReferencePrice(
            @ToolParam(description = "Nombre del distrito, por ejemplo Santiago de Surco o San Miguel") String district,
            @ToolParam(description = "true si la habitacion es amoblada, false si no lo es. Omitir si no lo dijo", required = false) Boolean furnished,
            @ToolParam(description = "true si tiene bano propio, false si es compartido. Omitir si no lo dijo", required = false) Boolean privateBathroom,
            @ToolParam(description = "Precio mensual en soles que el anfitrion piensa cobrar. Omitir si no lo dijo", required = false) BigDecimal declaredPrice) {
        try {
            currentHostEmail();   // solo el rol HOST puede consultar
            return PriceReferenceResult.ok(
                    priceReferenceService.referencePrice(district, furnished, privateBathroom, declaredPrice));
        } catch (BusinessRuleException e) {
            return PriceReferenceResult.fail("RULE", e.getMessage());
        } catch (ResourceNotFoundException e) {
            return PriceReferenceResult.fail("NOT_FOUND", e.getMessage());
        } catch (AccessDeniedException e) {
            return PriceReferenceResult.fail("FORBIDDEN", e.getMessage());
        } catch (RuntimeException e) {
            return PriceReferenceResult.fail("ERROR",
                    "No pude consultar las estadisticas de precios en este momento");
        }
    }

    /** US 23: propiedades del anfitrion, para saber en cual va la habitacion nueva. */
    @Tool(name = "list_my_properties", description = """
            Lista las PROPIEDADES (casas o departamentos) del anfitrion que esta conversando: id, titulo, distrito \
            y cuantas habitaciones tiene. Usala siempre antes de preparar la publicacion de una habitacion, \
            para identificar en cual propiedad va (por ejemplo, 'mi casa de San Miguel').""")
    public List<PropertyOption> listMyProperties() {
        String email = currentHostEmail();
        return propertyService.myProperties(email).stream()
                .map(p -> new PropertyOption(p.id(), p.title(), p.district(), p.rooms().size()))
                .toList();
    }

    /** US 23: prepara el borrador. NO publica: eso solo ocurre cuando el anfitrion pulsa "Publicar ahora". */
    @Tool(name = "prepare_room_listing", description = """
            PREPARA el borrador de una habitacion nueva en una propiedad del anfitrion. NO la publica: solo deja \
            un resumen que el anfitrion debe confirmar con el boton 'Publicar ahora'. \
            Usala solo cuando ya tengas UNA propiedad concreta (propertyId obtenido con list_my_properties) y la \
            tarifa mensual. Si el anfitrion pide corregir algo del borrador, vuelve a llamarla con todos los datos \
            actualizados: el nuevo borrador reemplaza al anterior.""")
    public ListingDraftResult prepareRoomListing(
            @ToolParam(description = "Id numerico de la propiedad, tal como lo devolvio list_my_properties") Long propertyId,
            @ToolParam(description = "Tarifa mensual en soles, por ejemplo 650") BigDecimal monthlyPrice,
            @ToolParam(description = "Nombre de la habitacion, por ejemplo Cuarto del fondo. Omitir si no lo dijo", required = false) String roomName,
            @ToolParam(description = "true si es amoblada, false si no. Omitir si no lo dijo", required = false) Boolean furnished,
            @ToolParam(description = "true si tiene bano propio, false si es compartido. Omitir si no lo dijo", required = false) Boolean privateBathroom,
            @ToolParam(description = "Servicios incluidos. Valores validos: Agua, Luz, Internet, Gas, Limpieza, Lavanderia, Cable. Wifi es Internet", required = false) List<String> services,
            @ToolParam(description = "Descripcion breve de la habitacion. Omitir si no la dio", required = false) String description) {
        try {
            String email = currentHostEmail();
            ListingDraftResponse draft = listingService.prepare(email, propertyId, roomName, monthlyPrice,
                    furnished, privateBathroom, services, description);
            draftStore.saveListing(email, draft);   // queda esperando la confirmacion del boton
            AgentDrafts.setListing(draft);          // la tarjeta del chat sale de aqui, no del texto del modelo
            return ListingDraftResult.ok(draft);
        } catch (BusinessRuleException e) {
            return ListingDraftResult.fail("RULE", e.getMessage());
        } catch (ResourceNotFoundException e) {
            return ListingDraftResult.fail("NOT_FOUND", e.getMessage());
        } catch (AccessDeniedException e) {
            return ListingDraftResult.fail("FORBIDDEN", e.getMessage());
        } catch (RuntimeException e) {
            return ListingDraftResult.fail("ERROR", "No pude preparar la publicacion en este momento");
        }
    }

    private static boolean isOccupied(String status) {
        if (status == null) return false;
        String s = status.trim().toUpperCase(Locale.ROOT);
        return s.equals(RoomStatus.OCCUPIED.name()) || s.equals("OCUPADA");
    }

    private static RoomOption toOption(RoomResponse r, String propertyTitle, String district) {
        return new RoomOption(r.id(), r.name(), propertyTitle, district, r.status().name(), r.monthlyPrice());
    }

    /** Correo del usuario logueado; solo el rol HOST puede usar estas herramientas. */
    private static String currentHostEmail() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isHost = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_HOST"));
        if (!isHost) {
            throw new AccessDeniedException("Solo un anfitrion puede usar estas herramientas");
        }
        return auth.getName();
    }
}
