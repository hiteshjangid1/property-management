package com.propertymanagement.consent.repository;

import com.propertymanagement.consent.domain.ConsentRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConsentRecordRepository extends JpaRepository<ConsentRecord, UUID> {

	List<ConsentRecord> findAllByUserIdOrderByGrantedAtDesc(UUID userId);

	Optional<ConsentRecord> findByIdAndUserId(UUID id, UUID userId);

	Optional<ConsentRecord> findFirstByUserIdAndPurposeAndWithdrawnAtIsNull(UUID userId,
			com.propertymanagement.consent.domain.ConsentPurpose purpose);
}
