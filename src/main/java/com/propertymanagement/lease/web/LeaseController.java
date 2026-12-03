package com.propertymanagement.lease.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.lease.domain.Deposit;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseStatus;
import com.propertymanagement.lease.domain.Notice;
import com.propertymanagement.lease.service.LeaseService;
import com.propertymanagement.lease.web.dto.LeaseDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/leases")
public class LeaseController {

	private final LeaseService leaseService;

	public LeaseController(LeaseService leaseService) {
		this.leaseService = leaseService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('lease:read')")
	public PageResponse<LeaseDtos.LeaseResponse> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) LeaseStatus status,
			@PageableDefault(size = 20, sort = "startOn") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		Page<Lease> page = leaseService.list(propertyId, status, pageable, principal);
		return PageResponse.from(page, LeaseDtos.LeaseResponse::from);
	}

	@GetMapping("/{leaseId}")
	@PreAuthorize("hasAuthority('lease:read')")
	public LeaseDtos.LeaseDetailResponse get(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return leaseService.detail(propertyId, leaseId, principal);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody LeaseDtos.LeaseRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.LeaseResponse.from(leaseService.create(propertyId, request, principal));
	}

	@PutMapping("/{leaseId}")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse update(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody LeaseDtos.LeaseRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.LeaseResponse.from(leaseService.update(propertyId, leaseId, request, principal));
	}

	@PostMapping("/{leaseId}/activate")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse activate(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.LeaseResponse.from(leaseService.activate(propertyId, leaseId, principal));
	}

	@PostMapping("/{leaseId}/cancel")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse cancel(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.LeaseResponse.from(leaseService.cancel(propertyId, leaseId, principal));
	}

	@PostMapping("/{leaseId}/terminate")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse terminate(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody(required = false) LeaseDtos.TerminateRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		String reason = request == null ? null : request.reason();
		return LeaseDtos.LeaseResponse.from(leaseService.terminate(propertyId, leaseId, reason, principal));
	}

	@GetMapping("/{leaseId}/parties")
	@PreAuthorize("hasAuthority('lease:read')")
	public List<LeaseDtos.PartyResponse> parties(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @AuthenticationPrincipal UserPrincipal principal) {
		return leaseService.listParties(propertyId, leaseId, principal);
	}

	@PostMapping("/{leaseId}/parties")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.PartyResponse addParty(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody LeaseDtos.PartyRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return leaseService.addParty(propertyId, leaseId, request, principal);
	}

	@PutMapping("/{leaseId}/parties/{partyId}")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.PartyResponse updateParty(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@PathVariable UUID partyId, @Valid @RequestBody LeaseDtos.PartyRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return leaseService.updateParty(propertyId, leaseId, partyId, request, principal);
	}

	@DeleteMapping("/{leaseId}/parties/{partyId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('lease:write')")
	public void removeParty(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@PathVariable UUID partyId, @AuthenticationPrincipal UserPrincipal principal) {
		leaseService.removeParty(propertyId, leaseId, partyId, principal);
	}

	@PostMapping("/{leaseId}/parties/{partyId}/invite")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.PartyInviteResponse inviteParty(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @PathVariable UUID partyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return leaseService.inviteParty(propertyId, leaseId, partyId, principal);
	}

	@GetMapping("/{leaseId}/deposit")
	@PreAuthorize("hasAuthority('deposit:read')")
	public LeaseDtos.DepositResponse deposit(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		Lease lease = leaseService.get(propertyId, leaseId, principal);
		return leaseService.detail(lease).deposit();
	}

	@PostMapping("/{leaseId}/deposit")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('deposit:write')")
	public LeaseDtos.DepositResponse recordDeposit(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @Valid @RequestBody LeaseDtos.DepositRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Deposit deposit = leaseService.recordDeposit(propertyId, leaseId, request, principal);
		return LeaseDtos.DepositResponse.from(deposit);
	}

	@PostMapping("/{leaseId}/deposit/refund")
	@PreAuthorize("hasAuthority('deposit:write')")
	public LeaseDtos.DepositResponse refundDeposit(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @Valid @RequestBody(required = false) LeaseDtos.RefundRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.DepositResponse.from(leaseService.refundDeposit(propertyId, leaseId,
				request == null ? null : request.reference(), principal));
	}

	@GetMapping("/{leaseId}/notices")
	@PreAuthorize("hasAuthority('lease:read')")
	public List<LeaseDtos.NoticeResponse> notices(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @AuthenticationPrincipal UserPrincipal principal) {
		return leaseService.listNotices(propertyId, leaseId, principal).stream()
				.map(LeaseDtos.NoticeResponse::from)
				.toList();
	}

	@PostMapping("/{leaseId}/notices")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.NoticeResponse createNotice(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @Valid @RequestBody LeaseDtos.NoticeRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Notice notice = leaseService.createNotice(propertyId, leaseId, request, principal);
		return LeaseDtos.NoticeResponse.from(notice);
	}

	@PostMapping("/{leaseId}/notices/{noticeId}/withdraw")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.NoticeResponse withdrawNotice(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @PathVariable UUID noticeId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.NoticeResponse.from(
				leaseService.withdrawNotice(propertyId, leaseId, noticeId, principal));
	}
}
