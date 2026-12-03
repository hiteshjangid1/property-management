package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.JournalLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface JournalLineRepository extends JpaRepository<JournalLine, UUID> {

	List<JournalLine> findAllByEntryIdOrderByCreatedAtAsc(UUID entryId);

	List<JournalLine> findAllByEntryIdInOrderByCreatedAtAsc(Collection<UUID> entryIds);

	List<JournalLine> findAllByAccountIdAndEntryIdIn(UUID accountId, Collection<UUID> entryIds);

	List<JournalLine> findAllByLeaseId(UUID leaseId);

	boolean existsByEntryIdAndAccountId(UUID entryId, UUID accountId);
}
