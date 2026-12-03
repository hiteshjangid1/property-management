package com.propertymanagement.lease.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/** Resolves the money terms in force on a date from the original lease plus its amendments. */
public final class LeaseTerms {

	private LeaseTerms() {
	}

	public static BigDecimal rentOn(Lease lease, List<LeaseAmendment> amendments, LocalDate date) {
		return latest(amendments, date, LeaseAmendment::getRentAmount, lease.getRentAmount());
	}

	public static BigDecimal maintenanceOn(Lease lease, List<LeaseAmendment> amendments, LocalDate date) {
		return latest(amendments, date, LeaseAmendment::getMaintenanceCharge, lease.getMaintenanceCharge());
	}

	private static <T> T latest(List<LeaseAmendment> amendments, LocalDate date,
			Function<LeaseAmendment, T> field, T fallback) {
		return amendments.stream()
				.filter(amendment -> field.apply(amendment) != null)
				.filter(amendment -> !amendment.getEffectiveOn().isAfter(date))
				.max(Comparator.comparing(LeaseAmendment::getEffectiveOn)
						.thenComparing(LeaseAmendment::getCreatedAt))
				.map(field)
				.orElse(fallback);
	}
}
