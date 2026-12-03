package com.propertymanagement.esign.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.repository.DocumentRepository;
import com.propertymanagement.esign.domain.ESignRequest;
import com.propertymanagement.esign.domain.EStampCertificate;
import com.propertymanagement.esign.repository.ESignRequestRepository;
import com.propertymanagement.esign.repository.EStampCertificateRepository;
import com.propertymanagement.esign.web.dto.ESignDtos;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** E-sign and e-stamp orchestration around the provider ports. */
@Service
public class ESignService {

	private final ESignProvider eSignProvider;
	private final EStampProvider eStampProvider;
	private final ESignRequestRepository eSignRepository;
	private final EStampCertificateRepository eStampRepository;
	private final LeaseRepository leaseRepository;
	private final DocumentRepository documentRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public ESignService(ESignProvider eSignProvider, EStampProvider eStampProvider,
			ESignRequestRepository eSignRepository, EStampCertificateRepository eStampRepository,
			LeaseRepository leaseRepository, DocumentRepository documentRepository,
			PropertyService propertyService, AccessService accessService, AuditService auditService) {
		this.eSignProvider = eSignProvider;
		this.eStampProvider = eStampProvider;
		this.eSignRepository = eSignRepository;
		this.eStampRepository = eStampRepository;
		this.leaseRepository = leaseRepository;
		this.documentRepository = documentRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional
	public ESignDtos.ESignResponse request(UUID propertyId, UUID leaseId, ESignDtos.ESignRequest request,
			UserPrincipal principal) {
		requireLease(propertyId, leaseId, principal);
		if (request.documentId() != null) {
			Document document = documentRepository.findById(request.documentId())
					.filter(found -> Document.OWNER_LEASE.equals(found.getOwnerType())
							&& leaseId.equals(found.getOwnerId()))
					.orElseThrow(() -> ApiException.notFound("DOCUMENT_NOT_FOUND", "Lease document not found"));
			if (request.signerEmails() == null || request.signerEmails().isEmpty()) {
				throw ApiException.badRequest("SIGNERS_REQUIRED", "Add at least one signer email");
			}
			var envelope = eSignProvider.create(new ESignProvider.CreateRequest(leaseId,
					document.getFileName(), request.signerEmails()));
			ESignRequest entity = new ESignRequest();
			entity.setLeaseId(leaseId);
			entity.setDocumentId(request.documentId());
			entity.setProvider(eSignProvider.name());
			entity.setEnvelopeId(envelope.envelopeId());
			entity.setStatus("COMPLETED".equalsIgnoreCase(envelope.status())
					? com.propertymanagement.esign.domain.ESignStatus.COMPLETED
					: com.propertymanagement.esign.domain.ESignStatus.REQUESTED);
			entity.setSigners(String.join(",", request.signerEmails()));
			entity.setRequestedBy(principal.id());
			if (entity.getStatus() == com.propertymanagement.esign.domain.ESignStatus.COMPLETED) {
				entity.setCompletedAt(Instant.now());
			}
			eSignRepository.save(entity);
			auditService.record("esign.requested", "ESignRequest", entity.getId(), null,
					Map.of("leaseId", leaseId.toString(), "documentId", request.documentId().toString(),
							"envelopeId", envelope.envelopeId() == null ? "" : envelope.envelopeId()));
			return ESignDtos.ESignResponse.from(entity, envelope.signingUrl());
		}
		throw ApiException.badRequest("DOCUMENT_REQUIRED", "Choose the document to e-sign");
	}

	@Transactional(readOnly = true)
	public List<ESignDtos.ESignResponse> list(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		requireLease(propertyId, leaseId, principal);
		return eSignRepository.findAllByLeaseIdOrderByRequestedAtDesc(leaseId).stream()
				.map(request -> ESignDtos.ESignResponse.from(request, null))
				.toList();
	}

	@Transactional
	public ESignDtos.ESignResponse complete(UUID propertyId, UUID leaseId, UUID requestId,
			UserPrincipal principal) {
		requireLease(propertyId, leaseId, principal);
		ESignRequest request = eSignRepository.findById(requestId)
				.filter(found -> found.getLeaseId().equals(leaseId))
				.orElseThrow(() -> ApiException.notFound("ESIGN_NOT_FOUND", "E-sign request not found"));
		if (request.getStatus() == com.propertymanagement.esign.domain.ESignStatus.COMPLETED) {
			return ESignDtos.ESignResponse.from(request, null);
		}
		request.setStatus(com.propertymanagement.esign.domain.ESignStatus.COMPLETED);
		request.setCompletedAt(Instant.now());
		eSignRepository.save(request);
		auditService.record("esign.completed", "ESignRequest", request.getId(), null,
				Map.of("leaseId", leaseId.toString(), "envelopeId",
						request.getEnvelopeId() == null ? "" : request.getEnvelopeId()));
		return ESignDtos.ESignResponse.from(request, null);
	}

	@Transactional
	public ESignDtos.EStampResponse issueStamp(UUID propertyId, UUID leaseId,
			ESignDtos.EStampRequest request, UserPrincipal principal) {
		requireLease(propertyId, leaseId, principal);
		var certificate = eStampProvider.issue(new EStampProvider.IssueRequest(leaseId,
				request.stampDuty(), request.state(), request.article(), null, null));
		EStampCertificate entity = new EStampCertificate();
		entity.setLeaseId(leaseId);
		entity.setProvider(eStampProvider.name());
		entity.setCertificateNo(certificate.certificateNo());
		entity.setStampDuty(request.stampDuty());
		entity.setState(request.state());
		entity.setArticle(request.article());
		entity.setStatus("ISSUED".equalsIgnoreCase(certificate.status())
				? com.propertymanagement.esign.domain.EStampStatus.ISSUED
				: com.propertymanagement.esign.domain.EStampStatus.FAILED);
		if (entity.getStatus() == com.propertymanagement.esign.domain.EStampStatus.ISSUED) {
			entity.setIssuedAt(Instant.now());
		}
		eStampRepository.save(entity);
		auditService.record("estamp.issued", "EStampCertificate", entity.getId(), null,
				Map.of("leaseId", leaseId.toString(), "stampDuty", request.stampDuty(),
						"certificateNo", certificate.certificateNo() == null ? "" : certificate.certificateNo()));
		return ESignDtos.EStampResponse.from(entity);
	}

	@Transactional(readOnly = true)
	public List<ESignDtos.EStampResponse> listStamps(UUID propertyId, UUID leaseId,
			UserPrincipal principal) {
		requireLease(propertyId, leaseId, principal);
		return eStampRepository.findAllByLeaseIdOrderByCreatedAtDesc(leaseId).stream()
				.map(ESignDtos.EStampResponse::from)
				.toList();
	}

	private void requireLease(UUID propertyId, UUID leaseId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		leaseRepository.findByIdAndPropertyId(leaseId, propertyId)
				.orElseThrow(() -> ApiException.notFound("LEASE_NOT_FOUND", "Lease not found"));
	}
}
