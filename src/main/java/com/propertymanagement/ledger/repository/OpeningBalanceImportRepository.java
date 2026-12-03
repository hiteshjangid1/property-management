package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.OpeningBalanceImport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OpeningBalanceImportRepository extends JpaRepository<OpeningBalanceImport, UUID> {

	List<OpeningBalanceImport> findAllByPropertyIdOrderByCreatedAtDesc(UUID propertyId);

	List<OpeningBalanceImport> findAllByOrderByCreatedAtDesc();
}
