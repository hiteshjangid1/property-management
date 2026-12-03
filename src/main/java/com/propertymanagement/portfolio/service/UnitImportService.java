package com.propertymanagement.portfolio.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.common.error.BulkValidationException;
import com.propertymanagement.portfolio.domain.Building;
import com.propertymanagement.portfolio.domain.Furnishing;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.domain.UnitStatus;
import com.propertymanagement.portfolio.repository.BuildingRepository;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bulk unit import from CSV: a preview pass reports row-level problems without writing anything,
 * and a commit pass applies every row only when the whole file is clean.
 *
 * <p>Expected headers (case-insensitive, {@code _} ignored): {@code label}, {@code building},
 * {@code beds}, {@code baths}, {@code sqft}, {@code marketRent}, {@code furnishing}, {@code status}.
 * Only {@code label} and {@code marketRent} are mandatory.</p>
 */
@Service
public class UnitImportService {

	private static final int MAX_ROWS = 2000;

	private final UnitRepository unitRepository;
	private final BuildingRepository buildingRepository;
	private final UnitService unitService;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public UnitImportService(UnitRepository unitRepository, BuildingRepository buildingRepository,
			UnitService unitService, PropertyService propertyService, AccessService accessService,
			AuditService auditService) {
		this.unitRepository = unitRepository;
		this.buildingRepository = buildingRepository;
		this.unitService = unitService;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public ImportResult preview(UUID propertyId, MultipartFile file, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return toResult(propertyId, parse(propertyId, file));
	}

	@Transactional
	public ImportResult commit(UUID propertyId, MultipartFile file, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		List<ParsedRow> rows = parse(propertyId, file);
		ImportResult result = toResult(propertyId, rows);
		if (result.invalidRows() > 0) {
			throw new BulkValidationException("UNIT_IMPORT_INVALID",
					"Fix the reported rows before importing", result.rows());
		}
		for (ParsedRow row : rows) {
			unitService.create(propertyId, new UnitService.UnitCommand(
					row.label(), row.buildingId(), row.beds(), row.baths(), row.sqft(),
					row.marketRent(), row.status(), row.furnishing()), principal);
		}
		auditService.record("units.imported", "Property", propertyId, null,
				Map.of("rows", rows.size()));
		return result;
	}

	private List<ParsedRow> parse(UUID propertyId, MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw ApiException.badRequest("UNIT_IMPORT_EMPTY", "Choose a non-empty CSV file");
		}
		Map<String, Building> buildingsByName = new HashMap<>();
		for (Building building : buildingRepository.findAllByPropertyIdOrderByNameAsc(propertyId)) {
			buildingsByName.put(building.getName().trim().toLowerCase(Locale.ROOT), building);
		}
		Set<String> existingLabels = new LinkedHashSet<>();
		for (Unit unit : unitRepository.findAllByPropertyIdOrderByLabelAsc(propertyId)) {
			existingLabels.add(unit.getLabel().trim().toLowerCase(Locale.ROOT));
		}

		List<ParsedRow> rows = new ArrayList<>();
		Set<String> seenLabels = new LinkedHashSet<>();
		try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
				CSVParser parser = CSVFormat.DEFAULT.builder()
						.setHeader()
						.setSkipHeaderRecord(true)
						.setIgnoreHeaderCase(true)
						.setIgnoreEmptyLines(true)
						.setTrim(true)
						.get()
						.parse(reader)) {
			boolean headerRead = false;
			for (CSVRecord record : parser) {
				headerRead = true;
				if (rows.size() >= MAX_ROWS) {
					throw ApiException.badRequest("UNIT_IMPORT_TOO_LARGE",
							"Import at most " + MAX_ROWS + " rows per file");
				}
				rows.add(parseRow(record, buildingsByName, existingLabels, seenLabels));
			}
			if (!headerRead && parser.getHeaderMap().isEmpty()) {
				throw ApiException.badRequest("UNIT_IMPORT_HEADERS",
						"The file must have a header row with at least label and marketRent");
			}
		} catch (IOException ex) {
			throw ApiException.badRequest("UNIT_IMPORT_UNREADABLE", "The CSV file could not be read");
		} catch (IllegalArgumentException ex) {
			throw ApiException.badRequest("UNIT_IMPORT_MALFORMED", "The CSV file is malformed");
		}
		if (rows.isEmpty()) {
			throw ApiException.badRequest("UNIT_IMPORT_EMPTY", "The file has no data rows");
		}
		return rows;
	}

	private ParsedRow parseRow(CSVRecord record, Map<String, Building> buildingsByName,
			Set<String> existingLabels, Set<String> seenLabels) {
		Map<String, String> values = new HashMap<>();
		record.toMap().forEach((key, value) -> values.put(normalizeHeader(key), value));
		List<String> errors = new ArrayList<>();

		String label = blankToNull(values.get("label"));
		if (label == null) {
			errors.add("Label is required");
		} else {
			String key = label.toLowerCase(Locale.ROOT);
			if (!seenLabels.add(key)) {
				errors.add("Duplicate label in this file");
			}
			if (existingLabels.contains(key)) {
				errors.add("Label already exists for this property");
			}
		}

		UUID buildingId = null;
		String buildingName = blankToNull(values.get("building"));
		if (buildingName != null) {
			Building building = buildingsByName.get(buildingName.toLowerCase(Locale.ROOT));
			if (building == null) {
				errors.add("Unknown building: " + buildingName);
			} else {
				buildingId = building.getId();
			}
		}

		Integer beds = parseInt(values.get("beds"), "Beds", errors);
		BigDecimal baths = parseDecimal(values.get("baths"), "Baths", errors);
		Integer sqft = parseInt(values.get("sqft"), "Square feet", errors);
		BigDecimal marketRent = parseDecimal(
				values.containsKey("marketrent") ? values.get("marketrent") : values.get("rent"),
				"Market rent", errors);

		if (beds != null && beds < 0) {
			errors.add("Beds cannot be negative");
		}
		if (baths != null && baths.signum() < 0) {
			errors.add("Baths cannot be negative");
		}
		if (sqft != null && sqft <= 0) {
			errors.add("Square feet must be positive");
		}
		if (marketRent != null && marketRent.signum() <= 0) {
			errors.add("Market rent must be positive");
		}

		Furnishing furnishing = parseEnum(Furnishing.class, values.get("furnishing"),
				"Furnishing", errors, Furnishing.UNFURNISHED);
		UnitStatus status = parseEnum(UnitStatus.class, values.get("status"),
				"Status", errors, UnitStatus.VACANT);

		return new ParsedRow((int) record.getRecordNumber() + 1, label, buildingName, buildingId,
				beds == null ? 0 : beds, baths == null ? BigDecimal.ZERO : baths, sqft,
				marketRent, furnishing, status, List.copyOf(errors));
	}

	private Integer parseInt(String raw, String field, List<String> errors) {
		String value = blankToNull(raw);
		if (value == null) {
			return null;
		}
		try {
			return Integer.valueOf(value.replace(",", ""));
		} catch (NumberFormatException ex) {
			errors.add(field + " must be a whole number");
			return null;
		}
	}

	private BigDecimal parseDecimal(String raw, String field, List<String> errors) {
		String value = blankToNull(raw);
		if (value == null) {
			if ("Market rent".equals(field)) {
				errors.add("Market rent is required");
			}
			return null;
		}
		try {
			return new BigDecimal(value.replace(",", ""));
		} catch (NumberFormatException ex) {
			errors.add(field + " must be a number");
			return null;
		}
	}

	private <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String field,
			List<String> errors, E fallback) {
		String value = blankToNull(raw);
		if (value == null) {
			return fallback;
		}
		try {
			return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			errors.add(field + " must be one of " + String.join(", ",
					java.util.Arrays.stream(type.getEnumConstants()).map(Enum::name).toList()));
			return fallback;
		}
	}

	private String normalizeHeader(String header) {
		return header == null ? "" : header.trim().toLowerCase(Locale.ROOT).replace("_", "");
	}

	private String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private ImportResult toResult(UUID propertyId, List<ParsedRow> rows) {
		List<ImportRow> view = rows.stream()
				.map(row -> new ImportRow(row.line(), row.label(), row.buildingName(), row.beds(),
						row.baths(), row.sqft(), row.marketRent(), row.furnishing(), row.status(),
						row.errors().isEmpty(), row.errors()))
				.toList();
		int invalid = (int) view.stream().filter(row -> !row.valid()).count();
		return new ImportResult(propertyId, view.size(), view.size() - invalid, invalid, view);
	}

	private record ParsedRow(int line, String label, String buildingName, UUID buildingId, Integer beds,
			BigDecimal baths, Integer sqft, BigDecimal marketRent, Furnishing furnishing,
			UnitStatus status, List<String> errors) {
	}

	public record ImportRow(int line, String label, String building, Integer beds, BigDecimal baths,
			Integer sqft, BigDecimal marketRent, Furnishing furnishing, UnitStatus status, boolean valid,
			List<String> errors) {
	}

	public record ImportResult(UUID propertyId, int totalRows, int validRows, int invalidRows,
			List<ImportRow> rows) {
	}
}
