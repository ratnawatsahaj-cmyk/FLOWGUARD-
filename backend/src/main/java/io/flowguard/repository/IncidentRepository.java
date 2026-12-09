package io.flowguard.repository;

import io.flowguard.domain.entity.Incident;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentRepository extends JpaRepository<Incident, Long> {
    Optional<Incident> findByIncidentCode(String incidentCode);
    List<Incident> findAllByOrderByDetectedAtDesc();
    long countByStatusNot(Incident.IncidentStatus status);
    Optional<Incident> findFirstByEndpointAndStatusNotOrderByDetectedAtDesc(String endpoint, Incident.IncidentStatus status);
}
