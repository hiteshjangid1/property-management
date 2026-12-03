package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.AccountingPeriod;
import com.propertymanagement.ledger.domain.AccountingPeriodStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountingPeriodRepository extends JpaRepository<AccountingPeriod, UUID> {

	List<AccountingPeriod> findAllByOrderByStartOnDesc();

	List<AccountingPeriod> findAllByStatusOrderByStartOnDesc(AccountingPeriodStatus status);

	Optional<AccountingPeriod> findFirstByStartOnLessThanEqualAndEndOnGreaterThanEqual(
			LocalDate onOrAfter, LocalDate onOrBefore);

	boolean existsByLabel(String label);
}
