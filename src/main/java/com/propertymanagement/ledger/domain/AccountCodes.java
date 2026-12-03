package com.propertymanagement.ledger.domain;

import java.util.List;

/** Stable account codes used by posting rules. The bootstrap seeds this chart on first boot. */
public final class AccountCodes {

	public static final String CASH = "1000";
	public static final String BANK = "1010";
	public static final String DEPOSIT_BANK = "1020";
	public static final String TENANT_RECEIVABLE = "1100";
	public static final String TDS_RECEIVABLE = "1200";
	public static final String OWNER_RECEIVABLE = "1300";
	public static final String GST_INPUT_CREDIT = "1400";

	public static final String DEPOSIT_LIABILITY = "2000";
	public static final String OWNER_PAYABLE = "2100";
	public static final String GST_PAYABLE = "2200";
	public static final String TDS_PAYABLE = "2300";
	public static final String TENANT_CREDIT = "2400";
	public static final String VENDOR_PAYABLE = "2500";

	public static final String RETAINED_EARNINGS = "3000";
	public static final String OWNER_DISTRIBUTIONS = "3100";

	public static final String RENT_INCOME = "4000";
	public static final String MAINTENANCE_INCOME = "4010";
	public static final String LATE_FEE_INCOME = "4020";
	public static final String OTHER_INCOME = "4030";
	public static final String UTILITY_INCOME = "4040";
	public static final String MANAGEMENT_FEE_INCOME = "4100";

	public static final String MAINTENANCE_EXPENSE = "5000";
	public static final String BANK_CHARGES = "5100";

	private AccountCodes() {
	}

	public record AccountSeed(String code, String name, AccountType type) {
	}

	public static List<AccountSeed> chart() {
		return List.of(
				new AccountSeed(CASH, "Cash in Hand", AccountType.ASSET),
				new AccountSeed(BANK, "Bank - Operating", AccountType.ASSET),
				new AccountSeed(DEPOSIT_BANK, "Bank - Security Deposits", AccountType.ASSET),
				new AccountSeed(TENANT_RECEIVABLE, "Tenant Receivables", AccountType.ASSET),
				new AccountSeed(TDS_RECEIVABLE, "TDS Receivable", AccountType.ASSET),
				new AccountSeed(OWNER_RECEIVABLE, "Owner Receivables", AccountType.ASSET),
				new AccountSeed(GST_INPUT_CREDIT, "GST Input Tax Credit", AccountType.ASSET),
				new AccountSeed(DEPOSIT_LIABILITY, "Security Deposits Held", AccountType.LIABILITY),
				new AccountSeed(OWNER_PAYABLE, "Owner Payable", AccountType.LIABILITY),
				new AccountSeed(GST_PAYABLE, "GST Payable", AccountType.LIABILITY),
				new AccountSeed(TDS_PAYABLE, "TDS Payable", AccountType.LIABILITY),
				new AccountSeed(TENANT_CREDIT, "Tenant Credit / Unapplied Receipts", AccountType.LIABILITY),
				new AccountSeed(VENDOR_PAYABLE, "Vendor Payable", AccountType.LIABILITY),
				new AccountSeed(RETAINED_EARNINGS, "Retained Earnings", AccountType.EQUITY),
				new AccountSeed(OWNER_DISTRIBUTIONS, "Owner Distributions", AccountType.EQUITY),
				new AccountSeed(RENT_INCOME, "Rent Income", AccountType.INCOME),
				new AccountSeed(MAINTENANCE_INCOME, "Maintenance Income", AccountType.INCOME),
				new AccountSeed(LATE_FEE_INCOME, "Late Fee and Return Charges", AccountType.INCOME),
				new AccountSeed(OTHER_INCOME, "Other Income", AccountType.INCOME),
				new AccountSeed(UTILITY_INCOME, "Utility Recoveries", AccountType.INCOME),
				new AccountSeed(MANAGEMENT_FEE_INCOME, "Management Fee Income", AccountType.INCOME),
				new AccountSeed(MAINTENANCE_EXPENSE, "Maintenance Expense", AccountType.EXPENSE),
				new AccountSeed(BANK_CHARGES, "Bank Charges", AccountType.EXPENSE));
	}
}
