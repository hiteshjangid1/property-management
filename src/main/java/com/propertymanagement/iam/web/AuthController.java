package com.propertymanagement.iam.web;

import com.propertymanagement.iam.service.AuthResult;
import com.propertymanagement.iam.service.AuthService;
import com.propertymanagement.iam.web.dto.AuthDtos;
import com.propertymanagement.iam.web.dto.UserDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/login")
	public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest request) {
		AuthResult result = authService.login(request.email(), request.password(), request.otp());
		return AuthDtos.AuthResponse.from(result);
	}

	@PostMapping("/mfa/enroll")
	public AuthDtos.MfaEnrollmentResponse enrollMfa(@Valid @RequestBody AuthDtos.MfaEnrollRequest request) {
		AuthService.MfaEnrollment enrollment =
				authService.startMfaEnrollment(request.email(), request.password());
		return new AuthDtos.MfaEnrollmentResponse(enrollment.secret(), enrollment.otpauthUri(),
				enrollment.enrollmentToken());
	}

	@PostMapping("/mfa/verify")
	public AuthDtos.AuthResponse verifyMfa(@Valid @RequestBody AuthDtos.MfaVerifyRequest request) {
		AuthResult result = authService.confirmMfaEnrollment(request.enrollmentToken(), request.code());
		return AuthDtos.AuthResponse.from(result);
	}

	@GetMapping("/me")
	public UserDtos.UserResponse me(@AuthenticationPrincipal UserPrincipal principal) {
		return UserDtos.UserResponse.from(authService.requireUser(principal.id()));
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(HttpServletRequest request) {
		String header = request.getHeader("Authorization");
		if (header != null && header.startsWith("Bearer ")) {
			authService.logout(header.substring(7).trim());
		}
	}
}
