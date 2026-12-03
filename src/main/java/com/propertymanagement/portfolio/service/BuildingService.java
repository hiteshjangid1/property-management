package com.propertymanagement.portfolio.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.portfolio.domain.Building;
import com.propertymanagement.portfolio.repository.BuildingRepository;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BuildingService {

	private final BuildingRepository buildingRepository;
	private final UnitRepository unitRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public BuildingService(BuildingRepository buildingRepository, UnitRepository unitRepository,
			PropertyService propertyService, AccessService accessService, AuditService auditService) {
		this.buildingRepository = buildingRepository;
		this.unitRepository = unitRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<Building> list(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return buildingRepository.findAllByPropertyIdOrderByNameAsc(propertyId);
	}

	@Transactional
	public Building create(UUID propertyId, BuildingCommand command, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		validate(command, propertyId, null);

		Building building = new Building(propertyId, command.name().trim());
		building.setFloors(command.floors());
		building.setYearBuilt(command.yearBuilt());
		buildingRepository.save(building);
		auditService.record("building.created", "Building", building.getId(), null, snapshot(building));
		return building;
	}

	@Transactional
	public Building update(UUID propertyId, UUID buildingId, BuildingCommand command, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Building building = require(propertyId, buildingId);
		validate(command, propertyId, buildingId);

		Map<String, Object> before = snapshot(building);
		building.setName(command.name().trim());
		building.setFloors(command.floors());
		building.setYearBuilt(command.yearBuilt());
		buildingRepository.save(building);
		auditService.record("building.updated", "Building", building.getId(), before, snapshot(building));
		return building;
	}

	@Transactional
	public void delete(UUID propertyId, UUID buildingId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		Building building = require(propertyId, buildingId);
		if (unitRepository.existsByBuildingId(buildingId)) {
			throw ApiException.conflict("BUILDING_IN_USE", "Remove or move the building's units first");
		}
		auditService.record("building.deleted", "Building", building.getId(), snapshot(building), null);
		buildingRepository.delete(building);
	}

	private Building require(UUID propertyId, UUID buildingId) {
		return buildingRepository.findByIdAndPropertyId(buildingId, propertyId)
				.orElseThrow(() -> ApiException.notFound("BUILDING_NOT_FOUND", "Building not found"));
	}

	private void validate(BuildingCommand command, UUID propertyId, UUID buildingId) {
		if (command.floors() != null && command.floors() < 0) {
			throw ApiException.badRequest("INVALID_FLOORS", "Floors cannot be negative");
		}
		if (command.yearBuilt() != null && (command.yearBuilt() < 1800 || command.yearBuilt() > 2200)) {
			throw ApiException.badRequest("INVALID_YEAR_BUILT", "Year built is out of range");
		}
		boolean duplicate = buildingId == null
				? buildingRepository.existsByPropertyIdAndNameIgnoreCase(propertyId, command.name().trim())
				: buildingRepository.existsByPropertyIdAndNameIgnoreCaseAndIdNot(
						propertyId, command.name().trim(), buildingId);
		if (duplicate) {
			throw ApiException.conflict("BUILDING_EXISTS", "A building with this name already exists");
		}
	}

	private Map<String, Object> snapshot(Building building) {
		return AuditService.snapshot(
				"name", building.getName(),
				"floors", building.getFloors(),
				"yearBuilt", building.getYearBuilt());
	}

	public record BuildingCommand(String name, Integer floors, Integer yearBuilt) {
	}
}
