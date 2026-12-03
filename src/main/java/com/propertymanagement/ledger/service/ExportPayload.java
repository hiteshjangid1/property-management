package com.propertymanagement.ledger.service;

import java.util.List;

/** Rendered rows handed to the file writer; all values are already formatted for display. */
public record ExportPayload(List<String> headers, List<List<String>> rows, String sheetName) {
}
