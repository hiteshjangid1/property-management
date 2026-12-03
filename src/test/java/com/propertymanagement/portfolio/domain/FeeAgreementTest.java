package com.propertymanagement.portfolio.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class FeeAgreementTest {

	@Test
	void percentageFeeUsesCollectedAmount() {
		FeeAgreement agreement = agreement(FeeType.PERCENT_OF_COLLECTION, "7.5", "0", "18");
		assertThat(agreement.calculateFee(new BigDecimal("50000"), 10)).isEqualByComparingTo("3750.00");
	}

	@Test
	void percentageFeeRespectsMinimum() {
		FeeAgreement agreement = agreement(FeeType.PERCENT_OF_COLLECTION, "8", "1000", "18");
		assertThat(agreement.calculateFee(new BigDecimal("100000"), 0)).isEqualByComparingTo("8000.00");
		assertThat(agreement.calculateFee(new BigDecimal("5000"), 0)).isEqualByComparingTo("1000.00");
	}

	@Test
	void flatMonthlyFeeIgnoresCollection() {
		FeeAgreement agreement = agreement(FeeType.FLAT_MONTHLY, "5000", "0", "18");
		assertThat(agreement.calculateFee(new BigDecimal("999999"), 20)).isEqualByComparingTo("5000.00");
	}

	@Test
	void flatMonthlyFeeRespectsMinimum() {
		FeeAgreement agreement = agreement(FeeType.FLAT_MONTHLY, "5000", "6000", "18");
		assertThat(agreement.calculateFee(BigDecimal.ZERO, 0)).isEqualByComparingTo("6000.00");
	}

	@Test
	void perUnitFeeMultipliesUnitCount() {
		FeeAgreement agreement = agreement(FeeType.FLAT_PER_UNIT, "500", "0", "18");
		assertThat(agreement.calculateFee(BigDecimal.ZERO, 10)).isEqualByComparingTo("5000.00");
		assertThat(agreement.calculateFee(BigDecimal.ZERO, 4)).isEqualByComparingTo("2000.00");
	}

	@Test
	void gstIsComputedOnTheFee() {
		FeeAgreement agreement = agreement(FeeType.FLAT_MONTHLY, "8000", "0", "18");
		assertThat(agreement.gstOn(new BigDecimal("8000.00"))).isEqualByComparingTo("1440.00");

		FeeAgreement exempt = agreement(FeeType.FLAT_MONTHLY, "8000", "0", "0");
		assertThat(exempt.gstOn(new BigDecimal("8000.00"))).isEqualByComparingTo("0.00");
	}

	@Test
	void feeIsRoundedToPaise() {
		FeeAgreement agreement = agreement(FeeType.PERCENT_OF_COLLECTION, "8.3333", "0", "18");
		assertThat(agreement.calculateFee(new BigDecimal("1000"), 0)).isEqualByComparingTo("83.33");
	}

	@Test
	void negativeCollectionNeverProducesNegativeFee() {
		FeeAgreement agreement = agreement(FeeType.PERCENT_OF_COLLECTION, "10", "0", "18");
		assertThat(agreement.calculateFee(new BigDecimal("-500"), 0)).isEqualByComparingTo("0.00");
	}

	private FeeAgreement agreement(FeeType type, String rate, String minimum, String gst) {
		FeeAgreement agreement = new FeeAgreement();
		agreement.setFeeType(type);
		agreement.setRate(new BigDecimal(rate));
		agreement.setMinimumFee(new BigDecimal(minimum));
		agreement.setGstRate(new BigDecimal(gst));
		return agreement;
	}
}
