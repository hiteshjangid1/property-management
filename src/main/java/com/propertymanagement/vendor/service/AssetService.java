package com.propertymanagement.vendor.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.domain.Asset;
import com.propertymanagement.vendor.repository.AssetRepository;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Physical assets (pumps, lifts, AC units) and their unit history. */
@Service
public class AssetService {

	private final AssetRepository assetRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public AssetService(AssetRepository assetRepository, PropertyService propertyService,
			AccessService accessService, AuditService auditService) {
		this.assetRepository = assetRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<Asset> list(UUID propertyId, UUID unitId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return unitId == null
				? assetRepository.findAllByPropertyIdOrderByNameAsc(propertyId)
				: assetRepository.findAllByUnitIdOrderByNameAsc(unitId);
	}

	@Transactional
	public Asset create(UUID propertyId, VendorDtos.AssetRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		Asset asset = new Asset();
		asset.setPropertyId(propertyId);
		apply(asset, request);
		assetRepository.save(asset);
		auditService.record("asset.created", "Asset", asset.getId(), null,
				Map.of("name", asset.getName(), "category", asset.getCategory()));
		return asset;
	}

	@Transactional
	public Asset update(UUID propertyId, UUID assetId, VendorDtos.AssetRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		Asset asset = assetRepository.findById(assetId)
				.filter(found -> found.getPropertyId().equals(propertyId))
				.orElseThrow(() -> ApiException.notFound("ASSET_NOT_FOUND", "Asset not found"));
		Map<String, Object> before = Map.of("name", asset.getName(), "category", asset.getCategory());
		apply(asset, request);
		assetRepository.save(asset);
		auditService.record("asset.updated", "Asset", asset.getId(), before,
				Map.of("name", asset.getName(), "category", asset.getCategory()));
		return asset;
	}

	@Transactional
	public void delete(UUID propertyId, UUID assetId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		Asset asset = assetRepository.findById(assetId)
				.filter(found -> found.getPropertyId().equals(propertyId))
				.orElseThrow(() -> ApiException.notFound("ASSET_NOT_FOUND", "Asset not found"));
		auditService.record("asset.deleted", "Asset", asset.getId(),
				Map.of("name", asset.getName()), null);
		assetRepository.delete(asset);
	}

	private void apply(Asset asset, VendorDtos.AssetRequest request) {
		asset.setName(request.name().trim());
		asset.setCategory(request.category().trim());
		asset.setUnitId(request.unitId());
		asset.setInstalledOn(request.installedOn());
		asset.setWarrantyUntil(request.warrantyUntil());
		asset.setNotes(request.notes());
	}
}
