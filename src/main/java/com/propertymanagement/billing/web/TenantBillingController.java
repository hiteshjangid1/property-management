package com.propertymanagement.billing.web;

import com.propertymanagement.billing.repository.InvoiceRepository;
import com.propertymanagement.billing.service.DuesService;
import com.propertymanagement.billing.service.InvoiceService;
import com.propertymanagement.billing.service.ReceiptService;
import com.propertymanagement.billing.web.dto.BillingDtos;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.service.TenantPortalService;
import com.propertymanagement.security.UserPrincipal;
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

/** Tenant self-service billing. Every call re-checks the caller's portal access to the lease. */
@RestController
@RequestMapping("/api/v1/portal/leases/{leaseId}")
public class TenantBillingController {

	private final TenantPortalService tenantPortalService;
	private final InvoiceRepository invoiceRepository;
	private final InvoiceService invoiceService;
	private final ReceiptService receiptService;
	private final DuesService duesService;
	private final com.propertymanagement.billing.service.ReceiptPdfService receiptPdfService;
	private final com.propertymanagement.billing.service.DepositDispositionService dispositionService;

	public TenantBillingController(TenantPortalService tenantPortalService, InvoiceRepository invoiceRepository,
			InvoiceService invoiceService, ReceiptService receiptService, DuesService duesService,
			com.propertymanagement.billing.service.ReceiptPdfService receiptPdfService,
			com.propertymanagement.billing.service.DepositDispositionService dispositionService) {
		this.receiptPdfService = receiptPdfService;
		this.dispositionService = dispositionService;
		this.tenantPortalService = tenantPortalService;
		this.invoiceRepository = invoiceRepository;
		this.invoiceService = invoiceService;
		this.receiptService = receiptService;
		this.duesService = duesService;
	}

	@GetMapping("/dues")
	public BillingDtos.DuesResponse dues(@PathVariable UUID leaseId, @AuthenticationPrincipal UserPrincipal principal) {
		tenantPortalService.requireLease(principal.id(), leaseId);
		return duesService.dues(leaseId, null);
	}

	@GetMapping("/invoices")
	public List<BillingDtos.InvoiceResponse> invoices(@PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		tenantPortalService.requireLease(principal.id(), leaseId);
		return invoiceRepository.findAllByLeaseIdOrderByDueOnDesc(leaseId).stream()
				.map(BillingDtos.InvoiceResponse::from)
				.toList();
	}

	@GetMapping("/invoices/{invoiceId}")
	public BillingDtos.InvoiceDetailResponse invoice(@PathVariable UUID leaseId, @PathVariable UUID invoiceId,
			@AuthenticationPrincipal UserPrincipal principal) {
		Lease lease = tenantPortalService.requireLease(principal.id(), leaseId);
		var invoice = invoiceService.require(lease.getPropertyId(), invoiceId);
		if (!invoice.getLeaseId().equals(leaseId)) {
			throw ApiException.notFound("INVOICE_NOT_FOUND", "Invoice not found");
		}
		return invoiceService.detail(invoice);
	}

	@GetMapping("/receipts")
	public List<BillingDtos.ReceiptResponse> receipts(@PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		tenantPortalService.requireLease(principal.id(), leaseId);
		return receiptService.forLease(leaseId).stream().map(BillingDtos.ReceiptResponse::from).toList();
	}

	@GetMapping("/rent-summary")
	public BillingDtos.RentSummaryResponse rentSummary(@PathVariable UUID leaseId,
			@RequestParam(required = false) Integer fy, @AuthenticationPrincipal UserPrincipal principal) {
		tenantPortalService.requireLease(principal.id(), leaseId);
		return duesService.rentSummary(leaseId, fy);
	}

	@PostMapping("/payments")
	@ResponseStatus(HttpStatus.CREATED)
	public BillingDtos.ReceiptDetailResponse pay(@PathVariable UUID leaseId,
			@Valid @RequestBody BillingDtos.TenantPaymentRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Lease lease = tenantPortalService.requireLease(principal.id(), leaseId);
		return receiptService.detail(receiptService.payOnline(lease, request, principal));
	}

	@GetMapping(value = "/receipts/{receiptId}/pdf", produces = "application/pdf")
	public org.springframework.http.ResponseEntity<byte[]> receiptPdf(@PathVariable UUID leaseId,
			@PathVariable UUID receiptId, @AuthenticationPrincipal UserPrincipal principal) {
		Lease lease = tenantPortalService.requireLease(principal.id(), leaseId);
		var receipt = receiptService.require(lease.getPropertyId(), receiptId);
		com.propertymanagement.billing.service.CollectionsService.requireSameLease(receipt, leaseId);
		return BillingController.pdf(receipt.getReceiptNo(), receiptPdfService.render(receipt));
	}

	@GetMapping("/deposit")
	public BillingDtos.DispositionResponse deposit(@PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return dispositionService.view(tenantPortalService.requireLease(principal.id(), leaseId));
	}
}