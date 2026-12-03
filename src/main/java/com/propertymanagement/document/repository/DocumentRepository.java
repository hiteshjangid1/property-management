package com.propertymanagement.document.repository;

import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.domain.DocumentClassification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

	List<Document> findAllByOwnerTypeAndOwnerIdOrderByCreatedAtDesc(String ownerType, UUID ownerId);

	Optional<Document> findByIdAndOwnerTypeAndOwnerId(UUID id, String ownerType, UUID ownerId);

	Optional<Document> findTopByOwnerTypeAndOwnerIdAndClassificationOrderByVersionDesc(
			String ownerType, UUID ownerId, DocumentClassification classification);
}
