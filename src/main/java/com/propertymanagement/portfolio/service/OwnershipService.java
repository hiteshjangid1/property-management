package com.propertymanagement.portfolio.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.domain.OwnerStatus;
import com.propertymanagement.portfolio.domain.Ownership;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.portfolio.repository.OwnershipRepository;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class OwnershipService {

	private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
	private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

	private final OwnershipRepository ownershipRepository;
	private final OwnerRepository ownerRepository;
	private final UnitRepository unitRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public OwnershipService(OwnershipRepository ownershipRepository, OwnerRepository ownerRepository,
			UnitRepository unitRepository, PropertyService propertyService, AccessService accessService,
			AuditService auditService) {
		this.ownershipRepository = ownershipRepository;
		this.ownerRepository = ownerRepository;
		this.unitRepository = unitRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<OwnershipView> list(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		List<Ownership> ownerships = ownershipRepository.findAllByPropertyIdOrderByEffectiveFromAsc(propertyId);
		Map<UUID, String> names = new LinkedHashMap<>();
		for (Owner owner : ownerRepository.findAllById(
				ownerships.stream().map(Ownership::getOwnerId).distinct().toList())) {
			names.put(owner.getId(), owner.getLegalName());
		}
		return ownerships.stream()
				.map(ownership -> new OwnershipView(ownership, names.get(ownership.getOwnerId())))
				.toList();
	}

	@Transactional(readOnly = true)
	public OwnershipSummary summary(UUID propertyId, LocalDate onDate, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate date = onDate == null ? LocalDate.now() : onDate;
		List<Ownership> active = ownershipRepository.findAllByPropertyIdOrderByEffectiveFromAsc(propertyId)
				.stream()
				.filter(ownership -> ownership.getUnitId() == null)
				.filter(ownership -> ownership.isActiveOn(date))
				.toList();
		BigDecimal total = active.stream()
				.map(Ownership::getSharePct)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		boolean balanced = total.subtract(ONE_HUNDRED).abs().compareTo(TOLERANCE) <= 0;
		return new OwnershipSummary(date, total, balanced, active.size());
	}

	@Transactional(readOnly = true)
	public OwnershipView view(Ownership ownership) {
		String ownerName = ownerRepository.findById(ownership.getOwnerId())
				.map(Owner::getLegalName)
				.orElse(null);
		return new OwnershipView(ownership, ownerName);
	}

	@Transactional
	public Ownership create(UUID propertyId, OwnershipCommand command, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		validate(propertyId, command, null);

		Ownership ownership = new Ownership();
		ownership.setId(UUID.randomUUID());
		ownership.setPropertyId(propertyId);
		apply(ownership, command);
		ownershipRepository.save(ownership);
		auditService.record("ownership.created", "Ownership", ownership.getId(), null, snapshot(ownership));
		return ownership;
	}

	@Transactional
	public Ownership update(UUID propertyId, UUID ownershipId, OwnershipCommand command, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Ownership ownership = require(propertyId, ownershipId);
		validate(propertyId, command, ownershipId);

		Map<String, Object> before = snapshot(ownership);
		apply(ownership, command);
		ownershipRepository.save(ownership);
		auditService.record("ownership.updated", "Ownership", ownership.getId(), before, snapshot(ownership));
		return ownership;
	}

	@Transactional
	public void delete(UUID propertyId, UUID ownershipId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Ownership ownership = require(propertyId, ownershipId);
		auditService.record("ownership.deleted", "Ownership", ownership.getId(), snapshot(ownership), null);
		ownershipRepository.delete(ownership);
	}

	private Ownership require(UUID propertyId, UUID ownershipId) {
		Ownership ownership = ownershipRepository.findById(ownershipId)
				.orElseThrow(() -> ApiException.notFound("OWNERSHIP_NOT_FOUND", "Ownership share not found"));
		if (!ownership.getPropertyId().equals(propertyId)) {
			throw ApiException.notFound("OWNERSHIP_NOT_FOUND", "Ownership share not found");
		}
		return ownership;
	}

	private void validate(UUID propertyId, OwnershipCommand command, UUID excludeId) {
		if (command.ownerId() == null) {
			throw ApiException.badRequest("OWNER_REQUIRED", "An owner is required");
		}
		if (command.sharePct() == null || command.sharePct().signum() <= 0
				|| command.sharePct().compareTo(ONE_HUNDRED) > 0) {
			throw ApiException.badRequest("INVALID_SHARE", "Share must be greater than 0 and at most 100");
		}
		if (command.effectiveFrom() == null) {
			throw ApiException.badRequest("EFFECTIVE_FROM_REQUIRED", "Effective-from date is required");
		}
		if (command.effectiveTo() != null && command.effectiveTo().isBefore(command.effectiveFrom())) {
			throw ApiException.badRequest("INVALID_EFFECTIVE_RANGE",
					"Effective-to date cannot be before effective-from");
		}

		Owner owner = ownerRepository.findById(command.ownerId())
				.orElseThrow(() -> ApiException.badRequest("INVALID_OWNER", "Owner does not exist"));
		if (owner.getStatus() == OwnerStatus.INACTIVE) {
			throw ApiException.badRequest("OWNER_INACTIVE", "Cannot assign an inactive owner");
		}
		if (command.unitId() != null) {
			Unit unit = unitRepository.findById(command.unitId())
					.orElseThrow(() -> ApiException.badRequest("INVALID_UNIT", "Unit does not exist"));
			if (!unit.getPropertyId().equals(propertyId)) {
				throw ApiException.badRequest("INVALID_UNIT", "Unit belongs to another property");
			}
		}

		List<Ownership> scopeMates = ownershipRepository
				.findAllByPropertyIdOrderByEffectiveFromAsc(propertyId).stream()
				.filter(existing -> excludeId == null || !existing.getId().equals(excludeId))
				.filter(existing -> Objects.equals(existing.getUnitId(), command.unitId()))
				.toList();

		for (Ownership existing : scopeMates) {
			if (existing.getOwnerId().equals(command.ownerId())
					&& existing.overlaps(command.effectiveFrom(), command.effectiveTo())) {
				throw ApiException.conflict("OWNERSHIP_OVERLAP",
						"This owner already has a share covering part of that period");
			}
		}

		Set<LocalDate> boundaries = new LinkedHashSet<>();
		boundaries.add(command.effectiveFrom());
		for (Ownership existing : scopeMates) {
			if (existing.overlaps(command.effectiveFrom(), command.effectiveTo())
					&& !existing.getEffectiveFrom().isBefore(command.effectiveFrom())) {
				boundaries.add(existing.getEffectiveFrom());
			}
		}
		for (LocalDate date : boundaries) {
			BigDecimal total = command.sharePct();
			for (Ownership existing : scopeMates) {
				if (existing.isActiveOn(date)) {
					total = total.add(existing.getSharePct());
				}
			}
			if (total.compareTo(ONE_HUNDRED.add(TOLERANCE)) > 0) {
				throw ApiException.conflict("OWNERSHIP_EXCEEDS_100",
						"Ownership shares for a property cannot exceed 100%");
			}
		}
	}

	private void apply(Ownership ownership, OwnershipCommand command) {
		ownership.setOwnerId(command.ownerId());
		ownership.setUnitId(command.unitId());
		ownership.setSharePct(command.sharePct());
		ownership.setEffectiveFrom(command.effectiveFrom());
		ownership.setEffectiveTo(command.effectiveTo());
	}

	private Map<String, Object> snapshot(Ownership ownership) {
		return AuditService.snapshot(
				"ownerId", ownership.getOwnerId(),
				"unitId", ownership.getUnitId(),
				"sharePct", ownership.getSharePct(),
				"effectiveFrom", ownership.getEffectiveFrom(),
				"effectiveTo", ownership.getEffectiveTo());
	}

	public record OwnershipCommand(UUID ownerId, UUID unitId, BigDecimal sharePct, LocalDate effectiveFrom,
			LocalDate effectiveTo) {
	}

	public record OwnershipView(Ownership ownership, String ownerName) {
	}

	public record OwnershipSummary(LocalDate onDate, BigDecimal totalSharePct, boolean balanced, int shares) {
	}
}
