package com.propertymanagement.billing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {

	private Money() {
	}

	/** Rupee amounts are held to the paisa and rounded half-up. */
	public static BigDecimal round(BigDecimal value) {
		return value == null ? BigDecimal.ZERO.setScale(2) : value.setScale(2, RoundingMode.HALF_UP);
	}
}
