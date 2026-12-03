package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.JournalEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, UUID> {

	Page<JournalEntry> findAllByOrderByEntryDateDescCreatedAtDesc(Pageable pageable);

	Page<JournalEntry> findAllByPropertyIdOrderByEntryDateDescCreatedAtDesc(UUID propertyId, Pageable pageable);

	List<JournalEntry> findAllByEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(LocalDate from, LocalDate to);

	Page<JournalEntry> findAllByEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(
			LocalDate from, LocalDate to, Pageable pageable);

	List<JournalEntry> findAllByPropertyIdAndEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(
			UUID propertyId, LocalDate from, LocalDate to);

	Page<JournalEntry> findAllByPropertyIdAndEntryDateBetweenOrderByEntryDateAscCreatedAtAsc(
			UUID propertyId, LocalDate from, LocalDate to, Pageable pageable);

	Optional<JournalEntry> findBySourceTypeAndSourceId(String sourceType, UUID sourceId);
}
