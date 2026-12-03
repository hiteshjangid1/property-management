package com.propertymanagement.esign.web.dto;

import com.propertymanagement.esign.domain.ESignStatus;
import com.propertymanagement.esign.domain.EStampCertificate;
import com.propertymanagement.esign.domain.EStampStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ESignDtos {

	private ESignDtos() {
	}

	public record ESignRequest(UUID documentId, @NotEmpty List<@Email String> signerEmails) {
	}

	public record EStampRequest(
			@NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal stampDuty,
			@Size(max = 60) String state,
			@Size(max = 120) String article) {
	}

	public record ESignResponse(UUID id, UUID leaseId, UUID documentId, String provider,
			String envelopeId, ESignStatus status, String signers, String signingUrl,
			Instant requestedAt, Instant completedAt) {

		public static ESignResponse from(com.propertymanagement.esign.domain.ESignRequest request,
				String signingUrl) {
			return new ESignResponse(request.getId(), request.getLeaseId(), request.getDocumentId(),
					request.getProvider(), request.getEnvelopeId(), request.getStatus(),
					request.getSigners(), signingUrl, request.getRequestedAt(),
					request.getCompletedAt());
		}
	}

	public record EStampResponse(UUID id, UUID leaseId, String provider, String certificateNo,
			BigDecimal stampDuty, String state, String article, EStampStatus status,
			Instant issuedAt, Instant createdAt) {

		public static EStampResponse from(EStampCertificate certificate) {
			return new EStampResponse(certificate.getId(), certificate.getLeaseId(),
					certificate.getProvider(), certificate.getCertificateNo(),
					certificate.getStampDuty(), certificate.getState(), certificate.getArticle(),
					certificate.getStatus(), certificate.getIssuedAt(), certificate.getCreatedAt());
		}
	}
}
