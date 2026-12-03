package com.propertymanagement.iam.domain;

import java.util.List;

public enum RoleCode {
	ADMIN("Administrator", List.of(
			Permissions.USER_READ, Permissions.USER_WRITE, Permissions.ROLE_READ,
			Permissions.PROPERTY_READ, Permissions.PROPERTY_WRITE,
			Permissions.COMPANY_READ, Permissions.COMPANY_WRITE,
			Permissions.AUDIT_READ, Permissions.FINANCE_READ, Permissions.FINANCE_WRITE,
			Permissions.LEASE_READ, Permissions.LEASE_WRITE,
			Permissions.DEPOSIT_READ, Permissions.DEPOSIT_WRITE,
			Permissions.BILLING_READ, Permissions.BILLING_WRITE,
			Permissions.WORKORDER_READ, Permissions.WORKORDER_WRITE,
			Permissions.LEDGER_READ, Permissions.LEDGER_WRITE, Permissions.LEDGER_CLOSE,
			Permissions.REPORT_READ)),
	MANAGER("Property Manager", List.of(
			Permissions.PROPERTY_READ, Permissions.PROPERTY_WRITE,
			Permissions.COMPANY_READ, Permissions.USER_READ,
			Permissions.FINANCE_READ, Permissions.FINANCE_WRITE,
			Permissions.LEASE_READ, Permissions.LEASE_WRITE,
			Permissions.DEPOSIT_READ, Permissions.DEPOSIT_WRITE,
			Permissions.BILLING_READ, Permissions.BILLING_WRITE,
			Permissions.WORKORDER_READ, Permissions.WORKORDER_WRITE,
			Permissions.LEDGER_READ, Permissions.REPORT_READ)),
	ACCOUNTANT("Accountant", List.of(
			Permissions.PROPERTY_READ, Permissions.COMPANY_READ, Permissions.AUDIT_READ,
			Permissions.FINANCE_READ, Permissions.LEASE_READ,
			Permissions.DEPOSIT_READ, Permissions.DEPOSIT_WRITE,
			Permissions.BILLING_READ, Permissions.BILLING_WRITE,
			Permissions.WORKORDER_READ,
			Permissions.LEDGER_READ, Permissions.LEDGER_WRITE, Permissions.LEDGER_CLOSE,
			Permissions.REPORT_READ)),
	LEASING("Leasing Executive", List.of(
			Permissions.PROPERTY_READ, Permissions.COMPANY_READ,
			Permissions.LEASE_READ, Permissions.LEASE_WRITE, Permissions.BILLING_READ,
			Permissions.WORKORDER_READ, Permissions.REPORT_READ)),
	TECHNICIAN("Technician", List.of(
			Permissions.PROPERTY_READ,
			Permissions.WORKORDER_READ, Permissions.WORKORDER_WRITE));

	private final String displayName;
	private final List<String> permissions;

	RoleCode(String displayName, List<String> permissions) {
		this.displayName = displayName;
		this.permissions = permissions;
	}

	public String displayName() {
		return displayName;
	}

	public List<String> permissions() {
		return permissions;
	}
}
