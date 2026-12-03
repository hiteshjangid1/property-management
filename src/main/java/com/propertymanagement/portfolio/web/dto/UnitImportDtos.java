package com.propertymanagement.portfolio.web.dto;

import com.propertymanagement.portfolio.domain.Furnishing;
import com.propertymanagement.portfolio.domain.UnitStatus;
import com.propertymanagement.portfolio.service.UnitImportService;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class UnitImportDtos {

	private UnitImportDtos() {
	}

	public record UnitImportRowResponse(int line, String label, String building, Integer beds,
			BigDecimal baths, Integer sqft, BigDecimal marketRent, Furnishing furnishing,
			UnitStatus status, boolean valid, List<String> errors) {

		public static UnitImportRowResponse from(UnitImportService.ImportRow row) {
			return new UnitImportRowResponse(row.line(), row.label(), row.building(), row.beds(),
					row.baths(), row.sqft(), row.marketRent(), row.furnishing(), row.status(),
					row.valid(), row.errors());
		}
	}

	public record UnitImportResponse(UUID propertyId, int totalRows, int validRows, int invalidRows,
			List<UnitImportRowResponse> rows) {

		public static UnitImportResponse from(UnitImportService.ImportResult result) {
			return new UnitImportResponse(result.propertyId(), result.totalRows(), result.validRows(),
					result.invalidRows(),
					result.rows().stream().map(UnitImportRowResponse::from).toList());
		}
	}
}
