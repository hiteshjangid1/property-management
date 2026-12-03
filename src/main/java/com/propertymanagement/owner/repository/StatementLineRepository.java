package com.propertymanagement.owner.repository;

import com.propertymanagement.owner.domain.StatementLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StatementLineRepository extends JpaRepository<StatementLine, UUID> {

	List<StatementLine> findAllByStatementIdOrderByLineDateAscCreatedAtAsc(UUID statementId);

	List<StatementLine> findAllByStatementIdInOrderByLineDateAscCreatedAtAsc(Collection<UUID> statementIds);

	Optional<StatementLine> findByIdAndStatementId(UUID id, UUID statementId);
}
