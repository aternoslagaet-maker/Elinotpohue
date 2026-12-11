package org.example.ronin.serverpackcache;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.regex.Pattern;

public final class HashUtil {
	public static final Pattern SHA1_PATTERN = Pattern.compile("^[0-9a-fA-F]{40}$");

	private HashUtil() {
	}

	public static String sha1Hex(Path file) throws IOException {
		MessageDigest digest = newSha1();

		try (InputStream in = Files.newInputStream(file)) {
			byte[] buffer = new byte[65536];
			int read;

			while ((read = in.read(buffer)) != -1) {
				digest.update(buffer, 0, read);
			}
		}

		return toHex(digest.digest());
	}

	public static String sha1Hex(String value) {
		MessageDigest digest = newSha1();
		digest.update(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		return toHex(digest.digest());
	}

	public static boolean isValidSha1(String value) {
		return value != null && SHA1_PATTERN.matcher(value).matches();
	}

	public static String normalizeSha1(String value) {
		return isValidSha1(value) ? value.toLowerCase(Locale.ROOT) : null;
	}

	public static String toHex(byte[] bytes) {
		StringBuilder builder = new StringBuilder(bytes.length * 2);

		for (byte b : bytes) {
			builder.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
		}

		return builder.toString();
	}

	private static MessageDigest newSha1() {
		try {
			return MessageDigest.getInstance("SHA-1");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-1 not available", e);
		}
	}

	public static MessageDigest newDigest() {
		return newSha1();
	}
}
