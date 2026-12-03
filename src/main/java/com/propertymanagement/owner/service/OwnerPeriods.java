package com.propertymanagement.owner.service;

import com.propertymanagement.common.error.ApiException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** Financial-year and statement-period helpers shared by the owner portal services. */
public final class OwnerPeriods {

	private OwnerPeriods() {
	}

	public record FyRange(String label, LocalDate from, LocalDate to) {
	}

	public static FyRange fyRange(String fy) {
		int startYear;
		if (fy == null || fy.isBlank()) {
			LocalDate today = LocalDate.now();
			startYear = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
		} else {
			String trimmed = fy.trim();
			try {
				if (trimmed.length() < 4) {
					throw new NumberFormatException();
				}
				startYear = Integer.parseInt(trimmed.substring(0, 4));
			} catch (NumberFormatException ex) {
				throw ApiException.badRequest("INVALID_FINANCIAL_YEAR",
						"Financial year must look like 2026-27");
			}
		}
		String label = startYear + "-" + String.format("%02d", (startYear + 1) % 100);
		return new FyRange(label, LocalDate.of(startYear, 4, 1), LocalDate.of(startYear + 1, 3, 31));
	}

	public static String fyLabel(LocalDate date) {
		int startYear = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
		return startYear + "-" + String.format("%02d", (startYear + 1) % 100);
	}

	public static YearMonth month(String period) {
		try {
			return YearMonth.parse(period);
		} catch (DateTimeParseException | NullPointerException ex) {
			throw ApiException.badRequest("INVALID_PERIOD", "Period must be in YYYY-MM format");
		}
	}

	public static BigDecimal money(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
	}
}
