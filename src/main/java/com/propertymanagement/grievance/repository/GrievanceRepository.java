package com.propertymanagement.grievance.repository;

import com.propertymanagement.grievance.domain.Grievance;
import com.propertymanagement.grievance.domain.GrievanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GrievanceRepository extends JpaRepository<Grievance, UUID> {

	Page<Grievance> findAllByRaisedByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

	Page<Grievance> findAllByPropertyIdOrderByCreatedAtDesc(UUID propertyId, Pageable pageable);

	Page<Grievance> findAllByPropertyIdAndStatusInOrderByCreatedAtDesc(UUID propertyId,
			Collection<GrievanceStatus> statuses, Pageable pageable);

	List<Grievance> findAllByPropertyIdAndStatusInAndDueOnBeforeOrderByDueOnAsc(UUID propertyId,
			Collection<GrievanceStatus> statuses, java.time.LocalDate on);

	Optional<Grievance> findByIdAndRaisedByUserId(UUID id, UUID userId);

	Optional<Grievance> findByIdAndPropertyId(UUID id, UUID propertyId);
}
