package com.propertymanagement.vendor.repository;

import com.propertymanagement.vendor.domain.Asset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssetRepository extends JpaRepository<Asset, UUID> {

	List<Asset> findAllByPropertyIdOrderByNameAsc(UUID propertyId);

	List<Asset> findAllByUnitIdOrderByNameAsc(UUID unitId);
}
