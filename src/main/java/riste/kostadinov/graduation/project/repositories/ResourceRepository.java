package riste.kostadinov.graduation.project.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import riste.kostadinov.graduation.project.domains.Resource;
import org.springframework.data.jpa.repository.JpaRepository;
import riste.kostadinov.graduation.project.domains.dtos.projections.ResourceServiceProjection;

import java.util.List;
import java.util.Optional;

public interface ResourceRepository extends JpaRepository<Resource, Long> {
    @Query(value = "select id, name, address, description, price from (select r.id as id, r.name as name, r.address as address, r.description as description from resources r where r.location_id=:locationId) as r2 join resource_service on id=resource_id and service_id=:serviceId ", nativeQuery = true)
    List<ResourceServiceProjection> findResourcesWithLocationIdAndServiceId(Long locationId, Long serviceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resource r where r.id = :id")
    Optional<Resource> findByIdForUpdate(Long id);

    @Query(value = "select exists(select 1 from resource_service where resource_id = :clinicId and service_id = :serviceId)", nativeQuery = true)
    boolean offersService(Long clinicId, Long serviceId);
}
