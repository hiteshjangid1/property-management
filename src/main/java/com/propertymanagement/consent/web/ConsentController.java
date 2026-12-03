package com.propertymanagement.consent.web;

import com.propertymanagement.consent.service.ConsentService;
import com.propertymanagement.consent.web.dto.ConsentDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * DPDP consent is self-service: any signed-in user (staff or tenant) can grant or withdraw
 * consent for their own record. There is no cross-user access.
 */
@RestController
@RequestMapping("/api/v1/portal/consents")
public class ConsentController {

	private final ConsentService consentService;

	public ConsentController(ConsentService consentService) {
		this.consentService = consentService;
	}

	@GetMapping
	public List<ConsentDtos.ConsentResponse> list(@AuthenticationPrincipal UserPrincipal principal) {
		return consentService.list(principal).stream()
				.map(ConsentDtos.ConsentResponse::from)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ConsentDtos.ConsentResponse grant(@Valid @RequestBody ConsentDtos.ConsentRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ConsentDtos.ConsentResponse.from(
				consentService.grant(request.purpose(), request.noticeVersion(), request.channel(), principal));
	}

	@PostMapping("/{id}/withdraw")
	public ConsentDtos.ConsentResponse withdraw(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ConsentDtos.ConsentResponse.from(consentService.withdraw(id, principal));
	}
}
