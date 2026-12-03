package com.propertymanagement.billing.domain;

import com.propertymanagement.lease.domain.ProrationRule;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/** Pure billing arithmetic, kept free of persistence so it can be unit tested exhaustively. */
public final class BillingRules {

	private static final BigDecimal HUNDRED = new BigDecimal("100");
	private static final BigDecimal THIRTY = new BigDecimal("30");

	private BillingRules() {
	}

	/** Days of the month the lease covers, inclusive; zero when the lease misses the month. */
	public static long occupiedDays(YearMonth period, LocalDate leaseStart, LocalDate leaseEnd) {
		LocalDate from = max(period.atDay(1), leaseStart);
		LocalDate to = min(period.atEndOfMonth(), leaseEnd);
		if (to.isBefore(from)) {
			return 0;
		}
		return ChronoUnit.DAYS.between(from, to) + 1;
	}

	public static BigDecimal proratedRent(BigDecimal monthlyRent, ProrationRule rule, YearMonth period,
			LocalDate leaseStart, LocalDate leaseEnd) {
		long days = occupiedDays(period, leaseStart, leaseEnd);
		int monthLength = period.lengthOfMonth();
		if (days == 0) {
			return Money.round(BigDecimal.ZERO);
		}
		if (days >= monthLength) {
			return Money.round(monthlyRent);
		}
		BigDecimal fraction = rule == ProrationRule.THIRTY_DAY_MONTH
				? BigDecimal.valueOf(Math.min(days, 30)).divide(THIRTY, MathContext.DECIMAL64)
				: BigDecimal.valueOf(days).divide(BigDecimal.valueOf(monthLength), MathContext.DECIMAL64);
		return Money.round(monthlyRent.multiply(fraction));
	}

	public static boolean isProrated(YearMonth period, LocalDate leaseStart, LocalDate leaseEnd) {
		long days = occupiedDays(period, leaseStart, leaseEnd);
		return days > 0 && days < period.lengthOfMonth();
	}

	/** Due date in the period, clamped to the month length so day 31 never overflows. */
	public static LocalDate dueDate(YearMonth period, int dueDay) {
		int day = Math.max(1, Math.min(dueDay, period.lengthOfMonth()));
		return period.atDay(day);
	}

	public static boolean isLate(LocalDate dueOn, int graceDays, LocalDate asOf) {
		return asOf.isAfter(dueOn.plusDays(Math.max(graceDays, 0)));
	}

	/** Flat fee plus a percentage of the outstanding balance. */
	public static BigDecimal lateFee(BigDecimal outstanding, BigDecimal flat, BigDecimal pct) {
		if (outstanding == null || outstanding.signum() <= 0) {
			return Money.round(BigDecimal.ZERO);
		}
		BigDecimal fee = flat == null ? BigDecimal.ZERO : flat;
		if (pct != null && pct.signum() > 0) {
			fee = fee.add(outstanding.multiply(pct).divide(HUNDRED, MathContext.DECIMAL64));
		}
		return Money.round(fee);
	}

	/** Indian financial year label for a date, e.g. 2026-27 for any date from April 2026. */
	public static String financialYear(LocalDate date, int fyStartMonth) {
		int startYear = date.getMonthValue() >= fyStartMonth ? date.getYear() : date.getYear() - 1;
		return startYear + "-" + String.format("%02d", (startYear + 1) % 100);
	}

	public static LocalDate financialYearStart(int startYear, int fyStartMonth) {
		return LocalDate.of(startYear, fyStartMonth, 1);
	}

	/** Bucket used by the delinquency worklist. */
	public static String agingBucket(LocalDate dueOn, LocalDate asOf) {
		long days = ChronoUnit.DAYS.between(dueOn, asOf);
		if (days <= 30) {
			return "0-30";
		}
		if (days <= 60) {
			return "31-60";
		}
		if (days <= 90) {
			return "61-90";
		}
		return "90+";
	}

	private static LocalDate max(LocalDate a, LocalDate b) {
		return a.isAfter(b) ? a : b;
	}

	private static LocalDate min(LocalDate a, LocalDate b) {
		return a.isBefore(b) ? a : b;
	}
}
