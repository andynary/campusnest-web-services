package edu.upc.campusnest.repository;

import edu.upc.campusnest.model.Room;
import edu.upc.campusnest.model.RoomStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {
    List<Room> findByPropertyId(Long propertyId);

    /** US 19: habitaciones de un distrito en ciertos estados (base para la referencia de precios). */
    List<Room> findByProperty_District_IdAndStatusIn(Long districtId, Collection<RoomStatus> statuses);

    /** Habitaciones de todas las propiedades de un anfitrion (usado por los datos de ejemplo). */
    List<Room> findByProperty_Owner_Email(String email);
}
