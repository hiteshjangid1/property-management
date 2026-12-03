package com.propertymanagement.ledger.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Idempotency marker for event-driven postings. The unique key guarantees that replaying a
 * domain event never posts the same journal twice.
 */
@Entity
@Table(name = "ledger_posting")
@Getter
@Setter
@NoArgsConstructor
public class LedgerPosting {

	@Id
	private UUID id;

	@Column(name = "posting_key", nullable = false, length = 150)
	private String postingKey;

	@Column(name = "entry_id")
	private UUID entryId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public LedgerPosting(String postingKey, UUID entryId) {
		this.postingKey = postingKey;
		this.entryId = entryId;
	}

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
