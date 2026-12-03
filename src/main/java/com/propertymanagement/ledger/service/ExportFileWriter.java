package com.propertymanagement.ledger.service;

import com.propertymanagement.common.xlsx.SimpleXlsx;
import com.propertymanagement.ledger.domain.ExportFormat;
import com.propertymanagement.ledger.domain.ExportJob;
import com.propertymanagement.ledger.domain.ExportJobStatus;
import com.propertymanagement.ledger.repository.ExportJobRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

/** Writes a rendered payload to disk and records the job outcome. */
@Service
public class ExportFileWriter {

	private final ExportJobRepository jobRepository;
	private final String storageRoot;

	public ExportFileWriter(ExportJobRepository jobRepository,
			@Value("${app.storage.root:./storage}") String storageRoot) {
		this.jobRepository = jobRepository;
		this.storageRoot = storageRoot;
	}

	@Transactional
	public void write(UUID jobId, ExportPayload payload) {
		ExportJob job = jobRepository.findById(jobId).orElse(null);
		if (job == null) {
			return;
		}
		job.setStatus(ExportJobStatus.RUNNING);
		job.setStartedAt(Instant.now());
		jobRepository.save(job);
		try {
			String extension = job.getFileFormat() == ExportFormat.XLSX ? ".xlsx" : ".csv";
			String fileName = job.getJobType().name().toLowerCase().replace('_', '-') + "-" + jobId + extension;
			Path directory = Path.of(storageRoot, "exports");
			Files.createDirectories(directory);
			Path file = directory.resolve(fileName);
			if (job.getFileFormat() == ExportFormat.XLSX) {
				try (OutputStream output = Files.newOutputStream(file)) {
					SimpleXlsx.write(output, payload.sheetName(), payload.headers(), payload.rows());
				}
			} else {
				try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
						CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT)) {
					printer.printRecord(payload.headers());
					for (var row : payload.rows()) {
						printer.printRecord(row);
					}
				}
			}
			job.setFileName(fileName);
			job.setRowCount(payload.rows().size());
			job.setStatus(ExportJobStatus.COMPLETED);
			job.setFinishedAt(Instant.now());
			job.setError(null);
		} catch (IOException | RuntimeException ex) {
			job.setStatus(ExportJobStatus.FAILED);
			job.setFinishedAt(Instant.now());
			job.setError(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
		}
		jobRepository.save(job);
	}
}
