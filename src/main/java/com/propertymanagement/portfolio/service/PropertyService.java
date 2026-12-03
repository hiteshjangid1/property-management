package com.propertymanagement.portfolio.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.domain.PropertyStatus;
import com.propertymanagement.portfolio.domain.PropertyType;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PropertyService {

	private final PropertyRepository propertyRepository;
	private final AppUserRepository userRepository;
	private final AccessService accessService;
	private final AuditService auditService;

	public PropertyService(PropertyRepository propertyRepository, AppUserRepository userRepository,
			AccessService accessService, AuditService auditService) {
		this.propertyRepository = propertyRepository;
		this.userRepository = userRepository;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public Page<Property> list(Pageable pageable, UserPrincipal principal) {
		if (principal.isAdmin()) {
			return propertyRepository.findAll(pageable);
		}
		Set<UUID> ids = principal.propertyIds();
		if (ids.isEmpty()) {
			return Page.empty(pageable);
		}
		return propertyRepository.findAllByIdIn(ids, pageable);
	}

	@Transactional(readOnly = true)
	public Property get(UUID id, UserPrincipal principal) {
		accessService.requireProperty(principal, id);
		return require(id);
	}

	@Transactional(readOnly = true)
	public Property require(UUID id) {
		return propertyRepository.findById(id)
				.orElseThrow(() -> ApiException.notFound("PROPERTY_NOT_FOUND", "Property not found"));
	}

	@Transactional
	public Property create(PropertyCommand command, UserPrincipal principal) {
		Property property = new Property();
		property.setId(UUID.randomUUID());
		apply(property, command);
		property.setStatus(PropertyStatus.ACTIVE);
		propertyRepository.save(property);

		if (!principal.isAdmin()) {
			AppUser actor = userRepository.findById(principal.id())
					.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found"));
			actor.getPropertyIds().add(property.getId());
			userRepository.save(actor);
			auditService.recordAs(actor.getId(), actor.getEmail(), "user.property_scope_changed", "User",
					actor.getId(), null, Map.of("addedPropertyId", property.getId().toString()));
		}

		auditService.record("property.created", "Property", property.getId(), null, snapshot(property));
		return property;
	}

	@Transactional
	public Property update(UUID id, PropertyCommand command, UserPrincipal principal) {
		accessService.requireProperty(principal, id);
		Property property = propertyRepository.findById(id)
				.orElseThrow(() -> ApiException.notFound("PROPERTY_NOT_FOUND", "Property not found"));
		Map<String, Object> before = snapshot(property);
		apply(property, command);
		propertyRepository.save(property);
		auditService.record("property.updated", "Property", property.getId(), before, snapshot(property));
		return property;
	}

	private void apply(Property property, PropertyCommand command) {
		property.setName(command.name().trim());
		property.setAddressLine1(command.addressLine1().trim());
		property.setLocality(command.locality());
		property.setCity(command.city().trim());
		property.setState(command.state().trim());
		property.setPinCode(command.pinCode().trim());
		property.setPropertyType(command.propertyType() == null ? PropertyType.APARTMENT : command.propertyType());
		property.setDefaultDepositMonths(command.depositMonths() == null ? 2 : command.depositMonths());
		property.setDefaultDueDay(command.dueDay() == null ? 5 : command.dueDay());
		property.setGraceDays(command.graceDays() == null ? 3 : command.graceDays());
		property.setApprovalThreshold(
				command.approvalThreshold() == null ? new BigDecimal("10000") : command.approvalThreshold());
		property.setLateFeeFlat(command.lateFeeFlat() == null ? BigDecimal.ZERO : command.lateFeeFlat());
		property.setLateFeePct(command.lateFeePct() == null ? BigDecimal.ZERO : command.lateFeePct());
		property.setNoticeDays(command.noticeDays() == null ? 30 : command.noticeDays());
		property.setAmenities(command.amenities());
	}

	private Map<String, Object> snapshot(Property property) {
		return AuditService.snapshot(
				"name", property.getName(),
				"city", property.getCity(),
				"state", property.getState(),
				"pinCode", property.getPinCode(),
				"status", property.getStatus().name(),
				"depositMonths", property.getDefaultDepositMonths(),
				"dueDay", property.getDefaultDueDay(),
				"graceDays", property.getGraceDays(),
				"lateFeeFlat", property.getLateFeeFlat(),
				"lateFeePct", property.getLateFeePct(),
				"noticeDays", property.getNoticeDays());
	}

	public record PropertyCommand(String name, String addressLine1, String locality, String city, String state,
			String pinCode, PropertyType propertyType, Integer depositMonths, Integer dueDay, Integer graceDays,
			BigDecimal approvalThreshold, BigDecimal lateFeeFlat, BigDecimal lateFeePct, Integer noticeDays,
			String amenities) {
	}
}
