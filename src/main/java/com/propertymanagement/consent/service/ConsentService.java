package com.propertymanagement.consent.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.consent.domain.ConsentChannel;
import com.propertymanagement.consent.domain.ConsentPurpose;
import com.propertymanagement.consent.domain.ConsentRecord;
import com.propertymanagement.consent.repository.ConsentRecordRepository;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ConsentService {

	private final ConsentRecordRepository repository;
	private final AuditService auditService;

	public ConsentService(ConsentRecordRepository repository, AuditService auditService) {
		this.repository = repository;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<ConsentRecord> list(UserPrincipal principal) {
		return repository.findAllByUserIdOrderByGrantedAtDesc(principal.id());
	}

	@Transactional
	public ConsentRecord grant(ConsentPurpose purpose, String noticeVersion, ConsentChannel channel,
			UserPrincipal principal) {
		if (purpose == null) {
			throw ApiException.badRequest("CONSENT_PURPOSE_REQUIRED", "Choose a consent purpose");
		}
		if (noticeVersion == null || noticeVersion.isBlank()) {
			throw ApiException.badRequest("CONSENT_NOTICE_REQUIRED", "The privacy notice version is required");
		}
		if (channel == null) {
			throw ApiException.badRequest("CONSENT_CHANNEL_REQUIRED", "Choose how consent was collected");
		}
		repository.findFirstByUserIdAndPurposeAndWithdrawnAtIsNull(principal.id(), purpose)
				.ifPresent(existing -> {
					throw ApiException.conflict("CONSENT_ALREADY_GRANTED",
							"Consent for this purpose is already active");
				});

		ConsentRecord record = new ConsentRecord();
		record.setUserId(principal.id());
		record.setPurpose(purpose);
		record.setNoticeVersion(noticeVersion.trim());
		record.setChannel(channel);
		record.setGrantedAt(Instant.now());
		repository.save(record);
		auditService.record("consent.granted", "ConsentRecord", record.getId(), null,
				snapshot(record));
		return record;
	}

	@Transactional
	public ConsentRecord withdraw(UUID id, UserPrincipal principal) {
		ConsentRecord record = repository.findByIdAndUserId(id, principal.id())
				.orElseThrow(() -> ApiException.notFound("CONSENT_NOT_FOUND", "Consent record not found"));
		if (!record.isActive()) {
			return record;
		}
		Map<String, Object> before = snapshot(record);
		record.setWithdrawnAt(Instant.now());
		repository.save(record);
		auditService.record("consent.withdrawn", "ConsentRecord", record.getId(), before,
				snapshot(record));
		return record;
	}

	private Map<String, Object> snapshot(ConsentRecord record) {
		return AuditService.snapshot(
				"userId", record.getUserId(),
				"purpose", record.getPurpose().name(),
				"noticeVersion", record.getNoticeVersion(),
				"channel", record.getChannel().name(),
				"withdrawnAt", record.getWithdrawnAt());
	}
}
