package com.propertymanagement.portfolio.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.domain.OwnerEntityType;
import com.propertymanagement.portfolio.domain.OwnerStatus;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.portfolio.repository.OwnershipRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class OwnerService {

	private final OwnerRepository ownerRepository;
	private final OwnershipRepository ownershipRepository;
	private final AuditService auditService;

	public OwnerService(OwnerRepository ownerRepository, OwnershipRepository ownershipRepository,
			AuditService auditService) {
		this.ownerRepository = ownerRepository;
		this.ownershipRepository = ownershipRepository;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public Page<Owner> list(String search, Pageable pageable) {
		if (search == null || search.isBlank()) {
			return ownerRepository.findAll(pageable);
		}
		return ownerRepository.findAllByLegalNameContainingIgnoreCase(search.trim(), pageable);
	}

	@Transactional(readOnly = true)
	public Owner require(UUID id) {
		return ownerRepository.findById(id)
				.orElseThrow(() -> ApiException.notFound("OWNER_NOT_FOUND", "Owner not found"));
	}

	@Transactional
	public Owner create(OwnerCommand command) {
		validate(command);
		Owner owner = new Owner();
		owner.setId(UUID.randomUUID());
		apply(owner, command);
		ownerRepository.save(owner);
		auditService.record("owner.created", "Owner", owner.getId(), null, snapshot(owner));
		return owner;
	}

	@Transactional
	public Owner update(UUID id, OwnerCommand command) {
		Owner owner = require(id);
		validate(command);
		Map<String, Object> before = snapshot(owner);
		apply(owner, command);
		ownerRepository.save(owner);
		auditService.record("owner.updated", "Owner", owner.getId(), before, snapshot(owner));
		return owner;
	}

	@Transactional
	public void delete(UUID id) {
		Owner owner = require(id);
		if (ownershipRepository.existsByOwnerId(id)) {
			throw ApiException.conflict("OWNER_IN_USE",
					"Remove the owner's ownership shares before deleting the record");
		}
		auditService.record("owner.deleted", "Owner", owner.getId(), snapshot(owner), null);
		ownerRepository.delete(owner);
	}

	private void validate(OwnerCommand command) {
		if (command.entityType() == null) {
			throw ApiException.badRequest("OWNER_TYPE_REQUIRED", "Owner entity type is required");
		}
		if (command.legalName() == null || command.legalName().isBlank()) {
			throw ApiException.badRequest("OWNER_NAME_REQUIRED", "Owner legal name is required");
		}
		if (command.pan() != null && !command.pan().isBlank()) {
			String pan = command.pan().trim().toUpperCase(Locale.ROOT);
			if (!pan.matches("[A-Z]{5}[0-9]{4}[A-Z]")) {
				throw ApiException.badRequest("INVALID_PAN", "PAN must be in the format ABCDE1234F");
			}
		}
	}

	private void apply(Owner owner, OwnerCommand command) {
		owner.setEntityType(command.entityType());
		owner.setLegalName(command.legalName().trim());
		owner.setContactName(blankToNull(command.contactName()));
		owner.setEmail(blankToNull(command.email()));
		owner.setPhone(blankToNull(command.phone()));
		owner.setPanEnc(blankToNull(command.pan()) == null ? null : command.pan().trim().toUpperCase(Locale.ROOT));
		owner.setGstin(blankToNull(command.gstin()) == null ? null : command.gstin().trim().toUpperCase(Locale.ROOT));
		owner.setPayoutDetails(blankToNull(command.payoutDetails()));
		owner.setStatus(command.status() == null ? OwnerStatus.ACTIVE : command.status());
	}

	private String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private Map<String, Object> snapshot(Owner owner) {
		return AuditService.snapshot(
				"entityType", owner.getEntityType() == null ? null : owner.getEntityType().name(),
				"legalName", owner.getLegalName(),
				"status", owner.getStatus() == null ? null : owner.getStatus().name(),
				"panMasked", maskPan(owner.getPanEnc()),
				"gstin", owner.getGstin(),
				"email", owner.getEmail());
	}

	public static String maskPan(String pan) {
		if (pan == null || pan.isBlank()) {
			return null;
		}
		return pan.length() <= 5 ? "XXXXX" : "XXXXX" + pan.substring(5);
	}

	public record OwnerCommand(OwnerEntityType entityType, String legalName, String contactName, String email,
			String phone, String pan, String gstin, String payoutDetails, OwnerStatus status) {
	}
}
