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
import java.util.UUID;

/** Tracks an asynchronous CSV/XLSX export so the job console can show progress and results. */
@Entity
@Table(name = "export_job")
@Getter
@Setter
@NoArgsConstructor
public class ExportJob {

	@Id
	private UUID id;

	@Enumerated(EnumType.STRING)
	@Column(name = "job_type", nullable = false, length = 40)
	private ExportType jobType;

	@Enumerated(EnumType.STRING)
	@Column(name = "file_format", nullable = false, length = 10)
	private ExportFormat fileFormat;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ExportJobStatus status;

	@Column(name = "property_id")
	private UUID propertyId;

	@Column(name = "requested_by")
	private UUID requestedBy;

	@Column(name = "file_name", length = 255)
	private String fileName;

	@Column(name = "row_count")
	private Integer rowCount;

	@Column(length = 1000)
	private String error;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "started_at")
	private Instant startedAt;

	@Column(name = "finished_at")
	private Instant finishedAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = ExportJobStatus.PENDING;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
