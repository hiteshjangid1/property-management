package com.propertymanagement.ledger.domain;

/** The five account classes of a double-entry chart of accounts. */
public enum AccountType {
	ASSET,
	LIABILITY,
	EQUITY,
	INCOME,
	EXPENSE;

	/** True when a debit increases the account balance. */
	public boolean debitIncreases() {
		return this == ASSET || this == EXPENSE;
	}
}
