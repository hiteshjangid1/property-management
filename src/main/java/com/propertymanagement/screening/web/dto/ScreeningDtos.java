package com.propertymanagement.screening.web.dto;

import com.propertymanagement.screening.domain.ScreeningReport;
import com.propertymanagement.screening.domain.ScreeningStatus;

import java.time.Instant;
import java.util.UUID;

public final class ScreeningDtos {

	private ScreeningDtos() {
	}

	public record ScreenRequest(UUID personId, UUID consentRecordId) {
	}

	public record ReportResponse(UUID id, UUID leaseId, UUID personId, String provider,
			ScreeningStatus status, Integer score, String recommendation, String summary,
			UUID consentRecordId, Instant createdAt) {

		public static ReportResponse from(ScreeningReport report) {
			return new ReportResponse(report.getId(), report.getLeaseId(), report.getPersonId(),
					report.getProvider(), report.getStatus(), report.getScore(),
					report.getRecommendation(), report.getSummary(), report.getConsentRecordId(),
					report.getCreatedAt());
		}
	}
}
