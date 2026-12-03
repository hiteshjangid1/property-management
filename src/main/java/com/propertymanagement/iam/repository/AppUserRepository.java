package com.propertymanagement.iam.repository;

import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

	Optional<AppUser> findByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCase(String email);

	long countByRoles_CodeAndStatus(String roleCode, UserStatus status);

	java.util.List<AppUser> findAllByRoles_CodeAndStatus(String roleCode, UserStatus status);
}
