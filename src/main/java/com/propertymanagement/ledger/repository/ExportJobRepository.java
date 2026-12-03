package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.ExportJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExportJobRepository extends JpaRepository<ExportJob, UUID> {

	Page<ExportJob> findAllByRequestedByOrderByCreatedAtDesc(UUID requestedBy, Pageable pageable);

	Page<ExportJob> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
