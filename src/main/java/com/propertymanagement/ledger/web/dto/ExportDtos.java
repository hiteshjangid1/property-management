package com.propertymanagement.ledger.web.dto;

import com.propertymanagement.ledger.domain.ExportFormat;
import com.propertymanagement.ledger.domain.ExportJob;
import com.propertymanagement.ledger.domain.ExportJobStatus;
import com.propertymanagement.ledger.domain.ExportType;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class ExportDtos {

	private ExportDtos() {
	}

	public record Request(
			@NotNull ExportType type,
			@NotNull ExportFormat format,
			LocalDate from,
			LocalDate to,
			String financialYear) {
	}

	public record Response(UUID id, ExportType type, ExportFormat format, ExportJobStatus status,
			UUID propertyId, String fileName, Integer rowCount, String error, Instant createdAt,
			Instant startedAt, Instant finishedAt) {

		public static Response from(ExportJob job) {
			return new Response(job.getId(), job.getJobType(), job.getFileFormat(), job.getStatus(),
					job.getPropertyId(), job.getFileName(), job.getRowCount(), job.getError(),
					job.getCreatedAt(), job.getStartedAt(), job.getFinishedAt());
		}
	}

	public record Download(String fileName, String contentType, byte[] content) {
	}
}
