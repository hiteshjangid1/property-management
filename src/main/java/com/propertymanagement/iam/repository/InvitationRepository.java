package com.propertymanagement.iam.repository;

import com.propertymanagement.iam.domain.Invitation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

	Optional<Invitation> findByTokenHash(String tokenHash);

	Optional<Invitation> findFirstByUserIdAndAcceptedAtIsNullOrderByCreatedAtDesc(UUID userId);
}
