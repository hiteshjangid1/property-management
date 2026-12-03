package com.propertymanagement.iam.service;

import com.propertymanagement.common.error.ApiException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

	private final PasswordPolicy policy = new PasswordPolicy();

	@Test
	void acceptsStrongPassword() {
		assertThatCode(() -> policy.validate("Str0ngPassw0rd!")).doesNotThrowAnyException();
	}

	@Test
	void rejectsNullAndShortPasswords() {
		assertThatThrownBy(() -> policy.validate(null))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("at least 12");
		assertThatThrownBy(() -> policy.validate("Short1!"))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("at least 12");
	}

	@Test
	void rejectsOverlongPasswords() {
		assertThatThrownBy(() -> policy.validate("A".repeat(73)))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("at most 72");
	}

	@Test
	void rejectsCommonPasswordsCaseInsensitively() {
		assertThatThrownBy(() -> policy.validate("Password1234"))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("too common");
	}

	@Test
	void reportsWeakPasswordCode() {
		try {
			policy.validate("short");
		} catch (ApiException ex) {
			assertThat(ex.getCode()).isEqualTo("WEAK_PASSWORD");
		}
	}
}
