package com.propertymanagement.ledger.service;

import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.ledger.domain.ExportFormat;
import com.propertymanagement.ledger.domain.ExportJob;
import com.propertymanagement.ledger.domain.ExportJobStatus;
import com.propertymanagement.ledger.domain.JournalEntry;
import com.propertymanagement.ledger.domain.JournalLine;
import com.propertymanagement.ledger.domain.LedgerAccount;
import com.propertymanagement.ledger.repository.ExportJobRepository;
import com.propertymanagement.ledger.web.dto.ExportDtos;
import com.propertymanagement.ledger.web.dto.LedgerDtos;
import com.propertymanagement.ledger.web.dto.ReportDtos;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Creates export jobs, renders report rows and hands the file to the writer. */
@Service
public class ExportJobService {

	private final ExportJobRepository jobRepository;
	private final ExportFileWriter fileWriter;
	private final ReportsService reportsService;
	private final LedgerService ledgerService;
	private final AccessService accessService;
	private final String storageRoot;
	private final boolean async;
	private final ExecutorService executor = Executors.newFixedThreadPool(2, runnable -> {
		Thread thread = new Thread(runnable, "export-writer");
		thread.setDaemon(true);
		return thread;
	});

	public ExportJobService(ExportJobRepository jobRepository, ExportFileWriter fileWriter,
			ReportsService reportsService, LedgerService ledgerService, AccessService accessService,
			@Value("${app.storage.root:./storage}") String storageRoot,
			@Value("${app.exports.async:true}") boolean async) {
		this.jobRepository = jobRepository;
		this.fileWriter = fileWriter;
		this.reportsService = reportsService;
		this.ledgerService = ledgerService;
		this.accessService = accessService;
		this.storageRoot = storageRoot;
		this.async = async;
	}

	@Transactional
	public ExportDtos.Response create(UUID propertyId, ExportDtos.Request request, UserPrincipal principal) {
		if (propertyId != null) {
			accessService.requireProperty(principal, propertyId);
		}
		ExportPayload payload = payload(propertyId, request, principal);
		ExportJob job = new ExportJob();
		job.setJobType(request.type());
		job.setFileFormat(request.format());
		job.setStatus(ExportJobStatus.PENDING);
		job.setPropertyId(propertyId);
		job.setRequestedBy(principal.id());
		jobRepository.save(job);

		if (async) {
			UUID jobId = job.getId();
			Runnable task = () -> fileWriter.write(jobId, payload);
			if (TransactionSynchronizationManager.isSynchronizationActive()) {
				TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
					@Override
					public void afterCommit() {
						executor.execute(task);
					}
				});
			} else {
				executor.execute(task);
			}
		} else {
			fileWriter.write(job.getId(), payload);
		}
		return ExportDtos.Response.from(jobRepository.findById(job.getId()).orElse(job));
	}

	@Transactional(readOnly = true)
	public Page<ExportDtos.Response> list(Pageable pageable, UserPrincipal principal) {
		Page<ExportJob> jobs = principal.isAdmin()
				? jobRepository.findAllByOrderByCreatedAtDesc(pageable)
				: jobRepository.findAllByRequestedByOrderByCreatedAtDesc(principal.id(), pageable);
		return jobs.map(ExportDtos.Response::from);
	}

	@Transactional(readOnly = true)
	public ExportDtos.Response detail(UUID jobId, UserPrincipal principal) {
		return ExportDtos.Response.from(require(jobId, principal));
	}

	@Transactional(readOnly = true)
	public ExportDtos.Download download(UUID jobId, UserPrincipal principal) {
		ExportJob job = require(jobId, principal);
		if (job.getStatus() != ExportJobStatus.COMPLETED || job.getFileName() == null) {
			throw ApiException.conflict("EXPORT_NOT_READY", "The export is not ready for download");
		}
		Path file = Path.of(storageRoot, "exports", job.getFileName());
		try {
			byte[] content = Files.readAllBytes(file);
			String contentType = job.getFileFormat() == ExportFormat.XLSX
					? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
					: "text/csv";
			return new ExportDtos.Download(job.getFileName(), contentType, content);
		} catch (java.io.IOException ex) {
			throw ApiException.notFound("EXPORT_FILE_MISSING", "The export file is no longer available");
		}
	}

	// ---- Payload builders ---------------------------------------------

	private ExportPayload payload(UUID propertyId, ExportDtos.Request request, UserPrincipal principal) {
		LocalDate from = request.from() == null ? defaultFrom() : request.from();
		LocalDate to = request.to() == null ? LocalDate.now() : request.to();
		return switch (request.type()) {
			case RENT_ROLL -> rentRoll(propertyId, to, principal);
			case DEPOSIT_REGISTER -> depositRegister(propertyId, to, principal);
			case AGING -> aging(propertyId, to, principal);
			case CASH_BOOK -> cashBook(propertyId, from, to, principal);
			case JOURNAL -> journal(propertyId, from, to);
			case TRIAL_BALANCE -> trialBalance(propertyId, from, to, principal);
			case TDS_REGISTER -> tds(propertyId, request.financialYear(), principal);
		};
	}

	private ExportPayload rentRoll(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		requireProperty(propertyId);
		ReportDtos.RentRollResponse report = reportsService.rentRoll(propertyId, asOf, principal);
		List<List<String>> rows = report.rows().stream()
				.map(row -> List.of(text(row.unitLabel()), text(row.tenantName()), text(row.status()),
						text(row.startOn()), text(row.endOn()), money(row.monthlyRent()),
						money(row.monthlyMaintenance()), money(row.invoiceBalance()), money(row.creditBalance())))
				.toList();
		return new ExportPayload(List.of("Unit", "Tenant", "Status", "Start", "End", "Monthly rent",
				"Maintenance", "Invoice balance", "Credit"), rows, "Rent Roll");
	}

	private ExportPayload depositRegister(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		requireProperty(propertyId);
		ReportDtos.DepositRegisterResponse report = reportsService.depositRegister(propertyId, asOf, principal);
		List<List<String>> rows = report.rows().stream()
				.map(row -> List.of(text(row.unitLabel()), text(row.tenantName()), money(row.amountHeld()),
						money(row.deductions()), money(row.refundAmount()), text(row.status()),
						text(row.receivedOn()), text(row.refundedOn()), text(row.reference())))
				.toList();
		return new ExportPayload(List.of("Unit", "Tenant", "Held", "Deductions", "Refund", "Status",
				"Received", "Refunded", "Reference"), rows, "Deposit Register");
	}

	private ExportPayload aging(UUID propertyId, LocalDate asOf, UserPrincipal principal) {
		requireProperty(propertyId);
		ReportDtos.AgingResponse report = reportsService.aging(propertyId, asOf, principal);
		List<List<String>> rows = report.rows().stream()
				.map(row -> List.of(text(row.invoiceNo()), text(row.unitLabel()), text(row.tenantName()),
						text(row.dueOn()), String.valueOf(row.daysOverdue()), text(row.bucket()),
						money(row.total()), money(row.paid()), money(row.balance())))
				.toList();
		return new ExportPayload(List.of("Invoice", "Unit", "Tenant", "Due", "Days overdue", "Bucket",
				"Total", "Paid", "Balance"), rows, "Aging");
	}

	private ExportPayload cashBook(UUID propertyId, LocalDate from, LocalDate to, UserPrincipal principal) {
		requireProperty(propertyId);
		ReportDtos.CashBookResponse report = reportsService.cashBook(propertyId, from, to, principal);
		List<List<String>> rows = report.rows().stream()
				.map(row -> List.of(text(row.entryNo()), text(row.entryDate()), text(row.accountCode()),
						text(row.accountName()), text(row.description()), money(row.debit()), money(row.credit()),
						money(row.balance())))
				.toList();
		return new ExportPayload(List.of("Entry", "Date", "Account", "Account name", "Description", "In",
				"Out", "Balance"), rows, "Cash Book");
	}

	private ExportPayload journal(UUID propertyId, LocalDate from, LocalDate to) {
		List<JournalEntry> entries = ledgerService.entries(from, to, propertyId);
		List<JournalLine> lines = ledgerService.linesFor(entries);
		Map<UUID, LedgerAccount> accounts = ledgerService.accountsById(lines);
		Map<UUID, JournalEntry> entryById = entries.stream()
				.collect(java.util.stream.Collectors.toMap(JournalEntry::getId, entry -> entry));
		List<List<String>> rows = lines.stream()
				.map(line -> {
					JournalEntry entry = entryById.get(line.getEntryId());
					LedgerAccount account = accounts.get(line.getAccountId());
					return List.of(text(entry.getEntryNo()), text(entry.getEntryDate()), text(account.getCode()),
							text(account.getName()), text(line.getDescription()), money(line.getDebit()),
							money(line.getCredit()), text(entry.getSourceType()));
				})
				.toList();
		return new ExportPayload(List.of("Entry", "Date", "Account", "Account name", "Description", "Debit",
				"Credit", "Source"), rows, "Journal");
	}

	private ExportPayload trialBalance(UUID propertyId, LocalDate from, LocalDate to, UserPrincipal principal) {
		LedgerDtos.TrialBalanceResponse report = ledgerService.trialBalance(from, to, propertyId, principal);
		List<List<String>> rows = report.rows().stream()
				.map(row -> List.of(text(row.accountCode()), text(row.accountName()), text(row.type()),
						money(row.debit()), money(row.credit()), money(row.balance())))
				.toList();
		return new ExportPayload(List.of("Account", "Name", "Type", "Debit", "Credit", "Balance"), rows,
				"Trial Balance");
	}

	private ExportPayload tds(UUID propertyId, String financialYear, UserPrincipal principal) {
		requireProperty(propertyId);
		ReportDtos.TdsRegisterResponse report = reportsService.tdsRegister(propertyId, financialYear, principal);
		List<List<String>> rows = report.rows().stream()
				.map(row -> List.of(text(row.receiptNo()), text(row.unitLabel()), text(row.tenantName()),
						text(row.receivedOn()), money(row.amount()), text(row.reference())))
				.toList();
		return new ExportPayload(List.of("Receipt", "Unit", "Tenant", "Received", "TDS", "Certificate"),
				rows, "TDS Register");
	}

	private ExportJob require(UUID jobId, UserPrincipal principal) {
		ExportJob job = jobRepository.findById(jobId)
				.orElseThrow(() -> ApiException.notFound("EXPORT_NOT_FOUND", "Export job not found"));
		if (!principal.isAdmin() && !principal.id().equals(job.getRequestedBy())) {
			throw ApiException.notFound("EXPORT_NOT_FOUND", "Export job not found");
		}
		if (job.getPropertyId() != null) {
			accessService.requireProperty(principal, job.getPropertyId());
		}
		return job;
	}

	private static void requireProperty(UUID propertyId) {
		if (propertyId == null) {
			throw ApiException.badRequest("PROPERTY_REQUIRED", "This export needs a property");
		}
	}

	private static LocalDate defaultFrom() {
		LocalDate today = LocalDate.now();
		int startYear = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
		return LocalDate.of(startYear, 4, 1);
	}

	private static String text(Object value) {
		return value == null ? "" : value.toString();
	}

	private static String money(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP).toPlainString();
	}
}
