package com.propertymanagement.vendor.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.maintenance.domain.WorkOrder;
import com.propertymanagement.maintenance.domain.WorkOrderEvent;
import com.propertymanagement.maintenance.domain.WorkOrderStatus;
import com.propertymanagement.maintenance.repository.WorkOrderEventRepository;
import com.propertymanagement.maintenance.repository.WorkOrderRepository;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.service.NotificationService;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.domain.QuoteStatus;
import com.propertymanagement.vendor.domain.Vendor;
import com.propertymanagement.vendor.domain.VendorQuote;
import com.propertymanagement.vendor.repository.VendorQuoteRepository;
import com.propertymanagement.vendor.repository.VendorRepository;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Vendor quotes and the accept/decline handshake around a work order. */
@Service
public class VendorQuoteService {

	private final VendorQuoteRepository quoteRepository;
	private final VendorRepository vendorRepository;
	private final WorkOrderRepository workOrderRepository;
	private final WorkOrderEventRepository eventRepository;
	private final AppUserRepository userRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final NotificationService notificationService;
	private final AuditService auditService;

	public VendorQuoteService(VendorQuoteRepository quoteRepository, VendorRepository vendorRepository,
			WorkOrderRepository workOrderRepository, WorkOrderEventRepository eventRepository,
			AppUserRepository userRepository, PropertyService propertyService, AccessService accessService,
			NotificationService notificationService, AuditService auditService) {
		this.quoteRepository = quoteRepository;
		this.vendorRepository = vendorRepository;
		this.workOrderRepository = workOrderRepository;
		this.eventRepository = eventRepository;
		this.userRepository = userRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.notificationService = notificationService;
		this.auditService = auditService;
	}

	@Transactional
	public VendorDtos.QuoteResponse requestQuote(UUID propertyId, UUID workOrderId,
			VendorDtos.RequestQuoteRequest request, UserPrincipal principal) {
		WorkOrder workOrder = requireWorkOrder(propertyId, workOrderId, principal);
		Vendor vendor = vendorRepository.findByIdAndPropertyId(request.vendorId(), propertyId)
				.filter(Vendor::isActive)
				.orElseThrow(() -> ApiException.badRequest("INVALID_VENDOR",
						"Choose an active vendor at this property"));
		VendorQuote quote = quoteRepository
				.findFirstByWorkOrderIdAndVendorIdOrderByCreatedAtDesc(workOrderId, vendor.getId())
				.filter(existing -> existing.getStatus() == QuoteStatus.REQUESTED
						|| existing.getStatus() == QuoteStatus.SUBMITTED)
				.orElseGet(() -> {
					VendorQuote created = new VendorQuote();
					created.setWorkOrderId(workOrderId);
					created.setVendorId(vendor.getId());
					created.setAmount(BigDecimal.ZERO);
					created.setScope(request.scope());
					created.setStatus(QuoteStatus.REQUESTED);
					return quoteRepository.save(created);
				});
		notifyVendor(vendor, workOrder, NotificationEvent.VENDOR_QUOTE_REQUESTED, Map.of());
		auditService.record("vendor.quote_requested", "VendorQuote", quote.getId(), null,
				Map.of("workOrderId", workOrderId.toString(), "vendorId", vendor.getId().toString()));
		return VendorDtos.QuoteResponse.from(quote, vendor.getLegalName());
	}

	@Transactional(readOnly = true)
	public List<VendorDtos.QuoteResponse> listForWorkOrder(UUID propertyId, UUID workOrderId,
			UserPrincipal principal) {
		requireWorkOrder(propertyId, workOrderId, principal);
		return quoteRepository.findAllByWorkOrderIdOrderByCreatedAtDesc(workOrderId).stream()
				.map(quote -> VendorDtos.QuoteResponse.from(quote, vendorName(quote.getVendorId())))
				.toList();
	}

	@Transactional
	public VendorDtos.QuoteResponse accept(UUID propertyId, UUID workOrderId, UUID quoteId,
			VendorDtos.QuoteDecisionRequest request, UserPrincipal principal) {
		WorkOrder workOrder = requireWorkOrder(propertyId, workOrderId, principal);
		VendorQuote quote = quoteRepository.findById(quoteId)
				.filter(found -> found.getWorkOrderId().equals(workOrderId))
				.orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote not found"));
		if (quote.getStatus() != QuoteStatus.SUBMITTED) {
			throw ApiException.conflict("INVALID_QUOTE_STATE", "Only a submitted quote can be accepted");
		}
		Vendor vendor = vendorRepository.findById(quote.getVendorId())
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		quote.setStatus(QuoteStatus.ACCEPTED);
		quote.setDecidedAt(Instant.now());
		quote.setNote(request.note());
		quoteRepository.save(quote);

		for (VendorQuote other : quoteRepository.findAllByWorkOrderIdAndStatusIn(workOrderId,
				List.of(QuoteStatus.SUBMITTED, QuoteStatus.REQUESTED))) {
			if (!other.getId().equals(quote.getId())) {
				other.setStatus(QuoteStatus.DECLINED);
				other.setDecidedAt(Instant.now());
				quoteRepository.save(other);
			}
		}

		workOrder.setVendorId(vendor.getId());
		workOrder.setVendorName(vendor.getLegalName());
		WorkOrderStatus from = workOrder.getStatus();
		if (from == WorkOrderStatus.TRIAGED) {
			workOrder.setStatus(WorkOrderStatus.ASSIGNED);
		}
		workOrderRepository.save(workOrder);
		record(workOrder, "QUOTE_ACCEPTED", from, workOrder.getStatus(),
				"Quote of " + quote.getAmount() + " accepted from " + vendor.getLegalName(), principal.id());
		notifyVendor(vendor, workOrder, NotificationEvent.VENDOR_WORK_ORDER_ASSIGNED, Map.of());
		auditService.record("vendor.quote_accepted", "VendorQuote", quote.getId(), null,
				Map.of("workOrderId", workOrderId.toString(), "vendorId", vendor.getId().toString(),
						"amount", quote.getAmount()));
		return VendorDtos.QuoteResponse.from(quote, vendor.getLegalName());
	}

	@Transactional
	public VendorDtos.QuoteResponse decline(UUID propertyId, UUID workOrderId, UUID quoteId,
			VendorDtos.QuoteDecisionRequest request, UserPrincipal principal) {
		requireWorkOrder(propertyId, workOrderId, principal);
		VendorQuote quote = quoteRepository.findById(quoteId)
				.filter(found -> found.getWorkOrderId().equals(workOrderId))
				.orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote not found"));
		if (quote.getStatus() == QuoteStatus.ACCEPTED) {
			throw ApiException.conflict("INVALID_QUOTE_STATE", "An accepted quote cannot be declined");
		}
		quote.setStatus(QuoteStatus.DECLINED);
		quote.setDecidedAt(Instant.now());
		quote.setNote(request.note());
		quoteRepository.save(quote);
		auditService.record("vendor.quote_declined", "VendorQuote", quote.getId(), null,
				Map.of("workOrderId", workOrderId.toString()));
		return VendorDtos.QuoteResponse.from(quote, vendorName(quote.getVendorId()));
	}

	@Transactional
	public VendorDtos.QuoteResponse submitAsVendor(UUID userId, UUID workOrderId,
			VendorDtos.SubmitQuoteRequest request) {
		Vendor vendor = vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		WorkOrder workOrder = workOrderRepository.findById(workOrderId)
				.filter(found -> found.getPropertyId().equals(vendor.getPropertyId()))
				.orElseThrow(() -> ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found"));
		boolean offered = vendor.getId().equals(workOrder.getVendorId())
				|| quoteRepository.existsByWorkOrderIdAndVendorIdAndStatusIn(workOrderId, vendor.getId(),
						List.of(QuoteStatus.REQUESTED, QuoteStatus.SUBMITTED));
		if (!offered) {
			throw ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found");
		}
		VendorQuote quote = quoteRepository
				.findFirstByWorkOrderIdAndVendorIdOrderByCreatedAtDesc(workOrderId, vendor.getId())
				.orElseGet(() -> {
					VendorQuote created = new VendorQuote();
					created.setWorkOrderId(workOrderId);
					created.setVendorId(vendor.getId());
					return created;
				});
		if (quote.getStatus() == QuoteStatus.ACCEPTED) {
			throw ApiException.conflict("INVALID_QUOTE_STATE", "This quote has already been accepted");
		}
		quote.setAmount(request.amount());
		quote.setScope(request.scope());
		quote.setNote(request.note());
		quote.setStatus(QuoteStatus.SUBMITTED);
		quote.setSubmittedAt(Instant.now());
		quoteRepository.save(quote);
		notifyStaff(workOrder, NotificationEvent.VENDOR_QUOTE_SUBMITTED,
				Map.of("vendor", vendor.getLegalName(), "amount", money(request.amount())));
		auditService.record("vendor.quote_submitted", "VendorQuote", quote.getId(), null,
				Map.of("workOrderId", workOrderId.toString(), "vendorId", vendor.getId().toString(),
						"amount", request.amount()));
		return VendorDtos.QuoteResponse.from(quote, vendor.getLegalName());
	}

	@Transactional(readOnly = true)
	public List<VendorDtos.QuoteResponse> listForVendor(UUID userId) {
		Vendor vendor = vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		return quoteRepository.findAllByVendorIdOrderByCreatedAtDesc(vendor.getId()).stream()
				.map(quote -> VendorDtos.QuoteResponse.from(quote, vendor.getLegalName()))
				.toList();
	}

	@Transactional
	public VendorDtos.QuoteResponse acceptAsVendor(UUID userId, UUID quoteId) {
		Vendor vendor = vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		VendorQuote quote = quoteRepository.findByIdAndVendorId(quoteId, vendor.getId())
				.orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote not found"));
		WorkOrder workOrder = workOrderRepository.findById(quote.getWorkOrderId())
				.orElseThrow(() -> ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found"));
		if (workOrder.getVendorId() != null && !workOrder.getVendorId().equals(vendor.getId())) {
			throw ApiException.conflict("WORK_ORDER_TAKEN", "This work order is assigned to another vendor");
		}
		workOrder.setVendorId(vendor.getId());
		workOrder.setVendorName(vendor.getLegalName());
		WorkOrderStatus from = workOrder.getStatus();
		if (from == WorkOrderStatus.TRIAGED) {
			workOrder.setStatus(WorkOrderStatus.ASSIGNED);
		}
		workOrderRepository.save(workOrder);
		record(workOrder, "VENDOR_ACCEPTED", from, workOrder.getStatus(),
				"Vendor accepted the work order", userId);
		auditService.record("vendor.work_order_accepted", "WorkOrder", workOrder.getId(), null,
				Map.of("vendorId", vendor.getId().toString()));
		return VendorDtos.QuoteResponse.from(quote, vendor.getLegalName());
	}

	@Transactional
	public WorkOrder acceptWorkOrder(UUID userId, UUID workOrderId) {
		Vendor vendor = vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		WorkOrder workOrder = workOrderRepository.findById(workOrderId)
				.filter(found -> found.getPropertyId().equals(vendor.getPropertyId()))
				.orElseThrow(() -> ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found"));
		if (workOrder.getVendorId() != null && !workOrder.getVendorId().equals(vendor.getId())) {
			throw ApiException.conflict("WORK_ORDER_TAKEN", "This work order is assigned to another vendor");
		}
		if (workOrder.getStatus() == WorkOrderStatus.NEW) {
			throw ApiException.conflict("WORK_ORDER_NOT_READY", "The work order has not been triaged yet");
		}
		workOrder.setVendorId(vendor.getId());
		workOrder.setVendorName(vendor.getLegalName());
		WorkOrderStatus from = workOrder.getStatus();
		if (from == WorkOrderStatus.TRIAGED) {
			workOrder.setStatus(WorkOrderStatus.ASSIGNED);
		}
		workOrderRepository.save(workOrder);
		record(workOrder, "VENDOR_ACCEPTED", from, workOrder.getStatus(),
				"Vendor accepted the work order", userId);
		auditService.record("vendor.work_order_accepted", "WorkOrder", workOrder.getId(), null,
				Map.of("vendorId", vendor.getId().toString()));
		return workOrder;
	}

	@Transactional
	public WorkOrder declineWorkOrder(UUID userId, UUID workOrderId, String note) {
		Vendor vendor = vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		WorkOrder workOrder = workOrderRepository.findById(workOrderId)
				.filter(found -> found.getPropertyId().equals(vendor.getPropertyId()))
				.orElseThrow(() -> ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found"));
		if (!vendor.getId().equals(workOrder.getVendorId())) {
			throw ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found");
		}
		WorkOrderStatus from = workOrder.getStatus();
		workOrder.setVendorId(null);
		workOrder.setVendorName(null);
		if (from == WorkOrderStatus.ASSIGNED) {
			workOrder.setStatus(WorkOrderStatus.TRIAGED);
		}
		workOrderRepository.save(workOrder);
		record(workOrder, "VENDOR_DECLINED", from, workOrder.getStatus(), note, userId);
		auditService.record("vendor.work_order_declined", "WorkOrder", workOrder.getId(), null,
				Map.of("vendorId", vendor.getId().toString()));
		return workOrder;
	}

	@Transactional
	public VendorDtos.QuoteResponse declineAsVendor(UUID userId, UUID quoteId, String note) {
		Vendor vendor = vendorRepository.findByUserId(userId)
				.orElseThrow(() -> ApiException.notFound("VENDOR_NOT_FOUND", "Vendor not found"));
		VendorQuote quote = quoteRepository.findByIdAndVendorId(quoteId, vendor.getId())
				.orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote not found"));
		quote.setStatus(QuoteStatus.DECLINED);
		quote.setDecidedAt(Instant.now());
		quote.setNote(note);
		quoteRepository.save(quote);
		WorkOrder workOrder = workOrderRepository.findById(quote.getWorkOrderId()).orElse(null);
		if (workOrder != null && vendor.getId().equals(workOrder.getVendorId())) {
			workOrder.setVendorId(null);
			workOrder.setVendorName(null);
			if (workOrder.getStatus() == WorkOrderStatus.ASSIGNED) {
				workOrder.setStatus(WorkOrderStatus.TRIAGED);
			}
			workOrderRepository.save(workOrder);
			record(workOrder, "VENDOR_DECLINED", WorkOrderStatus.ASSIGNED, workOrder.getStatus(),
					"Vendor declined the work order", userId);
		}
		auditService.record("vendor.work_order_declined", "VendorQuote", quote.getId(), null,
				Map.of("vendorId", vendor.getId().toString()));
		return VendorDtos.QuoteResponse.from(quote, vendor.getLegalName());
	}

	private WorkOrder requireWorkOrder(UUID propertyId, UUID workOrderId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return workOrderRepository.findByIdAndPropertyId(workOrderId, propertyId)
				.orElseThrow(() -> ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found"));
	}

	private String vendorName(UUID vendorId) {
		return vendorRepository.findById(vendorId).map(Vendor::getLegalName).orElse(null);
	}

	private void record(WorkOrder workOrder, String kind, WorkOrderStatus from, WorkOrderStatus to, String note,
			UUID actorId) {
		WorkOrderEvent event = new WorkOrderEvent();
		event.setWorkOrderId(workOrder.getId());
		event.setKind(kind);
		event.setFromStatus(from);
		event.setToStatus(to);
		event.setNote(note);
		event.setActorUserId(actorId);
		eventRepository.save(event);
	}

	private void notifyVendor(Vendor vendor, WorkOrder workOrder, NotificationEvent event,
			Map<String, ?> extra) {
		if (vendor.getUserId() == null) {
			return;
		}
		Map<String, Object> vars = vars(workOrder);
		vars.putAll(extra);
		notificationService.notify(event, notificationService.user(vendor.getUserId()), vars,
				"Vendor", vendor.getId(), event.name() + ":" + workOrder.getId() + ":" + vendor.getId());
	}

	private void notifyStaff(WorkOrder workOrder, NotificationEvent event, Map<String, ?> extra) {
		List<NotificationService.Recipient> recipients = new ArrayList<>();
		for (String role : List.of("ADMIN", "MANAGER")) {
			for (AppUser user : userRepository.findAllByRoles_CodeAndStatus(role, UserStatus.ACTIVE)) {
				recipients.add(notificationService.fromUser(user));
			}
		}
		Map<String, Object> vars = vars(workOrder);
		vars.putAll(extra);
		notificationService.notify(event, recipients, vars, "WorkOrder", workOrder.getId(),
				event.name() + ":" + workOrder.getId());
	}

	private Map<String, Object> vars(WorkOrder workOrder) {
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("workOrderNo", workOrder.getWorkOrderNo());
		values.put("title", workOrder.getTitle());
		values.put("unit", workOrder.getUnitId() == null ? "the property" : workOrder.getUnitId().toString());
		return values;
	}

	private static String money(BigDecimal value) {
		return value == null ? "0" : value.stripTrailingZeros().toPlainString();
	}
}
