package com.propertymanagement.common.pdf;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal single-font PDF writer for text documents (receipts, statements). It emits PDF 1.4 with
 * the standard Helvetica fonts, so no font files or third-party libraries are needed. Text is
 * limited to Latin-1; anything else is replaced with '?'. Pages are A4 portrait.
 */
public final class SimplePdf {

	public static final float WIDTH = 595f;
	public static final float HEIGHT = 842f;

	private final List<StringBuilder> pages = new ArrayList<>();
	private StringBuilder current;

	public SimplePdf() {
		newPage();
	}

	public SimplePdf newPage() {
		current = new StringBuilder();
		pages.add(current);
		return this;
	}

	public SimplePdf text(float x, float y, float size, boolean bold, String text) {
		current.append("BT /").append(bold ? "F2" : "F1").append(' ').append(fmt(size)).append(" Tf ")
				.append(fmt(x)).append(' ').append(fmt(y)).append(" Td (").append(escape(text)).append(") Tj ET\n");
		return this;
	}

	/** Right-aligned text, using an average Helvetica glyph width estimate. */
	public SimplePdf textRight(float rightX, float y, float size, boolean bold, String text) {
		float width = text.length() * size * (bold ? 0.56f : 0.52f);
		return text(rightX - width, y, size, bold, text);
	}

	public SimplePdf line(float x1, float y1, float x2, float y2) {
		current.append(fmt(x1)).append(' ').append(fmt(y1)).append(" m ").append(fmt(x2)).append(' ')
				.append(fmt(y2)).append(" l S\n");
		return this;
	}

	public SimplePdf rect(float x, float y, float w, float h) {
		current.append(fmt(x)).append(' ').append(fmt(y)).append(' ').append(fmt(w)).append(' ').append(fmt(h))
				.append(" re S\n");
		return this;
	}

	public byte[] toBytes() {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		List<Integer> offsets = new ArrayList<>();
		write(out, "%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");

		int pageCount = pages.size();
		// Object numbering: 1 catalog, 2 pages, 3 F1, 4 F2, then (page, content) pairs.
		StringBuilder kids = new StringBuilder();
		for (int i = 0; i < pageCount; i++) {
			kids.append(5 + i * 2).append(" 0 R ");
		}
		offsets.add(out.size());
		write(out, "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n");
		offsets.add(out.size());
		write(out, "2 0 obj << /Type /Pages /Kids [" + kids.toString().trim() + "] /Count " + pageCount + " >> endobj\n");
		offsets.add(out.size());
		write(out, "3 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >> endobj\n");
		offsets.add(out.size());
		write(out, "4 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >> endobj\n");
		for (int i = 0; i < pageCount; i++) {
			int pageObj = 5 + i * 2;
			int contentObj = pageObj + 1;
			byte[] stream = pages.get(i).toString().getBytes(StandardCharsets.ISO_8859_1);
			offsets.add(out.size());
			write(out, pageObj + " 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 " + fmt(WIDTH) + " " + fmt(HEIGHT)
					+ "] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + contentObj + " 0 R >> endobj\n");
			offsets.add(out.size());
			write(out, contentObj + " 0 obj << /Length " + stream.length + " >> stream\n");
			out.writeBytes(stream);
			write(out, "\nendstream endobj\n");
		}
		int xref = out.size();
		StringBuilder table = new StringBuilder("xref\n0 " + (offsets.size() + 1) + "\n0000000000 65535 f \n");
		for (int offset : offsets) {
			table.append(String.format("%010d 00000 n \n", offset));
		}
		write(out, table.toString());
		write(out, "trailer << /Size " + (offsets.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
		return out.toByteArray();
	}

	private static void write(ByteArrayOutputStream out, String value) {
		out.writeBytes(value.getBytes(StandardCharsets.ISO_8859_1));
	}

	static String escape(String text) {
		if (text == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder(text.length());
		for (char c : text.toCharArray()) {
			if (c == '(' || c == ')' || c == '\\') {
				sb.append('\\').append(c);
			} else if (c < 32 || c > 255) {
				sb.append('?');
			} else {
				sb.append(c);
			}
		}
		return sb.toString();
	}

	private static String fmt(float value) {
		return value == Math.rint(value) ? Integer.toString((int) value) : String.format(java.util.Locale.ROOT, "%.2f", value);
	}
}
