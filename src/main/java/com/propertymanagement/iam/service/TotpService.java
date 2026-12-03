package com.propertymanagement.iam.service;

import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;

@Service
public class TotpService {

	private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
	private static final int TIME_STEP_SECONDS = 30;
	private static final int DIGITS = 6;
	private static final int SECRET_BYTES = 20;
	private static final String ISSUER = "Property Management";

	private final SecureRandom random = new SecureRandom();

	public String generateSecret() {
		byte[] bytes = new byte[SECRET_BYTES];
		random.nextBytes(bytes);
		return base32Encode(bytes);
	}

	public String otpauthUri(String secret, String email) {
		String label = urlEncode(ISSUER + ":" + email);
		return "otpauth://totp/" + label
				+ "?secret=" + secret
				+ "&issuer=" + urlEncode(ISSUER)
				+ "&algorithm=SHA1&digits=" + DIGITS + "&period=" + TIME_STEP_SECONDS;
	}

	public String code(String secret, Instant at) {
		long counter = at.getEpochSecond() / TIME_STEP_SECONDS;
		byte[] hash = hmac(secret, counter);
		int offset = hash[hash.length - 1] & 0x0F;
		int binary = ((hash[offset] & 0x7F) << 24)
				| ((hash[offset + 1] & 0xFF) << 16)
				| ((hash[offset + 2] & 0xFF) << 8)
				| (hash[offset + 3] & 0xFF);
		int otp = binary % 1_000_000;
		return String.format(Locale.ROOT, "%06d", otp);
	}

	public boolean verify(String secret, String code, Instant at) {
		if (secret == null || code == null || !code.matches("\\d{6}")) {
			return false;
		}
		for (long drift = -1; drift <= 1; drift++) {
			Instant candidateTime = at.plusSeconds(drift * TIME_STEP_SECONDS);
			String expected = code(secret, candidateTime);
			if (MessageDigest.isEqual(
					expected.getBytes(StandardCharsets.UTF_8),
					code.getBytes(StandardCharsets.UTF_8))) {
				return true;
			}
		}
		return false;
	}

	private byte[] hmac(String secret, long counter) {
		try {
			Mac mac = Mac.getInstance("HmacSHA1");
			mac.init(new SecretKeySpec(base32Decode(secret), "HmacSHA1"));
			byte[] message = ByteBuffer.allocate(8).putLong(counter).array();
			return mac.doFinal(message);
		} catch (Exception e) {
			throw new IllegalStateException("Unable to compute TOTP", e);
		}
	}

	static String base32Encode(byte[] data) {
		StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
		int buffer = 0;
		int bitsLeft = 0;
		for (byte b : data) {
			buffer = (buffer << 8) | (b & 0xFF);
			bitsLeft += 8;
			while (bitsLeft >= 5) {
				out.append(ALPHABET.charAt((buffer >> (bitsLeft - 5)) & 0x1F));
				bitsLeft -= 5;
			}
		}
		if (bitsLeft > 0) {
			out.append(ALPHABET.charAt((buffer << (5 - bitsLeft)) & 0x1F));
		}
		return out.toString();
	}

	static byte[] base32Decode(String value) {
		String normalized = value.replace("=", "").replace(" ", "").toUpperCase(Locale.ROOT);
		int buffer = 0;
		int bitsLeft = 0;
		byte[] out = new byte[normalized.length() * 5 / 8];
		int index = 0;
		for (int i = 0; i < normalized.length(); i++) {
			int val = ALPHABET.indexOf(normalized.charAt(i));
			if (val < 0) {
				throw new IllegalArgumentException("Invalid base32 character");
			}
			buffer = (buffer << 5) | val;
			bitsLeft += 5;
			if (bitsLeft >= 8) {
				out[index++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
				bitsLeft -= 8;
			}
		}
		return out;
	}

	private String urlEncode(String value) {
		return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}
}
