package com.propertymanagement.billing.service;

import com.propertymanagement.billing.domain.BillingRules;
import com.propertymanagement.billing.domain.NumberSequence;
import com.propertymanagement.billing.repository.NumberSequenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Gap-free document numbers per prefix and financial year, e.g. {@code RCT/2026-27/000042}.
 * The row lock serializes concurrent issuers inside the caller's transaction.
 */
@Service
public class NumberSequenceService {

	private static final int FY_START_MONTH = 4;

	private final NumberSequenceRepository repository;

	public NumberSequenceService(NumberSequenceRepository repository) {
		this.repository = repository;
	}

	@Transactional
	public String next(String prefix, LocalDate on) {
		String fy = BillingRules.financialYear(on, FY_START_MONTH);
		String name = prefix + "/" + fy;
		NumberSequence sequence = repository.lockByName(name)
				.orElseGet(() -> repository.saveAndFlush(new NumberSequence(name, 1)));
		long value = sequence.getNextValue();
		sequence.setNextValue(value + 1);
		repository.save(sequence);
		return name + "/" + String.format("%06d", value);
	}
}
