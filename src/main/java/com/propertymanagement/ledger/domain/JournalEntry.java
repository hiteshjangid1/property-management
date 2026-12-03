package com.propertymanagement.ledger.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A balanced journal entry. Lines are stored in {@link JournalLine}. */
@Entity
@Table(name = "journal_entry")
@Getter
@Setter
@NoArgsConstructor
public class JournalEntry {

	@Id
	private UUID id;

	@Column(name = "entry_no", nullable = false, length = 40)
	private String entryNo;

	@Column(name = "entry_date", nullable = false)
	private LocalDate entryDate;

	@Column(length = 500)
	private String memo;

	@Column(name = "source_type", nullable = false, length = 40)
	private String sourceType;

	@Column(name = "source_id")
	private UUID sourceId;

	@Column(name = "property_id")
	private UUID propertyId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private JournalStatus status;

	@Column(name = "posted_by")
	private UUID postedBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = JournalStatus.POSTED;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
