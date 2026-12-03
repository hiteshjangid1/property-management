package com.propertymanagement.company.repository;

import com.propertymanagement.company.domain.Company;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CompanyRepository extends JpaRepository<Company, UUID> {

	Optional<Company> findFirstByOrderByCreatedAtAsc();
}
