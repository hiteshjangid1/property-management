package com.propertymanagement.grievance.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Grievance lifecycle. CLOSED and RESOLVED are terminal for the default SLA clock. */
public enum GrievanceStatus {
	OPEN,
	IN_PROGRESS,
	RESOLVED,
	CLOSED;

	private static final Map<GrievanceStatus, Set<GrievanceStatus>> EDGES = Map.of(
			OPEN, EnumSet.of(IN_PROGRESS, RESOLVED, CLOSED),
			IN_PROGRESS, EnumSet.of(RESOLVED, CLOSED),
			RESOLVED, EnumSet.of(CLOSED),
			CLOSED, EnumSet.noneOf(GrievanceStatus.class));

	public boolean canMoveTo(GrievanceStatus next) {
		return EDGES.get(this).contains(next);
	}

	public boolean isOpen() {
		return this == OPEN || this == IN_PROGRESS;
	}
}
