package com.propertymanagement.bootstrap;

import com.propertymanagement.company.domain.Company;
import com.propertymanagement.company.repository.CompanyRepository;
import com.propertymanagement.config.AppProperties;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.Role;
import com.propertymanagement.iam.domain.RoleCode;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.iam.repository.RoleRepository;
import com.propertymanagement.iam.service.PasswordPolicy;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.ledger.repository.LedgerAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class BootstrapService {

	private static final Logger log = LoggerFactory.getLogger(BootstrapService.class);

	private final RoleRepository roleRepository;
	private final AppUserRepository userRepository;
	private final CompanyRepository companyRepository;
	private final PasswordEncoder passwordEncoder;
	private final PasswordPolicy passwordPolicy;
	private final AppProperties properties;
	private final LedgerAccountRepository ledgerAccountRepository;

	public BootstrapService(RoleRepository roleRepository, AppUserRepository userRepository,
			CompanyRepository companyRepository, PasswordEncoder passwordEncoder, PasswordPolicy passwordPolicy,
			AppProperties properties, LedgerAccountRepository ledgerAccountRepository) {
		this.roleRepository = roleRepository;
		this.userRepository = userRepository;
		this.companyRepository = companyRepository;
		this.passwordEncoder = passwordEncoder;
		this.passwordPolicy = passwordPolicy;
		this.properties = properties;
		this.ledgerAccountRepository = ledgerAccountRepository;
	}

	@Transactional
	public void initialize() {
		seedRoles();
		seedCompany();
		seedChartOfAccounts();
		if (properties.bootstrap().enabled()) {
			seedAdmin();
		}
	}

	private void seedRoles() {
		for (RoleCode code : RoleCode.values()) {
			Role role = roleRepository.findByCode(code.name())
					.orElseGet(() -> new Role(UUID.randomUUID(), code.name(), code.displayName(), true, Set.of()));
			role.setName(code.displayName());
			role.setSystem(true);
			role.setPermissions(new LinkedHashSet<>(code.permissions()));
			roleRepository.save(role);
		}
	}

	private void seedCompany() {
		if (companyRepository.count() > 0) {
			return;
		}
		Company company = new Company();
		company.setLegalName("Property Management Company");
		company.setFyStartMonth(4);
		company.setTimezone("Asia/Kolkata");
		company.setCurrency("INR");
		companyRepository.save(company);
		log.info("Seeded default company profile");
	}

	private void seedChartOfAccounts() {
		for (AccountCodes.AccountSeed seed : AccountCodes.chart()) {
			ledgerAccountRepository.findByCode(seed.code()).orElseGet(() -> {
				LedgerAccount account = new LedgerAccount();
				account.setCode(seed.code());
				account.setName(seed.name());
				account.setType(seed.type());
				account.setSystemAccount(true);
				account.setActive(true);
				return ledgerAccountRepository.save(account);
			});
		}
	}

	private void seedAdmin() {
		String email = properties.bootstrap().adminEmail().trim().toLowerCase();
		if (userRepository.existsByEmailIgnoreCase(email)) {
			return;
		}
		String password = properties.bootstrap().adminPassword();
		passwordPolicy.validate(password);

		Role adminRole = roleRepository.findByCode(RoleCode.ADMIN.name())
				.orElseThrow(() -> new IllegalStateException("ADMIN role was not seeded"));
		AppUser admin = AppUser.invited(email, properties.bootstrap().adminName(), null);
		admin.setPasswordHash(passwordEncoder.encode(password));
		admin.setStatus(UserStatus.ACTIVE);
		admin.setRoles(new LinkedHashSet<>(List.of(adminRole)));
		userRepository.save(admin);

		log.warn("Seeded bootstrap administrator {}. Change the password and enable MFA; "
				+ "disable app.bootstrap in production after the first run.", email);
	}
}
