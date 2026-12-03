package com.propertymanagement.owner.domain;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** One traceable line on an owner statement, linked back to the journal or source document. */
@Entity
@Table(name = "statement_line")
@Getter
@Setter
@NoArgsConstructor
public class StatementLine {

	@Id
	private UUID id;

	@Column(name = "statement_id", nullable = false)
	private UUID statementId;

	@Enumerated(EnumType.STRING)
	@Column(name = "line_type", nullable = false, length = 30)
	private StatementLineType lineType;

	@Column(length = 120)
	private String category;

	@Column(length = 500)
	private String description;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal amount;

	@Column(name = "source_type", length = 40)
	private String sourceType;

	@Column(name = "source_id")
	private UUID sourceId;

	@Column(name = "entry_id")
	private UUID entryId;

	@Column(name = "line_date", nullable = false)
	private LocalDate lineDate;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (amount == null) {
			amount = BigDecimal.ZERO;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
