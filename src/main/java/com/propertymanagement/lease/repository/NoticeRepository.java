package com.propertymanagement.lease.repository;

import com.propertymanagement.lease.domain.Notice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NoticeRepository extends JpaRepository<Notice, UUID> {

	List<Notice> findAllByLeaseIdOrderByCreatedAtDesc(UUID leaseId);

	Optional<Notice> findByIdAndLeaseId(UUID id, UUID leaseId);
}
