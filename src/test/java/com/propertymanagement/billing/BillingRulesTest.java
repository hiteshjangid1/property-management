package com.propertymanagement.billing;

import com.propertymanagement.billing.domain.BillingRules;
import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceLine;
import com.propertymanagement.billing.domain.InvoiceStatus;
import com.propertymanagement.billing.domain.ChargeType;
import com.propertymanagement.lease.domain.ProrationRule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BillingRulesTest {

	private static final BigDecimal RENT = new BigDecimal("30000");

	@Test
	void fullMonthIsNotProrated() {
		YearMonth feb = YearMonth.of(2026, 2);
		assertThat(BillingRules.proratedRent(RENT, ProrationRule.ACTUAL_DAYS, feb,
				LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))).isEqualByComparingTo("30000.00");
		assertThat(BillingRules.isProrated(feb, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))).isFalse();
	}

	@Test
	void actualDaysProrationUsesTheMonthLength() {
		// Move-in on 16 Dec: 16 of 31 days.
		assertThat(BillingRules.proratedRent(RENT, ProrationRule.ACTUAL_DAYS, YearMonth.of(2026, 12),
				LocalDate.of(2026, 12, 16), LocalDate.of(2027, 11, 15))).isEqualByComparingTo("15483.87");
	}

	@Test
	void thirtyDayMonthProrationIgnoresTheCalendar() {
		assertThat(BillingRules.proratedRent(RENT, ProrationRule.THIRTY_DAY_MONTH, YearMonth.of(2026, 12),
				LocalDate.of(2026, 12, 16), LocalDate.of(2027, 11, 15))).isEqualByComparingTo("16000.00");
	}

	@Test
	void moveOutMidMonthIsProrated() {
		assertThat(BillingRules.occupiedDays(YearMonth.of(2026, 11), LocalDate.of(2026, 1, 1),
				LocalDate.of(2026, 11, 10))).isEqualTo(10);
		assertThat(BillingRules.proratedRent(RENT, ProrationRule.ACTUAL_DAYS, YearMonth.of(2026, 11),
				LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 10))).isEqualByComparingTo("10000.00");
	}

	@Test
	void monthOutsideTheLeaseBillsNothing() {
		assertThat(BillingRules.proratedRent(RENT, ProrationRule.ACTUAL_DAYS, YearMonth.of(2027, 3),
				LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 30))).isEqualByComparingTo("0");
	}

	@Test
	void dueDateIsClampedToTheMonth() {
		assertThat(BillingRules.dueDate(YearMonth.of(2026, 2), 31)).isEqualTo(LocalDate.of(2026, 2, 28));
		assertThat(BillingRules.dueDate(YearMonth.of(2026, 2), 5)).isEqualTo(LocalDate.of(2026, 2, 5));
	}

	@Test
	void lateOnlyAfterGracePeriod() {
		LocalDate due = LocalDate.of(2026, 12, 5);
		assertThat(BillingRules.isLate(due, 3, LocalDate.of(2026, 12, 8))).isFalse();
		assertThat(BillingRules.isLate(due, 3, LocalDate.of(2026, 12, 9))).isTrue();
	}

	@Test
	void lateFeeCombinesFlatAndPercentage() {
		assertThat(BillingRules.lateFee(new BigDecimal("25000"), new BigDecimal("500"), new BigDecimal("2")))
				.isEqualByComparingTo("1000.00");
		assertThat(BillingRules.lateFee(BigDecimal.ZERO, new BigDecimal("500"), BigDecimal.ONE))
				.isEqualByComparingTo("0");
	}

	@Test
	void financialYearRunsAprilToMarch() {
		assertThat(BillingRules.financialYear(LocalDate.of(2026, 4, 1), 4)).isEqualTo("2026-27");
		assertThat(BillingRules.financialYear(LocalDate.of(2027, 3, 31), 4)).isEqualTo("2026-27");
		assertThat(BillingRules.financialYear(LocalDate.of(2099, 12, 1), 4)).isEqualTo("2099-00");
	}

	@Test
	void agingBuckets() {
		LocalDate due = LocalDate.of(2026, 1, 1);
		assertThat(BillingRules.agingBucket(due, due.plusDays(30))).isEqualTo("0-30");
		assertThat(BillingRules.agingBucket(due, due.plusDays(31))).isEqualTo("31-60");
		assertThat(BillingRules.agingBucket(due, due.plusDays(90))).isEqualTo("61-90");
		assertThat(BillingRules.agingBucket(due, due.plusDays(91))).isEqualTo("90+");
	}

	@Test
	void invoiceCannotBeOverpaidAndTracksStatus() {
		Invoice invoice = new Invoice();
		invoice.setStatus(InvoiceStatus.OPEN);
		invoice.recalculate(List.of(InvoiceLine.of(ChargeType.RENT, "Rent", new BigDecimal("1000"))));
		assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.OPEN);

		invoice.applyPayment(new BigDecimal("400"));
		assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PARTIALLY_PAID);
		assertThat(invoice.balance()).isEqualByComparingTo("600");

		assertThatThrownBy(() -> invoice.applyPayment(new BigDecimal("600.01")))
				.isInstanceOf(IllegalStateException.class);

		invoice.applyPayment(new BigDecimal("600"));
		assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);

		invoice.reversePayment(new BigDecimal("1000"));
		assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.OPEN);
	}
}
