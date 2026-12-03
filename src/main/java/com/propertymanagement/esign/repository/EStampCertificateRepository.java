package com.propertymanagement.esign.repository;

import com.propertymanagement.esign.domain.EStampCertificate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EStampCertificateRepository extends JpaRepository<EStampCertificate, UUID> {

	List<EStampCertificate> findAllByLeaseIdOrderByCreatedAtDesc(UUID leaseId);
}
