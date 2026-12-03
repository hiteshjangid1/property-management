package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.LedgerPosting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface LedgerPostingRepository extends JpaRepository<LedgerPosting, UUID> {

	boolean existsByPostingKey(String postingKey);

	Optional<LedgerPosting> findByPostingKey(String postingKey);
}
