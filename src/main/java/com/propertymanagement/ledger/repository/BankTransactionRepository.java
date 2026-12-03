package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.BankTransaction;
import com.propertymanagement.ledger.domain.BankTransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BankTransactionRepository extends JpaRepository<BankTransaction, UUID> {

	List<BankTransaction> findAllByPropertyIdOrderByValueDateDescCreatedAtDesc(UUID propertyId);

	List<BankTransaction> findAllByPropertyIdAndStatusOrderByValueDateDescCreatedAtDesc(
			UUID propertyId, BankTransactionStatus status);

	boolean existsByMatchedLineId(UUID matchedLineId);

	long countByPropertyIdAndStatus(UUID propertyId, BankTransactionStatus status);
}
