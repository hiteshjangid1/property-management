package com.propertymanagement.iam.web;

import com.propertymanagement.iam.service.AuthResult;
import com.propertymanagement.iam.service.InvitationService;
import com.propertymanagement.iam.web.dto.AuthDtos;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/invitations")
public class InvitationController {

	private final InvitationService invitationService;

	public InvitationController(InvitationService invitationService) {
		this.invitationService = invitationService;
	}

	@PostMapping("/accept")
	public AuthDtos.AuthResponse accept(@Valid @RequestBody AuthDtos.AcceptInvitationRequest request) {
		AuthResult result = invitationService.accept(request.token(), request.password(), request.fullName());
		return AuthDtos.AuthResponse.from(result);
	}
}
