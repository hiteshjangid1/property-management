package com.propertymanagement.notification.web;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.notification.domain.Notification;
import com.propertymanagement.notification.domain.NotificationChannel;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.domain.NotificationSetting;
import com.propertymanagement.notification.domain.NotificationStatus;
import com.propertymanagement.notification.service.NotificationService;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class NotificationController {

	private final NotificationService notificationService;
	private final AuditService auditService;

	public NotificationController(NotificationService notificationService, AuditService auditService) {
		this.notificationService = notificationService;
		this.auditService = auditService;
	}

	public record NotificationResponse(UUID id, NotificationEvent event, NotificationChannel channel,
			String subject, String body, NotificationStatus status, String error, String relatedType,
			UUID relatedId, Instant readAt, Instant createdAt) {

		static NotificationResponse from(Notification n) {
			return new NotificationResponse(n.getId(), n.getEvent(), n.getChannel(), n.getSubject(), n.getBody(),
					n.getStatus(), n.getError(), n.getRelatedType(), n.getRelatedId(), n.getReadAt(), n.getCreatedAt());
		}
	}

	public record InboxResponse(long unread, PageResponse<NotificationResponse> page) {
	}

	public record SettingResponse(NotificationEvent event, boolean enabled, Set<NotificationChannel> channels) {

		static SettingResponse from(NotificationSetting setting) {
			return new SettingResponse(setting.getEvent(), setting.isEnabled(), setting.channelSet());
		}
	}

	public record SettingRequest(@NotNull Boolean enabled, Set<NotificationChannel> channels) {
	}

	@GetMapping("/me/notifications")
	public InboxResponse inbox(@AuthenticationPrincipal UserPrincipal principal,
			@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
		return new InboxResponse(notificationService.unread(principal.id()),
				PageResponse.from(notificationService.inbox(principal.id(), pageable), NotificationResponse::from));
	}

	@PostMapping("/me/notifications/{id}/read")
	public NotificationResponse markRead(@PathVariable UUID id, @AuthenticationPrincipal UserPrincipal principal) {
		return NotificationResponse.from(notificationService.markRead(principal.id(), id));
	}

	@GetMapping("/notifications")
	@PreAuthorize("hasAuthority('audit:read')")
	public PageResponse<NotificationResponse> log(@RequestParam(required = false) NotificationEvent event,
			@PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
		return PageResponse.from(notificationService.log(event, pageable), NotificationResponse::from);
	}

	@GetMapping("/notification-settings")
	@PreAuthorize("hasAuthority('company:read')")
	public List<SettingResponse> settings() {
		return notificationService.settings().stream().map(SettingResponse::from).toList();
	}

	@PutMapping("/notification-settings/{event}")
	@PreAuthorize("hasAuthority('company:write')")
	public SettingResponse update(@PathVariable NotificationEvent event,
			@jakarta.validation.Valid @RequestBody SettingRequest request) {
		NotificationSetting before = notificationService.setting(event);
		Map<String, Object> beforeState = Map.of("enabled", before.isEnabled(), "channels", before.getChannels());
		NotificationSetting setting = notificationService.updateSetting(event, request.enabled(), request.channels());
		auditService.record("notification_setting.updated", "NotificationSetting", null, beforeState,
				Map.of("event", event.name(), "enabled", setting.isEnabled(), "channels", setting.getChannels()));
		return SettingResponse.from(setting);
	}
}
