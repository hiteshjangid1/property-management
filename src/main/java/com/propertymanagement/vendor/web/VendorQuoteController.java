package com.propertymanagement.vendor.web;

import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.service.VendorQuoteService;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1/properties/{propertyId}/work-orders/{workOrderId}/quotes")
public class VendorQuoteController {

	private final VendorQuoteService quoteService;

	public VendorQuoteController(VendorQuoteService quoteService) {
		this.quoteService = quoteService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('workorder:read')")
	public List<VendorDtos.QuoteResponse> list(@PathVariable UUID propertyId,
			@PathVariable UUID workOrderId, @AuthenticationPrincipal UserPrincipal principal) {
		return quoteService.listForWorkOrder(propertyId, workOrderId, principal);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.QuoteResponse request(@PathVariable UUID propertyId, @PathVariable UUID workOrderId,
			@Valid @RequestBody VendorDtos.RequestQuoteRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return quoteService.requestQuote(propertyId, workOrderId, request, principal);
	}

	@PostMapping("/{quoteId}/accept")
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.QuoteResponse accept(@PathVariable UUID propertyId, @PathVariable UUID workOrderId,
			@PathVariable UUID quoteId, @Valid @RequestBody(required = false) VendorDtos.QuoteDecisionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return quoteService.accept(propertyId, workOrderId, quoteId, decision(request), principal);
	}

	@PostMapping("/{quoteId}/decline")
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.QuoteResponse decline(@PathVariable UUID propertyId, @PathVariable UUID workOrderId,
			@PathVariable UUID quoteId, @Valid @RequestBody(required = false) VendorDtos.QuoteDecisionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return quoteService.decline(propertyId, workOrderId, quoteId, decision(request), principal);
	}

	private static VendorDtos.QuoteDecisionRequest decision(VendorDtos.QuoteDecisionRequest request) {
		return request == null ? new VendorDtos.QuoteDecisionRequest(null) : request;
	}
}
