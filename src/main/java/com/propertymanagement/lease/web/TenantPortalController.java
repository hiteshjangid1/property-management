package com.propertymanagement.lease.web;

import com.propertymanagement.lease.domain.Notice;
import com.propertymanagement.lease.service.TenantPortalService;
import com.propertymanagement.lease.web.dto.LeaseDtos;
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

@RestController
@RequestMapping("/api/v1/portal/leases")
public class TenantPortalController {

	private final TenantPortalService tenantPortalService;

	private final com.propertymanagement.lease.service.LeaseLifecycleService lifecycleService;

	public TenantPortalController(TenantPortalService tenantPortalService,
			com.propertymanagement.lease.service.LeaseLifecycleService lifecycleService) {
		this.tenantPortalService = tenantPortalService;
		this.lifecycleService = lifecycleService;
	}

	@GetMapping("/{leaseId}/renewals")
	public List<com.propertymanagement.lease.web.dto.LifecycleDtos.RenewalResponse> renewals(@PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		tenantPortalService.requireLease(principal.id(), leaseId);
		return lifecycleService.renewals(leaseId).stream()
				.map(com.propertymanagement.lease.web.dto.LifecycleDtos.RenewalResponse::from).toList();
	}

	@PostMapping("/{leaseId}/renewals/{offerId}/respond")
	public com.propertymanagement.lease.web.dto.LifecycleDtos.RenewalResponse respond(@PathVariable UUID leaseId,
			@PathVariable UUID offerId,
			@Valid @RequestBody com.propertymanagement.lease.web.dto.LifecycleDtos.RenewalResponseRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		var lease = tenantPortalService.requireLease(principal.id(), leaseId);
		return com.propertymanagement.lease.web.dto.LifecycleDtos.RenewalResponse.from(
				lifecycleService.respond(lease, offerId, request.accept(), request.note(), principal.id()));
	}

	@GetMapping
	public List<LeaseDtos.TenantLeaseResponse> list(@AuthenticationPrincipal UserPrincipal principal) {
		return tenantPortalService.listLeases(principal);
	}

	@GetMapping("/{leaseId}")
	public LeaseDtos.LeaseDetailResponse get(@PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return tenantPortalService.getLease(leaseId, principal);
	}

	@GetMapping("/{leaseId}/notices")
	public List<LeaseDtos.NoticeResponse> notices(@PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return tenantPortalService.listNotices(leaseId, principal).stream()
				.map(LeaseDtos.NoticeResponse::from)
				.toList();
	}

	@PostMapping("/{leaseId}/notices")
	@ResponseStatus(HttpStatus.CREATED)
	public LeaseDtos.NoticeResponse giveNotice(@PathVariable UUID leaseId,
			@Valid @RequestBody LeaseDtos.NoticeRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Notice notice = tenantPortalService.raiseNotice(leaseId, request, principal);
		return LeaseDtos.NoticeResponse.from(notice);
	}

	@PostMapping("/{leaseId}/notices/{noticeId}/withdraw")
	public LeaseDtos.NoticeResponse withdrawNotice(@PathVariable UUID leaseId,
			@PathVariable UUID noticeId, @AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.NoticeResponse.from(
				tenantPortalService.withdrawNotice(leaseId, noticeId, principal));
	}
}
