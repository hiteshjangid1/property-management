package com.propertymanagement.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(name = "notification_setting")
@Getter
@Setter
@NoArgsConstructor
public class NotificationSetting {

	@Id
	@Enumerated(EnumType.STRING)
	@Column(length = 40)
	private NotificationEvent event;

	@Column(nullable = false)
	private boolean enabled;

	@Column(nullable = false, length = 100)
	private String channels;

	public static NotificationSetting defaults(NotificationEvent event) {
		NotificationSetting setting = new NotificationSetting();
		setting.setEvent(event);
		setting.setEnabled(true);
		setting.setChannelSet(event.defaultChannels());
		return setting;
	}

	public Set<NotificationChannel> channelSet() {
		if (channels == null || channels.isBlank()) {
			return EnumSet.noneOf(NotificationChannel.class);
		}
		return Arrays.stream(channels.split(","))
				.map(String::trim)
				.filter(value -> !value.isEmpty())
				.map(NotificationChannel::valueOf)
				.collect(Collectors.toCollection(() -> EnumSet.noneOf(NotificationChannel.class)));
	}

	public void setChannelSet(Set<NotificationChannel> set) {
		channels = set.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
	}
}
