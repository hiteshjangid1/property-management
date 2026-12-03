package com.propertymanagement.vendor.web;

import com.propertymanagement.maintenance.domain.WorkOrderStatus;
import com.propertymanagement.maintenance.web.dto.WorkOrderDtos;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.service.VendorPortalService;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Vendor self-service. The vendor is resolved from the signed-in user, so no staff role or
 * property scope is required; every lookup is filtered by the linked vendor record.
 */
@RestController
@RequestMapping("/api/v1/portal/vendor")
public class VendorPortalController {

	private final VendorPortalService portalService;

	public VendorPortalController(VendorPortalService portalService) {
		this.portalService = portalService;
	}

	@GetMapping("/portfolio")
	public VendorDtos.VendorPortfolioResponse portfolio(@AuthenticationPrincipal UserPrincipal principal) {
		return portalService.portfolio(principal.id());
	}

	@GetMapping("/work-orders")
	public List<WorkOrderDtos.WorkOrderResponse> workOrders(@AuthenticationPrincipal UserPrincipal principal,
			@RequestParam(required = false) WorkOrderStatus status) {
		return portalService.workOrders(principal.id(), status);
	}

	@PostMapping("/work-orders/{id}/accept")
	public WorkOrderDtos.WorkOrderResponse accept(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable UUID id) {
		return portalService.acceptWorkOrder(principal.id(), id);
	}

	@PostMapping("/work-orders/{id}/decline")
	public WorkOrderDtos.WorkOrderResponse decline(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable UUID id,
			@Valid @RequestBody(required = false) WorkOrderDtos.ActionRequest request) {
		return portalService.declineWorkOrder(principal.id(), id,
				request == null ? null : request.note());
	}

	@GetMapping("/quotes")
	public List<VendorDtos.QuoteResponse> quotes(@AuthenticationPrincipal UserPrincipal principal) {
		return portalService.quotes(principal.id());
	}

	@PostMapping("/work-orders/{id}/quote")
	public VendorDtos.QuoteResponse submitQuote(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable UUID id, @Valid @RequestBody VendorDtos.SubmitQuoteRequest request) {
		return portalService.submitQuote(principal.id(), id, request);
	}

	@GetMapping("/invoices")
	public List<VendorDtos.InvoiceResponse> invoices(@AuthenticationPrincipal UserPrincipal principal) {
		return portalService.invoices(principal.id());
	}

	@PostMapping("/invoices")
	@ResponseStatus(HttpStatus.CREATED)
	public VendorDtos.InvoiceResponse submitInvoice(@AuthenticationPrincipal UserPrincipal principal,
			@Valid @RequestBody VendorDtos.CreateInvoiceRequest request) {
		return portalService.submitInvoice(principal.id(), request);
	}
}
