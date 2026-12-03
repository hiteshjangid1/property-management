package com.propertymanagement.company.web;

import com.propertymanagement.company.service.CompanyService;
import com.propertymanagement.company.web.dto.CompanyDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/company")
public class CompanyController {

	private final CompanyService companyService;

	public CompanyController(CompanyService companyService) {
		this.companyService = companyService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('company:read')")
	public CompanyDtos.CompanyResponse get() {
		return CompanyDtos.CompanyResponse.from(companyService.get());
	}

	@PutMapping
	@PreAuthorize("hasAuthority('company:write')")
	public CompanyDtos.CompanyResponse update(@Valid @RequestBody CompanyDtos.CompanyRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		CompanyService.CompanyCommand command = new CompanyService.CompanyCommand(
				request.legalName(), request.gstin(), request.pan(), request.address(), request.state(),
				request.phone(), request.email(), request.fyStartMonth(), request.timezone(),
				request.currency(), request.bankAccounts(), request.signatoryName(),
				request.signatoryDesignation());
		return CompanyDtos.CompanyResponse.from(companyService.update(command, principal));
	}
}
