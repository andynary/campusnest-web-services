package edu.upc.campusnest.agent.tools;

import edu.upc.campusnest.agent.dto.ApplicationDraftResult;
import edu.upc.campusnest.agent.dto.MyApplicationsResult;
import edu.upc.campusnest.agent.dto.RoomSearchResult;
import edu.upc.campusnest.agent.dto.SeekerRoomOption;
import edu.upc.campusnest.agent.service.AgentDraftStore;
import edu.upc.campusnest.dto.response.ApplicationDraftResponse;
import edu.upc.campusnest.dto.response.ApplicationResponse;
import edu.upc.campusnest.dto.response.RoomFilterResponse;
import edu.upc.campusnest.dto.response.RoomResponse;
import edu.upc.campusnest.exception.BusinessRuleException;
import edu.upc.campusnest.exception.ResourceNotFoundException;
import edu.upc.campusnest.service.ApplicationService;
import edu.upc.campusnest.service.RoomFilterService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/**
 * Herramientas del agente del estudiante buscador (US 21 y US 22). No tienen logica de negocio: llaman
 * a RoomFilterService y ApplicationService. El correo sale del token (SecurityContextHolder), nunca del
 * modelo, y se valida el rol.
 * La postulacion (US 22) es en dos pasos: la herramienta solo PREPARA el borrador; enviarla ocurre cuando
 * el estudiante pulsa el boton de la tarjeta (endpoint de confirmacion), nunca por decision del modelo.
 */
@Component
@RequiredArgsConstructor
public class SeekerAgentTools {

    /** Maximo de tarjetas que se muestran en el chat. */
    private static final int MAX_CARDS = 6;

    private final RoomFilterService roomFilterService;
    private final ApplicationService applicationService;
    private final AgentDraftStore draftStore;

    @Tool(name = "search_rooms", description = """
            Busca habitaciones DISPONIBLES del catalogo de CampusNest segun los criterios del estudiante. \
            Todos los criterios son opcionales pero debes enviar al menos uno. \
            Devuelve cuantas habitaciones cumplen (totalFound) y las primeras. Si no hay coincidencias exactas \
            y se indico un presupuesto, prueba una vez con el presupuesto ampliado 10% y lo indica en budgetExtended \
            y maxPriceUsed. Usala siempre que el estudiante pida buscar o filtrar habitaciones.""")
    public RoomSearchResult searchRooms(
            @ToolParam(description = "Distrito, por ejemplo Jesus Maria o Santiago de Surco", required = false) String district,
            @ToolParam(description = "Presupuesto maximo mensual en soles. 'Menos de S/ 800' es 800", required = false) BigDecimal maxPrice,
            @ToolParam(description = "true si debe ser amoblada, false si no amoblada. Omitir si no lo dijo", required = false) Boolean furnished,
            @ToolParam(description = "true si debe tener bano propio, false si bano compartido. Omitir si no lo dijo", required = false) Boolean privateBathroom,
            @ToolParam(description = "Servicios que deben estar incluidos. Valores validos: Agua, Luz, Internet, Gas, Limpieza, Lavanderia, Cable. Wifi es Internet", required = false) List<String> services) {
        try {
            String email = currentSeekerEmail();
            RoomFilterResponse result = roomFilterService.search(email, district, maxPrice, furnished, privateBathroom, services);
            List<SeekerRoomOption> cards = result.rooms().stream().limit(MAX_CARDS).map(SeekerAgentTools::toOption).toList();
            AgentSearchResults.set(cards);   // las tarjetas del chat salen de aqui, no del texto del modelo
            return RoomSearchResult.ok(result.rooms().size(), result.budgetExtended(), result.maxPriceUsed(), cards);
        } catch (BusinessRuleException e) {
            return RoomSearchResult.fail("RULE", e.getMessage());
        } catch (AccessDeniedException e) {
            return RoomSearchResult.fail("FORBIDDEN", e.getMessage());
        } catch (RuntimeException e) {
            return RoomSearchResult.fail("ERROR", "No pude consultar el catalogo en este momento");
        }
    }

    /**
     * US 22: identifica la habitacion a la que quiere postular. NO muestra tarjetas en el chat (solo le sirve
     * al agente para obtener el id): por eso no toca AgentSearchResults.
     */
    @Tool(name = "find_rooms_by_name", description = """
            Busca habitaciones DISPONIBLES por su NOMBRE (y opcionalmente el distrito), para identificar a cual \
            quiere postular el estudiante, por ejemplo 'el Cuarto del fondo en Surco'. Devuelve como maximo 5 \
            habitaciones con su id (roomId), nombre, distrito y precio. Usala antes de prepare_application cuando \
            el estudiante nombre la habitacion y no tengas su id.""")
    public RoomSearchResult findRoomsByName(
            @ToolParam(description = "Nombre de la habitacion, por ejemplo Cuarto del fondo") String roomName,
            @ToolParam(description = "Distrito para distinguir habitaciones con el mismo nombre. Omitir si no lo dijo", required = false) String district) {
        try {
            String email = currentSeekerEmail();
            List<SeekerRoomOption> found = roomFilterService.findAvailableByName(email, roomName, district).stream()
                    .map(SeekerAgentTools::toOption).toList();
            return RoomSearchResult.ok(found.size(), false, null, found);
        } catch (BusinessRuleException e) {
            return RoomSearchResult.fail("RULE", e.getMessage());
        } catch (AccessDeniedException e) {
            return RoomSearchResult.fail("FORBIDDEN", e.getMessage());
        } catch (RuntimeException e) {
            return RoomSearchResult.fail("ERROR", "No pude consultar el catalogo en este momento");
        }
    }

    /** US 22: prepara la postulacion. NO la envia: eso solo ocurre cuando el estudiante pulsa "Confirmar postulacion". */
    @Tool(name = "prepare_application", description = """
            PREPARA la postulacion del estudiante a UNA habitacion. NO la envia: solo deja un resumen que el \
            estudiante debe confirmar con el boton 'Confirmar postulacion'. Valida que la habitacion siga \
            disponible y que el estudiante no haya postulado antes. Usala solo cuando ya tengas identificada UNA \
            habitacion concreta (roomId obtenido con find_rooms_by_name o search_rooms).""")
    public ApplicationDraftResult prepareApplication(
            @ToolParam(description = "Id numerico de la habitacion (roomId), tal como lo devolvio otra herramienta") Long roomId) {
        try {
            String email = currentSeekerEmail();
            ApplicationDraftResponse draft = applicationService.previewApplication(email, roomId);
            draftStore.saveApplication(email, draft);   // queda esperando la confirmacion del boton
            AgentDrafts.setApplication(draft);          // la tarjeta del chat sale de aqui, no del texto del modelo
            return ApplicationDraftResult.ok(draft);
        } catch (BusinessRuleException e) {
            return ApplicationDraftResult.fail("RULE", e.getMessage());
        } catch (ResourceNotFoundException e) {
            return ApplicationDraftResult.fail("NOT_FOUND", e.getMessage());
        } catch (AccessDeniedException e) {
            return ApplicationDraftResult.fail("FORBIDDEN", e.getMessage());
        } catch (RuntimeException e) {
            return ApplicationDraftResult.fail("ERROR", "No pude preparar la postulacion en este momento");
        }
    }

    /** US 22: estado de las postulaciones del estudiante (solo las suyas, por el token). */
    @Tool(name = "list_my_applications", description = """
            Lista las postulaciones que el estudiante ya envio, de la mas reciente a la mas antigua: nombre de la \
            habitacion, estado (PENDING pendiente, ACCEPTED aceptada, REJECTED rechazada) y fecha. \
            Usala cuando pregunte como van sus solicitudes o postulaciones.""")
    public MyApplicationsResult listMyApplications() {
        try {
            String email = currentSeekerEmail();
            List<MyApplicationsResult.ApplicationSummary> list = applicationService.listMine(email).stream()
                    .sorted(Comparator.comparing(ApplicationResponse::createdAt).reversed())
                    .map(a -> new MyApplicationsResult.ApplicationSummary(
                            a.roomId(), a.roomName(), a.status().name(), a.createdAt().toLocalDate().toString()))
                    .toList();
            return MyApplicationsResult.ok(list);
        } catch (AccessDeniedException e) {
            return MyApplicationsResult.fail("FORBIDDEN", e.getMessage());
        } catch (RuntimeException e) {
            return MyApplicationsResult.fail("ERROR", "No pude consultar tus postulaciones en este momento");
        }
    }

    private static SeekerRoomOption toOption(RoomResponse r) {
        return new SeekerRoomOption(r.id(), r.propertyId(), r.name(), r.district(), r.monthlyPrice(),
                r.furnished(), r.privateBathroom(), r.services(),
                r.compatibilityScore() == null ? 0 : r.compatibilityScore());
    }

    /** Correo del usuario autenticado; solo el rol SEEKER puede usar estas herramientas. */
    private static String currentSeekerEmail() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean seeker = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SEEKER".equals(a.getAuthority()));
        if (!seeker) {
            throw new AccessDeniedException("Solo un estudiante buscador puede usar esta herramienta");
        }
        return auth.getName();
    }
}
