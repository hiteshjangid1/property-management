package com.propertymanagement.audit.repository;

import com.propertymanagement.audit.domain.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID>, JpaSpecificationExecutor<AuditEvent> {

	Optional<AuditEvent> findTopByOrderByEventSeqDesc();

	List<AuditEvent> findAllByOrderByEventSeqAsc();
}
