package com.propertymanagement.notification.repository;

import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.domain.NotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, NotificationEvent> {
}
