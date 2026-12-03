package com.propertymanagement.portfolio.repository;

import com.propertymanagement.portfolio.domain.Property;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PropertyRepository extends JpaRepository<Property, UUID> {

	Page<Property> findAllByIdIn(Collection<UUID> ids, Pageable pageable);

	List<Property> findAllByIdIn(Collection<UUID> ids);
}
