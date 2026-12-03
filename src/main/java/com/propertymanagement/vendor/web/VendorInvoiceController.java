package com.propertymanagement.vendor.web;

import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.domain.VendorInvoiceStatus;
import com.propertymanagement.vendor.service.VendorInvoiceService;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}")
public class VendorInvoiceController {

	private final VendorInvoiceService invoiceService;

	public VendorInvoiceController(VendorInvoiceService invoiceService) {
		this.invoiceService = invoiceService;
	}

	@GetMapping("/vendor-invoices")
	@PreAuthorize("hasAuthority('finance:read')")
	public List<VendorDtos.InvoiceResponse> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) VendorInvoiceStatus status,
			@AuthenticationPrincipal UserPrincipal principal) {
		return invoiceService.list(propertyId, status, principal).stream()
				.map(invoice -> VendorDtos.InvoiceResponse.from(invoice,
						invoiceService.vendorName(invoice.getVendorId())))
				.toList();
	}

	@PostMapping("/vendors/{vendorId}/invoices")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('finance:write')")
	public VendorDtos.InvoiceResponse create(@PathVariable UUID propertyId, @PathVariable UUID vendorId,
			@Valid @RequestBody VendorDtos.CreateInvoiceRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		var invoice = invoiceService.create(propertyId, vendorId, request, principal);
		return VendorDtos.InvoiceResponse.from(invoice, invoiceService.vendorName(invoice.getVendorId()));
	}

	@PostMapping("/vendor-invoices/{id}/approve")
	@PreAuthorize("hasAuthority('finance:write')")
	public VendorDtos.InvoiceResponse approve(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		var invoice = invoiceService.approve(propertyId, id, principal);
		return VendorDtos.InvoiceResponse.from(invoice, invoiceService.vendorName(invoice.getVendorId()));
	}

	@PostMapping("/vendor-invoices/{id}/pay")
	@PreAuthorize("hasAuthority('finance:write')")
	public VendorDtos.InvoiceResponse pay(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody VendorDtos.PayInvoiceRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		var invoice = invoiceService.pay(propertyId, id, request, principal);
		return VendorDtos.InvoiceResponse.from(invoice, invoiceService.vendorName(invoice.getVendorId()));
	}

	@PostMapping("/vendor-invoices/{id}/cancel")
	@PreAuthorize("hasAuthority('finance:write')")
	public VendorDtos.InvoiceResponse cancel(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		var invoice = invoiceService.cancel(propertyId, id, principal);
		return VendorDtos.InvoiceResponse.from(invoice, invoiceService.vendorName(invoice.getVendorId()));
	}

	@GetMapping("/vendor-payables/aging")
	@PreAuthorize("hasAuthority('finance:read')")
	public VendorDtos.PayableAgingResponse aging(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return invoiceService.aging(propertyId, asOf, principal);
	}
}
