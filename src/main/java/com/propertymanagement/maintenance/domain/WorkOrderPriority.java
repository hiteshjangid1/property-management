package com.propertymanagement.maintenance.domain;

import java.time.Duration;

public enum WorkOrderPriority {
	EMERGENCY(Duration.ofHours(4)),
	HIGH(Duration.ofHours(24)),
	NORMAL(Duration.ofHours(72)),
	LOW(Duration.ofDays(7));

	private final Duration sla;

	WorkOrderPriority(Duration sla) {
		this.sla = sla;
	}

	public Duration sla() {
		return sla;
	}
}
