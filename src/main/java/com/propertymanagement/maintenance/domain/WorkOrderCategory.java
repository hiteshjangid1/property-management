package com.propertymanagement.maintenance.domain;

/** Categories with the priority triage starts from. Habitability issues are emergencies. */
public enum WorkOrderCategory {
	NO_WATER(WorkOrderPriority.EMERGENCY),
	ELECTRICAL_HAZARD(WorkOrderPriority.EMERGENCY),
	GAS_LEAK(WorkOrderPriority.EMERGENCY),
	LOCKOUT(WorkOrderPriority.EMERGENCY),
	PLUMBING(WorkOrderPriority.HIGH),
	ELECTRICAL(WorkOrderPriority.HIGH),
	APPLIANCE(WorkOrderPriority.NORMAL),
	PEST_CONTROL(WorkOrderPriority.NORMAL),
	CARPENTRY(WorkOrderPriority.NORMAL),
	PAINTING(WorkOrderPriority.LOW),
	OTHER(WorkOrderPriority.NORMAL);

	private final WorkOrderPriority defaultPriority;

	WorkOrderCategory(WorkOrderPriority defaultPriority) {
		this.defaultPriority = defaultPriority;
	}

	public WorkOrderPriority defaultPriority() {
		return defaultPriority;
	}
}
