package com.propertymanagement.maintenance.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum WorkOrderStatus {
	NEW,
	TRIAGED,
	ASSIGNED,
	SCHEDULED,
	IN_PROGRESS,
	ON_HOLD,
	COMPLETED,
	CLOSED,
	CANCELLED;

	private static final Map<WorkOrderStatus, Set<WorkOrderStatus>> EDGES = Map.of(
			NEW, EnumSet.of(TRIAGED, CANCELLED),
			TRIAGED, EnumSet.of(ASSIGNED, CANCELLED),
			ASSIGNED, EnumSet.of(ASSIGNED, SCHEDULED, CANCELLED),
			SCHEDULED, EnumSet.of(SCHEDULED, IN_PROGRESS, CANCELLED),
			IN_PROGRESS, EnumSet.of(ON_HOLD, COMPLETED),
			ON_HOLD, EnumSet.of(IN_PROGRESS, CANCELLED),
			COMPLETED, EnumSet.of(CLOSED),
			CLOSED, EnumSet.noneOf(WorkOrderStatus.class),
			CANCELLED, EnumSet.noneOf(WorkOrderStatus.class));

	public boolean canMoveTo(WorkOrderStatus next) {
		return EDGES.get(this).contains(next);
	}

	public boolean isOpen() {
		return this != COMPLETED && this != CLOSED && this != CANCELLED;
	}
}
