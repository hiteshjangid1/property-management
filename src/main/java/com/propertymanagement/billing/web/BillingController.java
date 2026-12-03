package com.propertymanagement.billing.web;

import com.propertymanagement.billing.domain.InvoiceStatus;
import com.propertymanagement.billing.service.CollectionsService;
import com.propertymanagement.billing.service.DepositDispositionService;
import com.propertymanagement.billing.service.DuesService;
import com.propertymanagement.billing.service.ReceiptPdfService;
import com.propertymanagement.billing.service.InvoiceService;
import com.propertymanagement.billing.service.ReceiptService;
import com.propertymanagement.billing.web.dto.BillingDtos;
import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.lease.service.LeaseService;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}")
public class BillingController {

	private final InvoiceService invoiceService;
	private final ReceiptService receiptService;
	private final DuesService duesService;
	private final LeaseService leaseService;
	private final DepositDispositionService dispositionService;
	private final CollectionsService collectionsService;
	private final ReceiptPdfService receiptPdfService;

	public BillingController(InvoiceService invoiceService, ReceiptService receiptService, DuesService duesService,
			LeaseService leaseService, DepositDispositionService dispositionService,
			CollectionsService collectionsService, ReceiptPdfService receiptPdfService) {
		this.dispositionService = dispositionService;
		this.collectionsService = collectionsService;
		this.receiptPdfService = receiptPdfService;
		this.invoiceService = invoiceService;
		this.receiptService = receiptService;
		this.duesService = duesService;
		this.leaseService = leaseService;
	}

	// ---- Runs ----------------------------------------------------------

	@PostMapping("/rent-runs")
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.RentRunResponse rentRun(@PathVariable UUID propertyId,
			@Valid @RequestBody BillingDtos.RentRunRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return invoiceService.rentRun(propertyId, request.period(), principal);
	}

	@PostMapping("/late-fees/apply")
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.LateFeeRunResponse lateFees(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return invoiceService.applyLateFees(propertyId, asOf, principal);
	}

	@GetMapping("/delinquency")
	@PreAuthorize("hasAuthority('billing:read')")
	public BillingDtos.DelinquencyResponse delinquency(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return duesService.delinquency(propertyId, asOf, principal);
	}

	// ---- Invoices ------------------------------------------------------

	@GetMapping("/invoices")
	@PreAuthorize("hasAuthority('billing:read')")
	public PageResponse<BillingDtos.InvoiceResponse> invoices(@PathVariable UUID propertyId,
			@RequestParam(required = false) UUID leaseId,
			@RequestParam(required = false) InvoiceStatus status,
			@PageableDefault(size = 50, sort = "dueOn") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PageResponse.from(invoiceService.list(propertyId, leaseId, status, pageable, principal),
				BillingDtos.InvoiceResponse::from);
	}

	@GetMapping("/invoices/{invoiceId}")
	@PreAuthorize("hasAuthority('billing:read')")
	public BillingDtos.InvoiceDetailResponse invoice(@PathVariable UUID propertyId, @PathVariable UUID invoiceId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return invoiceService.detail(propertyId, invoiceId, principal);
	}

	@PostMapping("/invoices/{invoiceId}/lines/{lineId}/waive")
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.InvoiceDetailResponse waive(@PathVariable UUID propertyId, @PathVariable UUID invoiceId,
			@PathVariable UUID lineId, @Valid @RequestBody BillingDtos.WaiveRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return invoiceService.detail(invoiceService.waive(propertyId, invoiceId, lineId, request, principal));
	}

	@PostMapping("/invoices/{invoiceId}/void")
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.InvoiceResponse voidInvoice(@PathVariable UUID propertyId, @PathVariable UUID invoiceId,
			@Valid @RequestBody BillingDtos.VoidRequest request, @AuthenticationPrincipal UserPrincipal principal) {
		return BillingDtos.InvoiceResponse.from(
				invoiceService.voidInvoice(propertyId, invoiceId, request.reason(), principal));
	}

	@PostMapping("/leases/{leaseId}/invoices")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.InvoiceDetailResponse adhoc(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody BillingDtos.AdhocInvoiceRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return invoiceService.detail(invoiceService.createAdhoc(propertyId, leaseId, request, principal));
	}

	@GetMapping("/leases/{leaseId}/dues")
	@PreAuthorize("hasAuthority('billing:read')")
	public BillingDtos.DuesResponse dues(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		leaseService.get(propertyId, leaseId, principal);
		return duesService.dues(leaseId, asOf);
	}

	// ---- Receipts ------------------------------------------------------

	@PostMapping("/leases/{leaseId}/receipts")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.ReceiptDetailResponse record(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody BillingDtos.ReceiptRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return receiptService.detail(receiptService.record(propertyId, leaseId, request, principal));
	}

	@GetMapping("/receipts")
	@PreAuthorize("hasAuthority('billing:read')")
	public PageResponse<BillingDtos.ReceiptResponse> receipts(@PathVariable UUID propertyId,
			@RequestParam(required = false) UUID leaseId,
			@RequestParam(defaultValue = "false") boolean unapplied,
			@PageableDefault(size = 50, sort = "receivedOn") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PageResponse.from(receiptService.list(propertyId, leaseId, unapplied, pageable, principal),
				BillingDtos.ReceiptResponse::from);
	}

	@GetMapping("/receipts/{receiptId}")
	@PreAuthorize("hasAuthority('billing:read')")
	public BillingDtos.ReceiptDetailResponse receipt(@PathVariable UUID propertyId, @PathVariable UUID receiptId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return receiptService.detail(propertyId, receiptId, principal);
	}

	@PostMapping("/receipts/{receiptId}/apply")
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.ReceiptDetailResponse apply(@PathVariable UUID propertyId, @PathVariable UUID receiptId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return receiptService.detail(receiptService.applyCredit(propertyId, receiptId, principal));
	}

	@PostMapping("/receipts/{receiptId}/bounce")
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.ReceiptDetailResponse bounce(@PathVariable UUID propertyId, @PathVariable UUID receiptId,
			@Valid @RequestBody BillingDtos.BounceRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return receiptService.detail(receiptService.bounce(propertyId, receiptId, request, principal));
	}

	@PostMapping("/receipts/{receiptId}/reverse")
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.ReceiptDetailResponse reverse(@PathVariable UUID propertyId, @PathVariable UUID receiptId,
			@Valid @RequestBody BillingDtos.ReverseRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return receiptService.detail(receiptService.reverse(propertyId, receiptId, request.reason(), principal));
	}

	@PostMapping(value = "/receipts/{receiptId}/proof", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize("hasAuthority('billing:write')")
	public BillingDtos.ReceiptResponse proof(@PathVariable UUID propertyId, @PathVariable UUID receiptId,
			@RequestPart("file") MultipartFile file, @AuthenticationPrincipal UserPrincipal principal) {
		return BillingDtos.ReceiptResponse.from(receiptService.attachProof(propertyId, receiptId, file, principal));
	}

	@GetMapping("/receipts/{receiptId}/suggestions")
	@PreAuthorize("hasAuthority('billing:read')")
	public java.util.List<BillingDtos.MatchSuggestion> suggestions(@PathVariable UUID propertyId,
			@PathVariable UUID receiptId, @AuthenticationPrincipal UserPrincipal principal) {
		return collectionsService.suggestions(propertyId, receiptId, principal);
	}

	@GetMapping(value = "/receipts/{receiptId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
	@PreAuthorize("hasAuthority('billing:read')")
	public org.springframework.http.ResponseEntity<byte[]> receiptPdf(@PathVariable UUID propertyId,
			@PathVariable UUID receiptId, @AuthenticationPrincipal UserPrincipal principal) {
		var receipt = collectionsService.requireForPdf(propertyId, receiptId, principal);
		return pdf(receipt.getReceiptNo(), receiptPdfService.render(receipt));
	}

	@PostMapping("/reminders/rent")
	@PreAuthorize("hasAuthority('billing:write')")
	public CollectionsService.ReminderRunResponse reminders(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return collectionsService.sendRentReminders(propertyId, asOf, principal);
	}

	@GetMapping("/leases/{leaseId}/deposit/disposition")
	@PreAuthorize("hasAuthority('deposit:read')")
	public BillingDtos.DispositionResponse disposition(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return dispositionService.view(leaseService.get(propertyId, leaseId, principal));
	}

	@PostMapping("/leases/{leaseId}/deposit/disposition")
	@PreAuthorize("hasAuthority('deposit:write')")
	public BillingDtos.DispositionResponse dispose(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody BillingDtos.DispositionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return dispositionService.dispose(propertyId, leaseId, request, principal);
	}

	static org.springframework.http.ResponseEntity<byte[]> pdf(String number, byte[] bytes) {
		String disposition = org.springframework.http.ContentDisposition.inline()
				.filename(number.replace('/', '-') + ".pdf", java.nio.charset.StandardCharsets.UTF_8)
				.build().toString();
		return org.springframework.http.ResponseEntity.ok()
				.header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, disposition)
				.contentType(MediaType.APPLICATION_PDF)
				.body(bytes);
	}
}