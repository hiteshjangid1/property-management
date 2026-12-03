package com.propertymanagement.lease.repository;

import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.PartyRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeasePartyRepository extends JpaRepository<LeaseParty, UUID> {

	List<LeaseParty> findAllByLeaseIdOrderByCreatedAtAsc(UUID leaseId);

	Optional<LeaseParty> findByIdAndLeaseId(UUID id, UUID leaseId);

	List<LeaseParty> findAllByPersonId(UUID personId);

	List<LeaseParty> findAllByLeaseIdAndPartyRoleIn(UUID leaseId, Collection<PartyRole> roles);

	boolean existsByLeaseIdAndPartyRole(UUID leaseId, PartyRole partyRole);
}
