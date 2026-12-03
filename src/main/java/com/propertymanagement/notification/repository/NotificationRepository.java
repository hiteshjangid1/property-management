package com.propertymanagement.notification.repository;

import com.propertymanagement.notification.domain.Notification;
import com.propertymanagement.notification.domain.NotificationChannel;
import com.propertymanagement.notification.domain.NotificationEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

	Page<Notification> findAllByRecipientUserIdAndChannel(UUID userId, NotificationChannel channel, Pageable pageable);

	long countByRecipientUserIdAndChannelAndReadAtIsNull(UUID userId, NotificationChannel channel);

	Optional<Notification> findByIdAndRecipientUserId(UUID id, UUID userId);

	Page<Notification> findAllByEvent(NotificationEvent event, Pageable pageable);

	boolean existsByDedupeKey(String dedupeKey);

	List<Notification> findAllByRelatedTypeAndRelatedId(String relatedType, UUID relatedId);
}
