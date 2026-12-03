package com.propertymanagement.screening.repository;

import com.propertymanagement.screening.domain.ScreeningReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScreeningReportRepository extends JpaRepository<ScreeningReport, UUID> {

	List<ScreeningReport> findAllByLeaseIdOrderByCreatedAtDesc(UUID leaseId);
}
