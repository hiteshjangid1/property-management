package com.propertymanagement.common.xlsx;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Minimal dependency-free XLSX writer for single-sheet exports. Cells are written as inline
 * strings so no shared-string table or style part is required.
 */
public final class SimpleXlsx {

	private SimpleXlsx() {
	}

	public static void write(OutputStream output, String sheetName, List<String> headers,
			List<List<String>> rows) throws IOException {
		try (ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
			entry(zip, "[Content_Types].xml", contentTypes());
			entry(zip, "_rels/.rels", rootRels());
			entry(zip, "xl/workbook.xml", workbook(sheetName));
			entry(zip, "xl/_rels/workbook.xml.rels", workbookRels());
			entry(zip, "xl/worksheets/sheet1.xml", sheet(headers, rows));
		}
	}

	private static void entry(ZipOutputStream zip, String name, String content) throws IOException {
		zip.putNextEntry(new ZipEntry(name));
		zip.write(content.getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	private static String contentTypes() {
		return """
				<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
				<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
				  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
				  <Default Extension="xml" ContentType="application/xml"/>
				  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
				  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
				</Types>
				""";
	}

	private static String rootRels() {
		return """
				<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
				<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
				  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
				</Relationships>
				""";
	}

	private static String workbook(String sheetName) {
		return """
				<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
				<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
				          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
				  <sheets><sheet name="%s" sheetId="1" r:id="rId1"/></sheets>
				</workbook>
				""".formatted(escape(sheetName));
	}

	private static String workbookRels() {
		return """
				<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
				<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
				  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
				</Relationships>
				""";
	}

	private static String sheet(List<String> headers, List<List<String>> rows) {
		StringBuilder xml = new StringBuilder();
		xml.append("""
				<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
				<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
				""");
		appendRow(xml, 1, headers);
		int rowNumber = 2;
		for (List<String> row : rows) {
			appendRow(xml, rowNumber++, row);
		}
		xml.append("</sheetData></worksheet>");
		return xml.toString();
	}

	private static void appendRow(StringBuilder xml, int rowNumber, List<String> values) {
		xml.append("<row r=\"").append(rowNumber).append("\">");
		for (int column = 0; column < values.size(); column++) {
			String reference = columnName(column + 1) + rowNumber;
			xml.append("<c r=\"").append(reference).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
					.append(escape(values.get(column))).append("</t></is></c>");
		}
		xml.append("</row>");
	}

	private static String columnName(int index) {
		StringBuilder name = new StringBuilder();
		int value = index;
		while (value > 0) {
			int remainder = (value - 1) % 26;
			name.insert(0, (char) ('A' + remainder));
			value = (value - 1) / 26;
		}
		return name.toString();
	}

	private static String escape(String value) {
		if (value == null) {
			return "";
		}
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
				.replace("\"", "&quot;").replace("'", "&apos;");
	}
}
