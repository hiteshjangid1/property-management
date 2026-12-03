package com.propertymanagement.billing.domain;

public enum PaymentMethod {
	CASH,
	CHEQUE,
	UPI,
	BANK_TRANSFER,
	GATEWAY,
	/** Money taken from the security deposit at move-out; created only by deposit disposition. */
	DEPOSIT_ADJUSTMENT,
	/** Tax deducted at source by the tenant (194-I/194-IB); the reference is the certificate number. */
	TDS_CERTIFICATE;

	public boolean requiresReference() {
		return this == CHEQUE || this == UPI || this == BANK_TRANSFER || this == TDS_CERTIFICATE;
	}

	public boolean isSystemOnly() {
		return this == GATEWAY || this == DEPOSIT_ADJUSTMENT;
	}

	/** Methods that bring cash into the operating bank account. */
	public boolean isCash() {
		return this == CASH || this == CHEQUE || this == UPI || this == BANK_TRANSFER || this == GATEWAY;
	}
}
