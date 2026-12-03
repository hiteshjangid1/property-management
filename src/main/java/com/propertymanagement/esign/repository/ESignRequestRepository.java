package com.propertymanagement.esign.repository;

import com.propertymanagement.esign.domain.ESignRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ESignRequestRepository extends JpaRepository<ESignRequest, UUID> {

	List<ESignRequest> findAllByLeaseIdOrderByRequestedAtDesc(UUID leaseId);
}
