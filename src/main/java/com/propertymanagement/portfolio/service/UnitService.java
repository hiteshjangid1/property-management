package com.propertymanagement.portfolio.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.portfolio.domain.Building;
import com.propertymanagement.portfolio.domain.Furnishing;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.domain.UnitStatus;
import com.propertymanagement.portfolio.repository.BuildingRepository;
import com.propertymanagement.portfolio.repository.OwnershipRepository;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

@Service
public class UnitService {

	private final UnitRepository unitRepository;
	private final BuildingRepository buildingRepository;
	private final OwnershipRepository ownershipRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public UnitService(UnitRepository unitRepository, BuildingRepository buildingRepository,
			OwnershipRepository ownershipRepository, PropertyService propertyService,
			AccessService accessService, AuditService auditService) {
		this.unitRepository = unitRepository;
		this.buildingRepository = buildingRepository;
		this.ownershipRepository = ownershipRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public Page<Unit> list(UUID propertyId, UnitStatus status, Pageable pageable, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return status == null
				? unitRepository.findAllByPropertyId(propertyId, pageable)
				: unitRepository.findAllByPropertyIdAndStatus(propertyId, status, pageable);
	}

	@Transactional(readOnly = true)
	public Unit get(UUID propertyId, UUID unitId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return require(propertyId, unitId);
	}

	@Transactional
	public Unit create(UUID propertyId, UnitCommand command, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		validate(command, propertyId, null);

		Unit unit = new Unit();
		unit.setPropertyId(propertyId);
		apply(unit, command);
		if (unit.getStatus() == null) {
			unit.setStatus(UnitStatus.VACANT);
		}
		unitRepository.save(unit);
		auditService.record("unit.created", "Unit", unit.getId(), null, snapshot(unit));
		return unit;
	}

	@Transactional
	public Unit update(UUID propertyId, UUID unitId, UnitCommand command, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Unit unit = require(propertyId, unitId);
		validate(command, propertyId, unitId);

		Map<String, Object> before = snapshot(unit);
		apply(unit, command);
		unitRepository.save(unit);
		auditService.record("unit.updated", "Unit", unit.getId(), before, snapshot(unit));
		return unit;
	}

	@Transactional
	public Unit changeStatus(UUID propertyId, UUID unitId, UnitStatus status, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Unit unit = require(propertyId, unitId);
		if (unit.getStatus() == status) {
			return unit;
		}
		Map<String, Object> before = Map.of("status", unit.getStatus().name());
		unit.setStatus(status);
		unitRepository.save(unit);
		auditService.record("unit.status_changed", "Unit", unit.getId(), before,
				Map.of("status", status.name()));
		return unit;
	}

	@Transactional
	public void delete(UUID propertyId, UUID unitId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Unit unit = require(propertyId, unitId);
		if (ownershipRepository.existsByUnitId(unitId)) {
			throw ApiException.conflict("UNIT_IN_USE", "Remove the unit's ownership shares first");
		}
		auditService.record("unit.deleted", "Unit", unit.getId(), snapshot(unit), null);
		unitRepository.delete(unit);
	}

	@Transactional(readOnly = true)
	public Map<UnitStatus, Long> summary(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		Map<UnitStatus, Long> counts = new EnumMap<>(UnitStatus.class);
		for (UnitStatus status : UnitStatus.values()) {
			counts.put(status, unitRepository.countByPropertyIdAndStatus(propertyId, status));
		}
		return counts;
	}

	private Unit require(UUID propertyId, UUID unitId) {
		return unitRepository.findByIdAndPropertyId(unitId, propertyId)
				.orElseThrow(() -> ApiException.notFound("UNIT_NOT_FOUND", "Unit not found"));
	}

	private void validate(UnitCommand command, UUID propertyId, UUID unitId) {
		if (command.label() == null || command.label().isBlank()) {
			throw ApiException.badRequest("INVALID_UNIT_LABEL", "Unit label is required");
		}
		if (command.marketRent() == null || command.marketRent().signum() <= 0) {
			throw ApiException.badRequest("INVALID_MARKET_RENT", "Market rent must be positive");
		}
		if (command.beds() != null && command.beds() < 0) {
			throw ApiException.badRequest("INVALID_BEDS", "Beds cannot be negative");
		}
		if (command.baths() != null && command.baths().signum() < 0) {
			throw ApiException.badRequest("INVALID_BATHS", "Baths cannot be negative");
		}
		if (command.sqft() != null && command.sqft() <= 0) {
			throw ApiException.badRequest("INVALID_SQFT", "Square feet must be positive");
		}
		if (command.buildingId() != null) {
			Building building = buildingRepository.findById(command.buildingId())
					.orElseThrow(() -> ApiException.badRequest("INVALID_BUILDING", "Building does not exist"));
			if (!building.getPropertyId().equals(propertyId)) {
				throw ApiException.badRequest("INVALID_BUILDING", "Building belongs to another property");
			}
		}
		boolean duplicate = unitId == null
				? unitRepository.existsByPropertyIdAndLabelIgnoreCase(propertyId, command.label().trim())
				: unitRepository.existsByPropertyIdAndLabelIgnoreCaseAndIdNot(
						propertyId, command.label().trim(), unitId);
		if (duplicate) {
			throw ApiException.conflict("UNIT_EXISTS", "A unit with this label already exists");
		}
	}

	private void apply(Unit unit, UnitCommand command) {
		unit.setLabel(command.label().trim());
		unit.setBuildingId(command.buildingId());
		unit.setBeds(command.beds() == null ? 0 : command.beds());
		unit.setBaths(command.baths() == null ? BigDecimal.ZERO : command.baths());
		unit.setSqft(command.sqft());
		unit.setMarketRent(command.marketRent());
		if (command.status() != null) {
			unit.setStatus(command.status());
		}
		unit.setFurnishing(command.furnishing() == null ? Furnishing.UNFURNISHED : command.furnishing());
	}

	private Map<String, Object> snapshot(Unit unit) {
		return AuditService.snapshot(
				"label", unit.getLabel(),
				"buildingId", unit.getBuildingId(),
				"beds", unit.getBeds(),
				"baths", unit.getBaths(),
				"sqft", unit.getSqft(),
				"marketRent", unit.getMarketRent(),
				"status", unit.getStatus() == null ? null : unit.getStatus().name(),
				"furnishing", unit.getFurnishing() == null ? null : unit.getFurnishing().name());
	}

	public record UnitCommand(String label, UUID buildingId, Integer beds, BigDecimal baths, Integer sqft,
			BigDecimal marketRent, UnitStatus status, Furnishing furnishing) {
	}
}
