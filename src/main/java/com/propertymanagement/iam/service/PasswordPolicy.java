package com.propertymanagement.iam.service;

import com.propertymanagement.common.error.ApiException;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

@Component
public class PasswordPolicy {

	private static final int MIN_LENGTH = 12;
	private static final int MAX_LENGTH = 72;

	private static final Set<String> COMMON = Set.of(
			"password1234", "123456789012", "qwertyuiop12", "changeme1234",
			"admin12345678", "password123!", "letmein12345", "welcome12345");

	public void validate(String password) {
		if (password == null || password.length() < MIN_LENGTH) {
			throw ApiException.badRequest("WEAK_PASSWORD",
					"Password must be at least " + MIN_LENGTH + " characters");
		}
		if (password.length() > MAX_LENGTH) {
			throw ApiException.badRequest("WEAK_PASSWORD",
					"Password must be at most " + MAX_LENGTH + " characters");
		}
		if (COMMON.contains(password.toLowerCase(Locale.ROOT))) {
			throw ApiException.badRequest("WEAK_PASSWORD", "Password is too common");
		}
	}
}
