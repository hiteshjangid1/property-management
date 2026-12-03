package com.propertymanagement.company.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.company.domain.Company;
import com.propertymanagement.company.repository.CompanyRepository;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class CompanyService {

	private final CompanyRepository companyRepository;
	private final AuditService auditService;

	public CompanyService(CompanyRepository companyRepository, AuditService auditService) {
		this.companyRepository = companyRepository;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public Company get() {
		return companyRepository.findFirstByOrderByCreatedAtAsc()
				.orElseThrow(() -> ApiException.notFound("COMPANY_NOT_CONFIGURED", "Company profile is not configured"));
	}

	@Transactional
	public Company update(CompanyCommand command, UserPrincipal principal) {
		Company company = get();
		Map<String, Object> before = snapshot(company);

		company.setLegalName(command.legalName().trim());
		company.setGstin(blankToNull(command.gstin()));
		company.setPanEnc(blankToNull(command.pan()));
		company.setAddress(blankToNull(command.address()));
		company.setState(blankToNull(command.state()));
		company.setPhone(blankToNull(command.phone()));
		company.setEmail(blankToNull(command.email()));
		company.setFyStartMonth(command.fyStartMonth() == null ? 4 : command.fyStartMonth());
		company.setTimezone(blankToNull(command.timezone()) == null ? "Asia/Kolkata" : command.timezone().trim());
		company.setCurrency(blankToNull(command.currency()) == null ? "INR" : command.currency().trim().toUpperCase());
		company.setBankAccounts(blankToNull(command.bankAccounts()));
		company.setSignatoryName(blankToNull(command.signatoryName()));
		company.setSignatoryDesignation(blankToNull(command.signatoryDesignation()));
		companyRepository.save(company);

		auditService.recordAs(principal.id(), principal.email(), "company.updated", "Company", company.getId(),
				before, snapshot(company));
		return company;
	}

	private Map<String, Object> snapshot(Company company) {
		return AuditService.snapshot(
				"legalName", company.getLegalName(),
				"gstin", company.getGstin(),
				"state", company.getState(),
				"fyStartMonth", company.getFyStartMonth(),
				"currency", company.getCurrency());
	}

	private String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	public record CompanyCommand(String legalName, String gstin, String pan, String address, String state,
			String phone, String email, Integer fyStartMonth, String timezone, String currency,
			String bankAccounts, String signatoryName, String signatoryDesignation) {
	}
}
