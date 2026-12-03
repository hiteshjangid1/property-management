package com.propertymanagement.lease.domain;

public enum DepositStatus {
	HELD,
	/** Deductions are itemized and the refund amount is fixed; payout is pending. */
	DISPOSED,
	REFUNDED
}
