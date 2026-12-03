package com.propertymanagement.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

@ConfigurationProperties(prefix = "app.notifications")
public class NotificationProperties {

	/** DLT template id per event name; SMS is skipped for events without one. */
	private Map<String, String> dltTemplates = new HashMap<>();

	/** Days before the due date that the rent reminder goes out. */
	private int reminderDaysBefore = 3;

	public Map<String, String> getDltTemplates() {
		return dltTemplates;
	}

	public void setDltTemplates(Map<String, String> dltTemplates) {
		this.dltTemplates = dltTemplates;
	}

	public int getReminderDaysBefore() {
		return reminderDaysBefore;
	}

	public void setReminderDaysBefore(int reminderDaysBefore) {
		this.reminderDaysBefore = reminderDaysBefore;
	}
}
