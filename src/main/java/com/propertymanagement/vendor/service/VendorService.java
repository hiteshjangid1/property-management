package com.propertymanagement.vendor.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.service.DocumentService;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.iam.service.InvitationService;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.domain.Vendor;
import com.propertymanagement.vendor.domain.VendorStatus;
import com.propertymanagement.vendor.repository.VendorRepository;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Vendor master data, KYC documents and portal invitations. Vendors are property-scoped. */
@Service
public class VendorService {

	private final VendorRepository vendorRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final DocumentService documentService;
	private final AppUserRepository userRepository;
	private final InvitationService invitationService;
	private final AuditService auditService;

	public VendorService(VendorRepository vendorRepository, PropertyService propertyService,
			AccessService accessService, DocumentService documentService, AppUserRepository userRepository,
			InvitationService invitationService, AuditService auditService) {
		this.vendorRepository = vendorRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.documentService = documentService;
		this.userRepository = userRepository;
		this.invitationService = invitationService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<Vendor> list(UUID propertyId, VendorStatus status, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return status == null
				? vendorRepository.findAllByPropertyIdOrderByLegalNameAsc(propertyId)
				: vendorRepository.findAllByPropertyIdAndStatusOrderByLegalNameAsc(propertyId, status);
	}

	@Transactional(readOnly = true)
	public Vendor detail(UUID propertyId, UUID vendorId, UserPrincipal principal) {
		return requireVendor(propertyId, vendorId, principal);
	}

	@Transactional
	public Vendor create(UUID propertyId, VendorDtos.CreateVendorRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		String email = normalizeEmail(request.email());
		if (email != null && vendorRepository.existsByPropertyIdAndEmailIgnoreCase(propertyId, email)) {
			throw ApiException.conflict("VENDOR_EMAIL_EXISTS",
					"A vendor with this email already exists at the property");
		}
		Vendor vendor = new Vendor();
		vendor.setPropertyId(propertyId);
		apply(vendor, request.legalName(), request.contactName(), request.phone(), email,
				request.category(), request.pan(), request.gstin(), request.insuranceExpiry(),
				request.rating(), request.notes());
		vendorRepository.save(vendor);
		auditService.record("vendor.created", "Vendor", vendor.getId(), null, snapshot(vendor));
		return vendor;
	}

	@Transactional
	public Vendor update(UUID propertyId, UUID vendorId, VendorDtos.UpdateVendorRequest request,
			UserPrincipal principal) {
		Vendor vendor = requireVendor(propertyId, vendorId, principal);
		Map<String, Object> before = snapshot(vendor);
		String email = normalizeEmail(request.email());
		if (email != null && !email.equalsIgnoreCase(vendor.getEmail())
				&& vendorRepository.existsByPropertyIdAndEmailIgnoreCase(propertyId, email)) {
			throw ApiException.conflict("VENDOR_EMAIL_EXISTS",
					"A vendor with this email already exists at the property");
		}
		apply(vendor, request.legalName(), request.contactName(), request.phone(), email,
				request.category(), request.pan(), request.gstin(), request.insuranceExpiry(),
				request.rating(), request.notes());
		if (request.status() != null) {
			vendor.setStatus(request.status());
		}
		vendorRepository.save(vendor);
		auditService.record("vendor.updated", "Vendor", vendor.getId(), before, snapshot(vendor));
		return vendor;
	}

	@Transactional
	public Vendor updateKyc(UUID propertyId, UUID vendorId, VendorDtos.KycRequest request,
			UserPrincipal principal) {
		Vendor vendor = requireVendor(propertyId, vendorId, principal);
		Map<String, Object> before = Map.of("kycStatus", vendor.getKycStatus().name());
		vendor.setKycStatus(request.kycStatus());
		if (request.note() != null) {
			vendor.setNotes(request.note());
		}
		vendorRepository.save(vendor);
		auditService.record("vendor.kyc_updated", "Vendor", vendor.getId(), before,
				Map.of("kycStatus", vendor.getKycStatus().name()));
		return vendor;
	}

	@Transactional(readOnly = true)
	public List<Document> documents(UUID propertyId, UUID vendorId, UserPrincipal principal) {
		requireVendor(propertyId, vendorId, principal);
		return documentService.listFor(Document.OWNER_VENDOR, vendorId);
	}

	@Transactional
	public Document uploadDocument(UUID propertyId, UUID vendorId, String classification, MultipartFile file,
			UserPrincipal principal) {
		requireVendor(propertyId, vendorId, principal);
		return documentService.uploadFor(Document.OWNER_VENDOR, vendorId, "vendors/" + vendorId,
				classification, file, principal.id());
	}

	@Transactional
	public VendorDtos.InviteResponse invite(UUID propertyId, UUID vendorId, UserPrincipal principal) {
		Vendor vendor = requireVendor(propertyId, vendorId, principal);
		if (vendor.getEmail() == null || vendor.getEmail().isBlank()) {
			throw ApiException.badRequest("VENDOR_EMAIL_REQUIRED",
					"Add an email address to the vendor before inviting them");
		}
		if (vendor.getStatus() != VendorStatus.ACTIVE) {
			throw ApiException.conflict("VENDOR_NOT_ACTIVE", "Only an active vendor can be invited");
		}
		String email = vendor.getEmail().trim().toLowerCase();

		if (vendor.getUserId() != null) {
			AppUser existing = userRepository.findById(vendor.getUserId())
					.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Linked user not found"));
			if (existing.getStatus() == UserStatus.INVITED) {
				String token = invitationService.create(existing.getId(), principal.id());
				return new VendorDtos.InviteResponse(vendorId, existing.getId(), token);
			}
			throw ApiException.conflict("PORTAL_ALREADY_ACTIVE",
					"This vendor already has an active portal login");
		}
		if (userRepository.existsByEmailIgnoreCase(email)) {
			throw ApiException.conflict("EMAIL_IN_USE",
					"A user with this email already exists; link the vendor to that account instead");
		}
		AppUser user = AppUser.invited(email, vendor.getLegalName(), vendor.getPhone());
		userRepository.save(user);
		vendor.setUserId(user.getId());
		vendorRepository.save(vendor);
		String token = invitationService.create(user.getId(), principal.id());
		auditService.record("vendor.invited", "Vendor", vendor.getId(), null,
				Map.of("userId", user.getId().toString(), "email", email));
		return new VendorDtos.InviteResponse(vendorId, user.getId(), token);
	}

	@Transactional(readOnly = true)
	public Vendor requireVendor(UUID propertyId, UUID vendorId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return vendorRepository.findByIdAndPropertyId(vendorId, propertyId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
	}

	@Transactional(readOnly = true)
	public Vendor forUser(UUID userId) {
		return vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
	}

	@Transactional(readOnly = true)
	public Vendor requireById(UUID vendorId) {
		return vendorRepository.findById(vendorId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
	}

	private void apply(Vendor vendor, String legalName, String contactName, String phone, String email,
			com.propertymanagement.vendor.domain.VendorCategory category, String pan, String gstin,
			java.time.LocalDate insuranceExpiry, Integer rating, String notes) {
		vendor.setLegalName(legalName.trim());
		vendor.setContactName(trim(contactName));
		vendor.setPhone(trim(phone));
		vendor.setEmail(email);
		vendor.setCategory(category);
		vendor.setPan(trim(pan));
		vendor.setGstin(trim(gstin));
		vendor.setInsuranceExpiry(insuranceExpiry);
		vendor.setRating(rating);
		vendor.setNotes(trim(notes));
	}

	private static String normalizeEmail(String email) {
		return email == null || email.isBlank() ? null : email.trim().toLowerCase();
	}

	private static String trim(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private Map<String, Object> snapshot(Vendor vendor) {
		return AuditService.snapshot(
				"legalName", vendor.getLegalName(),
				"email", vendor.getEmail(),
				"category", vendor.getCategory().name(),
				"kycStatus", vendor.getKycStatus().name(),
				"status", vendor.getStatus().name(),
				"insuranceExpiry", vendor.getInsuranceExpiry() == null ? null
						: vendor.getInsuranceExpiry().toString(),
				"userId", vendor.getUserId() == null ? null : vendor.getUserId().toString());
	}
}
