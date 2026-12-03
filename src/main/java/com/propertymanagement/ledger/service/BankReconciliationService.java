package com.propertymanagement.ledger.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.ledger.domain.AccountCodes;
import com.propertymanagement.ledger.domain.BankTransaction;
import com.propertymanagement.ledger.domain.BankTransactionStatus;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.JournalLine;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.ledger.repository.BankTransactionRepository;
import com.propertymanagement.ledger.repository.JournalLineRepository;
import com.propertymanagement.ledger.web.dto.BankDtos;
import com.propertymanagement.lease.domain.Deposit;
import com.propertymanagement.lease.domain.DepositStatus;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.repository.DepositRepository;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Imports bank statement lines and matches them to cash/bank journal lines. */
@Service
public class BankReconciliationService {

	private static final LocalDate EARLIEST = LocalDate.of(1970, 1, 1);

	private final BankTransactionRepository transactionRepository;
	private final JournalLineRepository lineRepository;
	private final LeaseRepository leaseRepository;
	private final DepositRepository depositRepository;
	private final LedgerService ledgerService;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public BankReconciliationService(BankTransactionRepository transactionRepository,
			JournalLineRepository lineRepository, LeaseRepository leaseRepository,
			DepositRepository depositRepository, LedgerService ledgerService, PropertyService propertyService,
			AccessService accessService, AuditService auditService) {
		this.transactionRepository = transactionRepository;
		this.lineRepository = lineRepository;
		this.leaseRepository = leaseRepository;
		this.depositRepository = depositRepository;
		this.ledgerService = ledgerService;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional
	public List<BankDtos.TransactionResponse> importTransactions(UUID propertyId, BankDtos.ImportRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		List<BankTransaction> saved = new ArrayList<>();
		for (BankDtos.TransactionRequest line : request.transactions()) {
			if (line.amount() == null || line.amount().signum() == 0) {
				throw ApiException.badRequest("INVALID_BANK_AMOUNT", "Bank transaction amounts cannot be zero");
			}
			String accountCode = line.accountCode() == null || line.accountCode().isBlank()
					? AccountCodes.BANK : line.accountCode().trim();
			requireCashAccount(accountCode);
			BankTransaction transaction = new BankTransaction();
			transaction.setPropertyId(propertyId);
			transaction.setAccountCode(accountCode);
			transaction.setValueDate(line.valueDate());
			transaction.setDescription(line.description().trim());
			transaction.setAmount(LedgerService.money(line.amount()));
			transaction.setReference(line.reference() == null ? null : line.reference().trim());
			transaction.setStatus(BankTransactionStatus.UNMATCHED);
			transactionRepository.save(transaction);
			saved.add(transaction);
		}
		auditService.record("bank.transactions_imported", "Property", propertyId, null,
				Map.of("count", saved.size()));
		return saved.stream().map(BankDtos.TransactionResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public List<BankDtos.TransactionResponse> list(UUID propertyId, BankTransactionStatus status,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		List<BankTransaction> transactions = status == null
				? transactionRepository.findAllByPropertyIdOrderByValueDateDescCreatedAtDesc(propertyId)
				: transactionRepository.findAllByPropertyIdAndStatusOrderByValueDateDescCreatedAtDesc(
						propertyId, status);
		return transactions.stream().map(BankDtos.TransactionResponse::from).toList();
	}

	@Transactional
	public BankDtos.AutoMatchResponse autoMatch(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		List<BankTransaction> transactions = transactionRepository
				.findAllByPropertyIdAndStatusOrderByValueDateDescCreatedAtDesc(propertyId,
						BankTransactionStatus.UNMATCHED);
		Set<UUID> alreadyMatched = transactionRepository
				.findAllByPropertyIdOrderByValueDateDescCreatedAtDesc(propertyId).stream()
				.map(BankTransaction::getMatchedLineId)
				.filter(java.util.Objects::nonNull)
				.collect(Collectors.toCollection(HashSet::new));
		int matched = 0;
		for (BankTransaction transaction : transactions) {
			JournalLine candidate = findCandidate(propertyId, transaction, alreadyMatched);
			if (candidate != null) {
				transaction.setMatchedLineId(candidate.getId());
				transaction.setStatus(BankTransactionStatus.MATCHED);
				transaction.setMatchedAt(java.time.Instant.now());
				transactionRepository.save(transaction);
				alreadyMatched.add(candidate.getId());
				matched++;
			}
		}
		int remaining = (int) transactionRepository.countByPropertyIdAndStatus(propertyId,
				BankTransactionStatus.UNMATCHED);
		auditService.record("bank.auto_matched", "Property", propertyId, null,
				Map.of("matched", matched, "remaining", remaining));
		return new BankDtos.AutoMatchResponse(matched, remaining);
	}

	@Transactional
	public BankDtos.TransactionResponse match(UUID propertyId, UUID transactionId, UUID journalLineId,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		BankTransaction transaction = require(propertyId, transactionId);
		JournalLine line = lineRepository.findById(journalLineId)
				.orElseThrow(() -> ApiException.notFound("JOURNAL_LINE_NOT_FOUND", "Journal line not found"));
		LedgerAccount account = ledgerService.requireAccount(transaction.getAccountCode());
		if (!line.getAccountId().equals(account.getId())) {
			throw ApiException.badRequest("WRONG_ACCOUNT", "The journal line is on a different account");
		}
		if (line.getPropertyId() != null && !line.getPropertyId().equals(propertyId)) {
			throw ApiException.badRequest("WRONG_PROPERTY", "The journal line belongs to another property");
		}
		if (transactionRepository.existsByMatchedLineId(journalLineId)) {
			throw ApiException.conflict("LINE_ALREADY_MATCHED", "That journal line is already reconciled");
		}
		requireAmountMatches(transaction, line);
		transaction.setMatchedLineId(line.getId());
		transaction.setStatus(BankTransactionStatus.MATCHED);
		transaction.setMatchedAt(java.time.Instant.now());
		transactionRepository.save(transaction);
		auditService.record("bank.matched", "BankTransaction", transaction.getId(), null,
				Map.of("journalLineId", line.getId().toString()));
		return BankDtos.TransactionResponse.from(transaction);
	}

	@Transactional
	public BankDtos.TransactionResponse unmatch(UUID propertyId, UUID transactionId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		BankTransaction transaction = require(propertyId, transactionId);
		transaction.setMatchedLineId(null);
		transaction.setStatus(BankTransactionStatus.UNMATCHED);
		transaction.setMatchedAt(null);
		transactionRepository.save(transaction);
		auditService.record("bank.unmatched", "BankTransaction", transaction.getId(), null, Map.of());
		return BankDtos.TransactionResponse.from(transaction);
	}

	@Transactional(readOnly = true)
	public BankDtos.ReconciliationSummary summary(UUID propertyId, String accountCode, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		String code = accountCode == null || accountCode.isBlank() ? AccountCodes.BANK : accountCode;
		List<BankTransaction> transactions = transactionRepository
				.findAllByPropertyIdOrderByValueDateDescCreatedAtDesc(propertyId).stream()
				.filter(transaction -> transaction.getAccountCode().equals(code))
				.toList();
		long matched = transactions.stream()
				.filter(transaction -> transaction.getStatus() == BankTransactionStatus.MATCHED).count();
		long unmatched = transactions.size() - matched;
		BigDecimal statementBalance = transactions.stream().map(BankTransaction::getAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal ledgerBalance = ledgerService.balance(code, EARLIEST, LocalDate.now(), propertyId);
		return new BankDtos.ReconciliationSummary(propertyId, code, matched, unmatched, statementBalance,
				ledgerBalance, statementBalance.subtract(ledgerBalance));
	}

	@Transactional(readOnly = true)
	public BankDtos.DepositReconciliation depositReconciliation(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		List<Lease> leases = leaseRepository.findAllByPropertyId(propertyId);
		List<Deposit> deposits = leases.isEmpty() ? List.of()
				: depositRepository.findAllByLeaseIdIn(leases.stream().map(Lease::getId).toList());
		BigDecimal register = BigDecimal.ZERO;
		for (Deposit deposit : deposits) {
			if (deposit.getStatus() == DepositStatus.HELD) {
				register = register.add(deposit.getAmountHeld());
			} else {
				BigDecimal deductions = deposit.getDeductionsTotal() == null ? BigDecimal.ZERO
						: deposit.getDeductionsTotal();
				BigDecimal refund = deposit.getRefundAmount() == null ? BigDecimal.ZERO
						: deposit.getRefundAmount();
				register = register.add(deposit.getAmountHeld().subtract(deductions).subtract(refund));
			}
		}
		BigDecimal liability = ledgerService.balance(AccountCodes.DEPOSIT_LIABILITY, EARLIEST,
				LocalDate.now(), propertyId);
		BigDecimal bank = ledgerService.balance(AccountCodes.DEPOSIT_BANK, EARLIEST, LocalDate.now(),
				propertyId);
		return new BankDtos.DepositReconciliation(propertyId, liability, register, bank,
				liability.subtract(register), liability.subtract(bank));
	}

	// ---- Helpers -------------------------------------------------------

	private JournalLine findCandidate(UUID propertyId, BankTransaction transaction, Set<UUID> alreadyMatched) {
		LedgerAccount account = ledgerService.requireAccount(transaction.getAccountCode());
		List<JournalEntry> entries = ledgerService.entries(transaction.getValueDate().minusDays(3),
				transaction.getValueDate().plusDays(3), propertyId);
		BigDecimal amount = transaction.getAmount().abs();
		for (JournalLine line : ledgerService.linesFor(entries)) {
			if (!line.getAccountId().equals(account.getId()) || alreadyMatched.contains(line.getId())) {
				continue;
			}
			BigDecimal side = transaction.getAmount().signum() > 0 ? line.getDebit() : line.getCredit();
			if (side.compareTo(amount) == 0) {
				return line;
			}
		}
		return null;
	}

	private void requireAmountMatches(BankTransaction transaction, JournalLine line) {
		BigDecimal amount = transaction.getAmount().abs();
		BigDecimal side = transaction.getAmount().signum() > 0 ? line.getDebit() : line.getCredit();
		if (side.compareTo(amount) != 0) {
			throw ApiException.badRequest("AMOUNT_MISMATCH",
					"The bank amount does not match the journal line");
		}
	}

	private void requireCashAccount(String code) {
		if (!PostingRules.isCashOrBank(code)) {
			throw ApiException.badRequest("NOT_A_BANK_ACCOUNT", code + " is not a cash or bank account");
		}
	}

	private BankTransaction require(UUID propertyId, UUID transactionId) {
		return transactionRepository.findById(transactionId)
				.filter(transaction -> propertyId.equals(transaction.getPropertyId()))
				.orElseThrow(() -> ApiException.notFound("BANK_TRANSACTION_NOT_FOUND",
						"Bank transaction not found"));
	}
}
