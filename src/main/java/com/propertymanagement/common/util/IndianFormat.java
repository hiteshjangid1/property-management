package com.propertymanagement.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Indian digit grouping (1,23,45,678.00) and amount-in-words using lakh and crore. */
public final class IndianFormat {

	private static final String[] ONES = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
			"Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
	private static final String[] TENS = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty",
			"Ninety"};

	private IndianFormat() {
	}

	public static String amount(BigDecimal value) {
		BigDecimal rounded = (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
		boolean negative = rounded.signum() < 0;
		String plain = rounded.abs().toPlainString();
		String whole = plain.substring(0, plain.indexOf('.'));
		String fraction = plain.substring(plain.indexOf('.') + 1);
		StringBuilder grouped = new StringBuilder();
		if (whole.length() <= 3) {
			grouped.append(whole);
		} else {
			String head = whole.substring(0, whole.length() - 3);
			String tail = whole.substring(whole.length() - 3);
			StringBuilder headGrouped = new StringBuilder();
			for (int i = head.length(); i > 0; i -= 2) {
				int start = Math.max(0, i - 2);
				headGrouped.insert(0, head.substring(start, i));
				if (start > 0) {
					headGrouped.insert(0, ',');
				}
			}
			grouped.append(headGrouped).append(',').append(tail);
		}
		return (negative ? "-" : "") + grouped + "." + fraction;
	}

	public static String rupeesInWords(BigDecimal value) {
		BigDecimal rounded = (value == null ? BigDecimal.ZERO : value).abs().setScale(2, RoundingMode.HALF_UP);
		long rupees = rounded.longValue();
		int paise = rounded.remainder(BigDecimal.ONE).movePointRight(2).intValue();
		StringBuilder words = new StringBuilder("Rupees ");
		words.append(rupees == 0 ? "Zero" : words(rupees));
		if (paise > 0) {
			words.append(" and ").append(words(paise)).append(" Paise");
		}
		return words.append(" Only").toString();
	}

	static String words(long number) {
		StringBuilder out = new StringBuilder();
		long crore = number / 10_000_000;
		number %= 10_000_000;
		long lakh = number / 100_000;
		number %= 100_000;
		long thousand = number / 1000;
		number %= 1000;
		long hundred = number / 100;
		long rest = number % 100;
		if (crore > 0) {
			append(out, words(crore) + " Crore");
		}
		if (lakh > 0) {
			append(out, belowHundred(lakh) + " Lakh");
		}
		if (thousand > 0) {
			append(out, belowHundred(thousand) + " Thousand");
		}
		if (hundred > 0) {
			append(out, ONES[(int) hundred] + " Hundred");
		}
		if (rest > 0) {
			append(out, belowHundred(rest));
		}
		return out.toString();
	}

	private static String belowHundred(long n) {
		if (n < 20) {
			return ONES[(int) n];
		}
		return TENS[(int) (n / 10)] + (n % 10 == 0 ? "" : " " + ONES[(int) (n % 10)]);
	}

	private static void append(StringBuilder out, String part) {
		if (!out.isEmpty()) {
			out.append(' ');
		}
		out.append(part);
	}
}
