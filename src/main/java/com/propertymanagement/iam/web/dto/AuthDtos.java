package com.propertymanagement.iam.web.dto;

import com.propertymanagement.iam.service.AuthResult;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Duration;
import java.time.Instant;

public final class AuthDtos {

	private AuthDtos() {
	}

	public record LoginRequest(
			@NotBlank @Email String email,
			@NotBlank String password,
			String otp) {
	}

	public record AuthResponse(String accessToken, String tokenType, long expiresInSeconds,
			UserDtos.UserResponse user) {

		public static AuthResponse from(AuthResult result) {
			long seconds = Math.max(0, Duration.between(Instant.now(), result.token().expiresAt()).toSeconds());
			return new AuthResponse(result.token().token(), "Bearer", seconds,
					UserDtos.UserResponse.from(result.user()));
		}
	}

	public record MfaEnrollRequest(
			@NotBlank @Email String email,
			@NotBlank String password) {
	}

	public record MfaEnrollmentResponse(String secret, String otpauthUri, String enrollmentToken) {
	}

	public record MfaVerifyRequest(
			@NotBlank String enrollmentToken,
			@NotBlank @Pattern(regexp = "\\d{6}", message = "must be a 6 digit code") String code) {
	}

	public record AcceptInvitationRequest(
			@NotBlank String token,
			@NotBlank @Size(min = 12, max = 72) String password,
			@Size(max = 255) String fullName) {
	}
}
