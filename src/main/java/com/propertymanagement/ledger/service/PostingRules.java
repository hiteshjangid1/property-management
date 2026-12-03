package com.propertymanagement.ledger.service;

import com.propertymanagement.billing.domain.ChargeType;
import com.propertymanagement.billing.domain.PaymentMethod;
import com.propertymanagement.ledger.domain.AccountCodes;

/** Maps billing concepts onto the chart of accounts. */
public final class PostingRules {

	private PostingRules() {
	}

	public static String incomeAccount(ChargeType type) {
		return switch (type) {
			case RENT -> AccountCodes.RENT_INCOME;
			case MAINTENANCE -> AccountCodes.MAINTENANCE_INCOME;
			case LATE_FEE, NSF_FEE -> AccountCodes.LATE_FEE_INCOME;
			case ELECTRICITY, WATER, UTILITIES -> AccountCodes.UTILITY_INCOME;
			case DAMAGE, CLEANING, MISCELLANEOUS -> AccountCodes.OTHER_INCOME;
		};
	}

	/** The account debited when a receipt of this method is recorded. */
	public static String receiptAccount(PaymentMethod method) {
		return switch (method) {
			case CASH -> AccountCodes.CASH;
			case CHEQUE, UPI, BANK_TRANSFER, GATEWAY -> AccountCodes.BANK;
			case TDS_CERTIFICATE -> AccountCodes.TDS_RECEIVABLE;
			case DEPOSIT_ADJUSTMENT -> AccountCodes.DEPOSIT_LIABILITY;
		};
	}

	public static boolean isCashOrBank(String accountCode) {
		return AccountCodes.CASH.equals(accountCode) || AccountCodes.BANK.equals(accountCode)
				|| AccountCodes.DEPOSIT_BANK.equals(accountCode);
	}
}
