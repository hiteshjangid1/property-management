package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.LedgerAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerAccountRepository extends JpaRepository<LedgerAccount, UUID> {

	Optional<LedgerAccount> findByCode(String code);

	boolean existsByCode(String code);

	List<LedgerAccount> findAllByOrderByCodeAsc();
}
