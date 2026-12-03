package com.propertymanagement.iam.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.config.AppProperties;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.Role;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.security.JwtService;
import com.propertymanagement.security.TokenRevocationService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AuthService {

	/** A valid bcrypt hash used to equalise timing when the email does not exist. */
	private static final String DUMMY_HASH =
			"$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

	private final AppUserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final TotpService totpService;
	private final JwtService jwtService;
	private final TokenRevocationService revocationService;
	private final AuditService auditService;
	private final List<String> mfaRequiredRoles;

	public AuthService(AppUserRepository userRepository, PasswordEncoder passwordEncoder,
			TotpService totpService, JwtService jwtService, TokenRevocationService revocationService,
			AuditService auditService, AppProperties properties) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.totpService = totpService;
		this.jwtService = jwtService;
		this.revocationService = revocationService;
		this.auditService = auditService;
		this.mfaRequiredRoles = properties.security() == null || properties.security().mfaRequiredRoles() == null
				? List.of()
				: properties.security().mfaRequiredRoles();
	}

	@Transactional
	public AuthResult login(String rawEmail, String password, String otp) {
		String email = normalize(rawEmail);
		AppUser user = userRepository.findByEmailIgnoreCase(email).orElse(null);
		if (user == null) {
			passwordEncoder.matches(password == null ? "" : password, DUMMY_HASH);
			auditService.recordAs(null, email, "auth.login_failed", "User", null,
					null, Map.of("reason", "unknown_email"));
			throw ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect");
		}
		if (user.getStatus() == UserStatus.INVITED) {
			throw ApiException.forbidden("ACCOUNT_NOT_ACTIVE", "Accept your invitation before signing in");
		}
		if (user.getStatus() == UserStatus.SUSPENDED) {
			throw ApiException.forbidden("ACCOUNT_SUSPENDED", "Account is suspended");
		}
		if (!passwordEncoder.matches(password == null ? "" : password, user.getPasswordHash())) {
			auditService.recordAs(user.getId(), user.getEmail(), "auth.login_failed", "User", user.getId(),
					null, Map.of("reason", "bad_password"));
			throw ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect");
		}

		if (mfaRequired(user) && !user.isMfaEnabled()) {
			throw ApiException.forbidden("MFA_ENROLLMENT_REQUIRED",
					"Multi-factor authentication must be enabled before signing in");
		}
		if (user.isMfaEnabled()) {
			if (otp == null || otp.isBlank()) {
				throw ApiException.unauthorized("MFA_REQUIRED", "One-time code is required");
			}
			if (!totpService.verify(user.getMfaSecret(), otp.trim(), Instant.now())) {
				auditService.recordAs(user.getId(), user.getEmail(), "auth.mfa_failed", "User", user.getId(),
						null, Map.of("reason", "bad_otp"));
				throw ApiException.unauthorized("INVALID_OTP", "One-time code is incorrect");
			}
		}

		user.setLastLoginAt(Instant.now());
		userRepository.save(user);
		auditService.recordAs(user.getId(), user.getEmail(), "auth.login_succeeded", "User", user.getId(),
				null, Map.of("mfa", user.isMfaEnabled()));
		return new AuthResult(user, jwtService.issueAccessToken(user.getId()));
	}

	@Transactional
	public MfaEnrollment startMfaEnrollment(String rawEmail, String password) {
		String email = normalize(rawEmail);
		AppUser user = userRepository.findByEmailIgnoreCase(email)
				.orElseThrow(() -> ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect"));
		if (user.getStatus() != UserStatus.ACTIVE) {
			throw ApiException.forbidden("ACCOUNT_NOT_ACTIVE", "Account is not active");
		}
		if (!passwordEncoder.matches(password == null ? "" : password, user.getPasswordHash())) {
			throw ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect");
		}
		if (user.isMfaEnabled()) {
			throw ApiException.conflict("MFA_ALREADY_ENABLED", "Multi-factor authentication is already enabled");
		}

		String secret = totpService.generateSecret();
		user.setMfaSecret(secret);
		userRepository.save(user);
		auditService.recordAs(user.getId(), user.getEmail(), "auth.mfa_enrollment_started", "User", user.getId(),
				null, Map.of("mfa", false));

		return new MfaEnrollment(secret, totpService.otpauthUri(secret, user.getEmail()),
				jwtService.issueMfaEnrollmentToken(user.getId()).token());
	}

	@Transactional
	public AuthResult confirmMfaEnrollment(String enrollmentToken, String code) {
		JwtService.ParsedToken parsed = jwtService.parse(enrollmentToken);
		if (!JwtService.TYPE_MFA_ENROLL.equals(parsed.type())) {
			throw ApiException.badRequest("INVALID_TOKEN", "Not an MFA enrollment token");
		}
		AppUser user = userRepository.findById(parsed.userId())
				.orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "Enrollment token is not valid"));
		if (user.getMfaSecret() == null) {
			throw ApiException.badRequest("MFA_NOT_STARTED", "Start MFA enrollment first");
		}
		if (!totpService.verify(user.getMfaSecret(), code == null ? "" : code.trim(), Instant.now())) {
			throw ApiException.unauthorized("INVALID_OTP", "One-time code is incorrect");
		}

		user.setMfaEnabled(true);
		userRepository.save(user);
		auditService.recordAs(user.getId(), user.getEmail(), "auth.mfa_enabled", "User", user.getId(),
				Map.of("mfa", false), Map.of("mfa", true));
		return new AuthResult(user, jwtService.issueAccessToken(user.getId()));
	}

	public void logout(String rawToken) {
		try {
			JwtService.ParsedToken parsed = jwtService.parse(rawToken);
			revocationService.revoke(parsed.jti(), parsed.expiresAt());
			userRepository.findById(parsed.userId()).ifPresent(user ->
					auditService.recordAs(user.getId(), user.getEmail(), "auth.logout", "User", user.getId(),
							null, null));
		} catch (RuntimeException ignored) {
			// An invalid or expired token is already unusable.
		}
	}

	@Transactional(readOnly = true)
	public AppUser requireUser(UUID userId) {
		return userRepository.findById(userId)
				.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found"));
	}

	private boolean mfaRequired(AppUser user) {
		if (mfaRequiredRoles.isEmpty()) {
			return false;
		}
		Set<String> required = mfaRequiredRoles.stream()
				.map(role -> role.toUpperCase())
				.collect(Collectors.toSet());
		return user.getRoles().stream().map(Role::getCode).anyMatch(required::contains);
	}

	private String normalize(String email) {
		return email == null ? "" : email.trim().toLowerCase();
	}

	public record MfaEnrollment(String secret, String otpauthUri, String enrollmentToken) {
	}
}
