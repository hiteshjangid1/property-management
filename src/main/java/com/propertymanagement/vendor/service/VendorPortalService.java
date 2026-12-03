package com.propertymanagement.vendor.service;

import com.propertymanagement.maintenance.domain.WorkOrder;
import com.propertymanagement.maintenance.domain.WorkOrderStatus;
import com.propertymanagement.maintenance.repository.WorkOrderRepository;
import com.propertymanagement.maintenance.web.dto.WorkOrderDtos;
import com.propertymanagement.vendor.domain.QuoteStatus;
import com.propertymanagement.vendor.domain.Vendor;
import com.propertymanagement.vendor.domain.VendorInvoiceStatus;
import com.propertymanagement.vendor.repository.VendorInvoiceRepository;
import com.propertymanagement.vendor.repository.VendorQuoteRepository;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Self-service surface for a vendor signed in through the portal. */
@Service
public class VendorPortalService {

	private static final Set<WorkOrderStatus> OPEN = EnumSet.of(WorkOrderStatus.NEW, WorkOrderStatus.TRIAGED,
			WorkOrderStatus.ASSIGNED, WorkOrderStatus.SCHEDULED, WorkOrderStatus.IN_PROGRESS,
			WorkOrderStatus.ON_HOLD);

	private final VendorService vendorService;
	private final VendorQuoteService quoteService;
	private final VendorInvoiceService invoiceService;
	private final VendorQuoteRepository quoteRepository;
	private final VendorInvoiceRepository invoiceRepository;
	private final WorkOrderRepository workOrderRepository;

	public VendorPortalService(VendorService vendorService, VendorQuoteService quoteService,
			VendorInvoiceService invoiceService, VendorQuoteRepository quoteRepository,
			VendorInvoiceRepository invoiceRepository, WorkOrderRepository workOrderRepository) {
		this.vendorService = vendorService;
		this.quoteService = quoteService;
		this.invoiceService = invoiceService;
		this.quoteRepository = quoteRepository;
		this.invoiceRepository = invoiceRepository;
		this.workOrderRepository = workOrderRepository;
	}

	@Transactional(readOnly = true)
	public VendorDtos.VendorPortfolioResponse portfolio(UUID userId) {
		Vendor vendor = vendorService.forUser(userId);
		List<WorkOrder> workOrders = workOrderRepository.findAllByVendorIdOrderByCreatedAtDesc(vendor.getId());
		int open = (int) workOrders.stream().filter(workOrder -> OPEN.contains(workOrder.getStatus())).count();
		int quotes = (int) quoteRepository.findAllByVendorIdOrderByCreatedAtDesc(vendor.getId()).stream()
				.filter(quote -> quote.getStatus() == QuoteStatus.REQUESTED
						|| quote.getStatus() == QuoteStatus.SUBMITTED)
				.count();
		int invoices = (int) invoiceRepository.findAllByVendorIdOrderByInvoiceDateDesc(vendor.getId()).stream()
				.filter(invoice -> invoice.getStatus() == VendorInvoiceStatus.RECEIVED
						|| invoice.getStatus() == VendorInvoiceStatus.APPROVED)
				.count();
		return new VendorDtos.VendorPortfolioResponse(VendorDtos.VendorResponse.from(vendor), open, quotes,
				invoices);
	}

	@Transactional(readOnly = true)
	public List<WorkOrderDtos.WorkOrderResponse> workOrders(UUID userId, WorkOrderStatus status) {
		Vendor vendor = vendorService.forUser(userId);
		return workOrderRepository.findAllByVendorIdOrderByCreatedAtDesc(vendor.getId()).stream()
				.filter(workOrder -> status == null || workOrder.getStatus() == status)
				.map(workOrder -> WorkOrderDtos.WorkOrderResponse.from(workOrder,
						workOrder.isSlaBreached(Instant.now())))
				.toList();
	}

	@Transactional
	public WorkOrderDtos.WorkOrderResponse acceptWorkOrder(UUID userId, UUID workOrderId) {
		WorkOrder workOrder = quoteService.acceptWorkOrder(userId, workOrderId);
		return WorkOrderDtos.WorkOrderResponse.from(workOrder, workOrder.isSlaBreached(Instant.now()));
	}

	@Transactional
	public WorkOrderDtos.WorkOrderResponse declineWorkOrder(UUID userId, UUID workOrderId, String note) {
		WorkOrder workOrder = quoteService.declineWorkOrder(userId, workOrderId, note);
		return WorkOrderDtos.WorkOrderResponse.from(workOrder, workOrder.isSlaBreached(Instant.now()));
	}

	@Transactional(readOnly = true)
	public List<VendorDtos.QuoteResponse> quotes(UUID userId) {
		return quoteService.listForVendor(userId);
	}

	@Transactional
	public VendorDtos.QuoteResponse submitQuote(UUID userId, UUID workOrderId,
			VendorDtos.SubmitQuoteRequest request) {
		return quoteService.submitAsVendor(userId, workOrderId, request);
	}

	@Transactional(readOnly = true)
	public List<VendorDtos.InvoiceResponse> invoices(UUID userId) {
		return invoiceService.listForVendor(userId).stream()
				.map(invoice -> VendorDtos.InvoiceResponse.from(invoice,
						invoiceService.vendorName(invoice.getVendorId())))
				.toList();
	}

	@Transactional
	public VendorDtos.InvoiceResponse submitInvoice(UUID userId, VendorDtos.CreateInvoiceRequest request) {
		var invoice = invoiceService.createAsVendor(userId, request);
		return VendorDtos.InvoiceResponse.from(invoice, invoiceService.vendorName(invoice.getVendorId()));
	}
}
