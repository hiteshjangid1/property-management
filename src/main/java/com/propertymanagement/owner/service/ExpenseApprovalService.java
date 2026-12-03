package com.propertymanagement.owner.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.service.LedgerService;
import com.propertymanagement.maintenance.domain.BillableTo;
import com.propertymanagement.maintenance.domain.WorkOrder;
import com.propertymanagement.maintenance.repository.WorkOrderRepository;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.service.NotificationService;
import com.propertymanagement.owner.domain.ExpenseApproval;
import com.propertymanagement.owner.domain.ExpenseApprovalStatus;
import com.propertymanagement.owner.repository.ExpenseApprovalRepository;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.portfolio.domain.FeeAgreement;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.domain.Ownership;
import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.repository.FeeAgreementRepository;
import com.propertymanagement.portfolio.repository.OwnerRepository;
import com.propertymanagement.portfolio.repository.OwnershipRepository;
import com.propertymanagement.portfolio.repository.PropertyRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Owner expense approvals. A completed owner-billable work order above the property's approval
 * threshold waits for the owner; below it the spend is approved and posted immediately. Work
 * orders fulfilled by a vendor are expensed from the vendor invoice instead, so the cost is
 * posted only once.
 */
@Service
public class ExpenseApprovalService {

	private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

	private final ExpenseApprovalRepository approvalRepository;
	private final WorkOrderRepository workOrderRepository;
	private final PropertyRepository propertyRepository;
	private final OwnershipRepository ownershipRepository;
	private final FeeAgreementRepository feeAgreementRepository;
	private final OwnerRepository ownerRepository;
	private final LedgerService ledgerService;
	private final NotificationService notificationService;
	private final AccessService accessService;
	private final AuditService auditService;

	public ExpenseApprovalService(ExpenseApprovalRepository approvalRepository,
			WorkOrderRepository workOrderRepository, PropertyRepository propertyRepository,
			OwnershipRepository ownershipRepository, FeeAgreementRepository feeAgreementRepository,
			OwnerRepository ownerRepository, LedgerService ledgerService,
			NotificationService notificationService, AccessService accessService,
			AuditService auditService) {
		this.approvalRepository = approvalRepository;
		this.workOrderRepository = workOrderRepository;
		this.propertyRepository = propertyRepository;
		this.ownershipRepository = ownershipRepository;
		this.feeAgreementRepository = feeAgreementRepository;
		this.ownerRepository = ownerRepository;
		this.ledgerService = ledgerService;
		this.notificationService = notificationService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	/** Called from the work-order completion transaction. */
	@Transactional
	public void onWorkOrderCompleted(WorkOrder workOrder, UUID actorId) {
		if (workOrder.getBillableTo() != BillableTo.OWNER) {
			return;
		}
		// Vendor work is expensed once, when the vendor invoice is approved. Posting the
		// work-order cost here as well would charge the owner twice for the same job.
		if (workOrder.getVendorId() != null) {
			return;
		}
		BigDecimal total = totalCost(workOrder);
		if (total.signum() <= 0 || approvalRepository.existsByWorkOrderId(workOrder.getId())) {
			return;
		}
		LocalDate on = workOrder.getCompletedAt() == null ? LocalDate.now()
				: workOrder.getCompletedAt().atZone(INDIA).toLocalDate();
		UUID ownerId = primaryOwner(workOrder.getPropertyId(), on);
		BigDecimal threshold = threshold(workOrder.getPropertyId(), ownerId, on);

		ExpenseApproval approval = new ExpenseApproval();
		approval.setPropertyId(workOrder.getPropertyId());
		approval.setOwnerId(ownerId);
		approval.setWorkOrderId(workOrder.getId());
		approval.setAmount(total);
		approval.setRequestedAt(Instant.now());
		if (total.compareTo(threshold) > 0) {
			approval.setStatus(ExpenseApprovalStatus.PENDING);
		} else {
			approval.setStatus(ExpenseApprovalStatus.APPROVED);
			approval.setDecidedAt(Instant.now());
			approval.setNote("Auto-approved: at or below the property threshold");
		}
		approvalRepository.save(approval);
		if (approval.getStatus() == ExpenseApprovalStatus.PENDING) {
			auditService.record("expense_approval.requested", "ExpenseApproval", approval.getId(), null,
					Map.of("workOrderId", workOrder.getId().toString(), "amount", total,
							"threshold", threshold));
			notifyOwner(approval, workOrder, total);
		} else {
			auditService.record("expense_approval.auto_approved", "ExpenseApproval", approval.getId(), null,
					Map.of("workOrderId", workOrder.getId().toString(), "amount", total,
							"threshold", threshold));
			postExpense(approval, actorId, on);
		}
	}

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.ExpenseApprovalResponse> list(UUID propertyId, ExpenseApprovalStatus status,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		List<ExpenseApproval> approvals = status == null
				? approvalRepository.findAllByPropertyIdOrderByRequestedAtDesc(propertyId)
				: approvalRepository.findAllByPropertyIdAndStatusOrderByRequestedAtDesc(propertyId, status);
		return responses(approvals);
	}

	@Transactional
	public OwnerPortalDtos.ExpenseApprovalResponse approve(UUID propertyId, UUID id, String note,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		ExpenseApproval approval = require(propertyId, id);
		decide(approval, ExpenseApprovalStatus.APPROVED, principal.id(), note);
		return response(approval);
	}

	@Transactional
	public OwnerPortalDtos.ExpenseApprovalResponse reject(UUID propertyId, UUID id, String note,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		ExpenseApproval approval = require(propertyId, id);
		decide(approval, ExpenseApprovalStatus.REJECTED, principal.id(), note);
		return response(approval);
	}

	@Transactional(readOnly = true)
	public List<OwnerPortalDtos.ExpenseApprovalResponse> listForOwner(UUID ownerId,
			ExpenseApprovalStatus status) {
		List<UUID> propertyIds = ownedPropertyIds(ownerId);
		if (propertyIds.isEmpty()) {
			return List.of();
		}
		List<ExpenseApproval> approvals = (status == null
				? approvalRepository.findAllByPropertyIdInOrderByRequestedAtDesc(propertyIds)
				: approvalRepository.findAllByPropertyIdInAndStatusOrderByRequestedAtDesc(propertyIds, status))
				.stream().filter(approval -> ownerId.equals(approval.getOwnerId())).toList();
		return responses(approvals);
	}

	@Transactional
	public OwnerPortalDtos.ExpenseApprovalResponse decideForOwner(UUID ownerId, UUID id,
			ExpenseApprovalStatus decision, String note) {
		ExpenseApproval approval = approvalRepository.findById(id)
				.filter(found -> ownerId.equals(found.getOwnerId()))
				.orElseThrow(() -> ApiException.notFound("EXPENSE_APPROVAL_NOT_FOUND",
						"Expense approval not found"));
		UUID actorId = null;
		decide(approval, decision, actorId, note);
		return response(approval);
	}

	@Transactional(readOnly = true)
	public int pendingCount(UUID ownerId, Collection<UUID> propertyIds) {
		if (propertyIds.isEmpty()) {
			return 0;
		}
		return (int) approvalRepository.findAllByPropertyIdInAndStatusOrderByRequestedAtDesc(propertyIds,
				ExpenseApprovalStatus.PENDING).stream()
				.filter(approval -> ownerId.equals(approval.getOwnerId())).count();
	}

	public BigDecimal totalCost(WorkOrder workOrder) {
		BigDecimal labour = workOrder.getLabourCost() == null ? BigDecimal.ZERO : workOrder.getLabourCost();
		BigDecimal materials = workOrder.getMaterialsCost() == null
				? BigDecimal.ZERO : workOrder.getMaterialsCost();
		return labour.add(materials);
	}

	// ---- Internals -----------------------------------------------------

	private void notifyOwner(ExpenseApproval approval, WorkOrder workOrder, BigDecimal amount) {
		Owner owner = approval.getOwnerId() == null ? null
				: ownerRepository.findById(approval.getOwnerId()).orElse(null);
		if (owner == null) {
			return;
		}
		String propertyName = propertyRepository.findById(approval.getPropertyId())
				.map(Property::getName).orElse("your property");
		var recipient = new NotificationService.Recipient(owner.getUserId(), owner.getLegalName(),
				owner.getEmail(), owner.getPhone());
		notificationService.notify(NotificationEvent.OWNER_EXPENSE_APPROVAL_REQUESTED,
				List.of(recipient),
				Map.of("amount", amount.stripTrailingZeros().toPlainString(),
						"workOrderNo", workOrder.getWorkOrderNo(), "property", propertyName),
				"ExpenseApproval", approval.getId(), "expense-approval:" + approval.getId());
	}

	private void decide(ExpenseApproval approval, ExpenseApprovalStatus decision, UUID actorId, String note) {
		if (approval.getStatus() != ExpenseApprovalStatus.PENDING) {
			throw ApiException.conflict("EXPENSE_APPROVAL_DECIDED",
					"This expense has already been " + approval.getStatus().name().toLowerCase());
		}
		approval.setStatus(decision);
		approval.setDecidedAt(Instant.now());
		approval.setDecidedBy(actorId);
		approval.setNote(note == null || note.isBlank() ? null : note.trim());
		approvalRepository.save(approval);
		if (decision == ExpenseApprovalStatus.APPROVED) {
			WorkOrder workOrder = workOrderRepository.findById(approval.getWorkOrderId()).orElse(null);
			LocalDate on = workOrder != null && workOrder.getCompletedAt() != null
					? workOrder.getCompletedAt().atZone(INDIA).toLocalDate() : LocalDate.now();
			postExpense(approval, actorId, on);
		}
		auditService.record("expense_approval." + decision.name().toLowerCase(), "ExpenseApproval",
				approval.getId(), null, Map.of("amount", approval.getAmount(),
						"workOrderId", approval.getWorkOrderId().toString()));
	}

	private void postExpense(ExpenseApproval approval, UUID actorId, LocalDate on) {
		WorkOrder workOrder = workOrderRepository.findById(approval.getWorkOrderId()).orElse(null);
		String description = workOrder == null ? "Owner expense"
				: "Maintenance " + workOrder.getWorkOrderNo() + " - " + workOrder.getTitle();
		var entry = ledgerService.post("WORK_ORDER_EXPENSE:" + approval.getWorkOrderId(), "WORK_ORDER",
				approval.getWorkOrderId(), on, description, approval.getPropertyId(), actorId,
				List.of(LedgerService.PostingLine.debit(AccountCodes.MAINTENANCE_EXPENSE,
								approval.getAmount(), description, approval.getPropertyId(), null),
						LedgerService.PostingLine.credit(AccountCodes.BANK, approval.getAmount(),
								description, approval.getPropertyId(), null)));
		approval.setJournalEntryId(entry == null ? null : entry.getId());
		approvalRepository.save(approval);
	}

	private ExpenseApproval require(UUID propertyId, UUID id) {
		return approvalRepository.findByIdAndPropertyId(id, propertyId)
				.orElseThrow(() -> ApiException.notFound("EXPENSE_APPROVAL_NOT_FOUND",
						"Expense approval not found"));
	}

	private List<OwnerPortalDtos.ExpenseApprovalResponse> responses(List<ExpenseApproval> approvals) {
		return approvals.stream().map(this::response).toList();
	}

	private OwnerPortalDtos.ExpenseApprovalResponse response(ExpenseApproval approval) {
		WorkOrder workOrder = workOrderRepository.findById(approval.getWorkOrderId()).orElse(null);
		return OwnerPortalDtos.ExpenseApprovalResponse.from(approval,
				workOrder == null ? null : workOrder.getWorkOrderNo(),
				workOrder == null ? null : workOrder.getTitle());
	}

	private BigDecimal threshold(UUID propertyId, UUID ownerId, LocalDate on) {
		List<FeeAgreement> agreements = feeAgreementRepository.findAllByPropertyIdOrderByEffectiveFromDesc(propertyId);
		List<FeeAgreement> active = agreements.stream().filter(agreement -> agreement.isActiveOn(on)).toList();
		FeeAgreement chosen = active.stream()
				.filter(agreement -> ownerId != null && ownerId.equals(agreement.getOwnerId()))
				.findFirst()
				.orElseGet(() -> active.stream().filter(agreement -> agreement.getOwnerId() == null)
						.findFirst().orElse(null));
		if (chosen != null && chosen.getApprovalThreshold() != null) {
			return chosen.getApprovalThreshold();
		}
		return propertyRepository.findById(propertyId).map(Property::getApprovalThreshold)
				.orElse(BigDecimal.ZERO);
	}

	private UUID primaryOwner(UUID propertyId, LocalDate on) {
		return ownershipRepository.findAllByPropertyIdOrderByEffectiveFromAsc(propertyId).stream()
				.filter(share -> share.isActiveOn(on))
				.max(Comparator.comparing(Ownership::getSharePct))
				.map(Ownership::getOwnerId)
				.orElse(null);
	}

	private List<UUID> ownedPropertyIds(UUID ownerId) {
		LocalDate today = LocalDate.now();
		return ownershipRepository.findAllByOwnerIdOrderByEffectiveFromAsc(ownerId).stream()
				.filter(share -> share.isActiveOn(today))
				.map(Ownership::getPropertyId)
				.distinct()
				.toList();
	}

}
