package org.example.ronin.serverpackcache;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Delta download for servers that keep one permanent pack URL
 * (e.g. http://static.astrummc.net/files/rp/resourcepack.zip): the file behind
 * the URL changes but the address never does, so a full re-download costs the
 * whole pack size every check. With HTTP Range support the new zip is rebuilt
 * locally: its central directory is fetched, entries whose CRC/size match the
 * cached base are copied from the base file, and only the changed/new entries
 * are downloaded. Any unsupported case falls back to a plain full download.
 */
public final class DeltaDownloader {
	private DeltaDownloader() {
	}

	/** Streams every entry of a zip verifying it can be read end to end (CRC). */
	public static boolean fullyValid(Path file) {
		if (file == null || !java.nio.file.Files.isRegularFile(file)) {
			return false;
		}

		try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
			if (zip.size() == 0) {
				return false;
			}

			java.util.Enumeration<? extends java.util.zip.ZipEntry> enumeration = zip.entries();
			byte[] buffer = new byte[1 << 16];

			while (enumeration.hasMoreElements()) {
				java.util.zip.ZipEntry entry = enumeration.nextElement();

				if (entry.isDirectory()) {
					continue;
				}

				try (InputStream in = zip.getInputStream(entry)) {
					boolean png = entry.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".png");

					if (png && !readPngSignature(in)) {
						ElinotpohueLogger.LOGGER.warn("Cached pack entry {} has a broken PNG signature", entry.getName());
						return false;
					}

					while (in.read(buffer) >= 0) {
					}
				} catch (IOException e) {
					ElinotpohueLogger.LOGGER.warn("Cached pack entry {} is corrupt", entry.getName(), e);
					return false;
				}
			}

			return true;
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Cached pack is not a readable zip", e);
			return false;
		}
	}

	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

	private static boolean readPngSignature(InputStream in) throws IOException {
		byte[] header = new byte[8];
		int read = 0;

		while (read < header.length) {
			int chunk = in.read(header, read, header.length - read);

			if (chunk < 0) {
				return false;
			}

			read += chunk;
		}

		for (int i = 0; i < header.length; i++) {
			if (header[i] != PNG_SIGNATURE[i]) {
				return false;
			}
		}

		return true;
	}

	public static boolean downloadDelta(String url, Path baseZip, Path target) throws Exception {
		if (baseZip == null || !Files.isRegularFile(baseZip) || Files.size(baseZip) == 0) {
			return false;
		}

		long total = probeTotalSize(url);

		if (total <= 0) {
			return false;
		}

		byte[] eocd = fetchRange(url, total - Math.min(total, 66_000), total - 1);
		long[] eocdInfo = findEocd(eocd, total);

		if (eocdInfo == null) {
			return false;
		}

		int entryCount = (int) eocdInfo[0];
		long cdOffset = eocdInfo[1];
		long cdSize = eocdInfo[2];

		if (entryCount <= 0 || entryCount > 0xFFFF || cdOffset <= 0 || cdSize <= 0
			|| cdOffset + cdSize > total || cdOffset == 0xFFFFFFFFL) {
			return false;
		}

		byte[] cd = fetchRange(url, cdOffset, cdOffset + cdSize - 1);
		List<CdEntry> newEntries = parseCentralDirectory(cd, entryCount);

		if (newEntries == null || newEntries.size() != entryCount) {
			return false;
		}

		Map<String, CdEntry> baseEntries = readBaseCentralDirectory(baseZip);

		if (baseEntries.isEmpty()) {
			return false;
		}

		return writeReconstructed(url, baseZip, target, total, cd, newEntries, baseEntries, entryCount, cdSize);
	}

	private static boolean writeReconstructed(String url, Path baseZip, Path target, long total, byte[] cd,
			List<CdEntry> newEntries, Map<String, CdEntry> baseEntries, int entryCount, long cdSize) throws Exception {
		Path temp = Files.createTempFile("elinotpohue-delta", ".zip");
		boolean success = false;

		try {
			success = reconstruct(url, baseZip, temp, total, cd, newEntries, baseEntries, entryCount, cdSize);

			if (success) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}

			return success;
		} finally {
			if (!success) {
				Files.deleteIfExists(temp);
			}
		}
	}

	private static boolean reconstruct(String url, Path baseZip, Path temp, long total, byte[] cd,
			List<CdEntry> newEntries, Map<String, CdEntry> baseEntries, int entryCount, long cdSize) throws Exception {
		long written = 0;
		int copiedFromBase = 0;
		int fetched = 0;
		long fetchedBytes = 0;

		try (OutputStream out = Files.newOutputStream(temp)) {
			Map<String, Long> newOffsets = new LinkedHashMap<>();

			for (CdEntry entry : newEntries) {
				CdEntry base = baseEntries.get(entry.name);
				byte[] segment;

				if (base != null && base.crc == entry.crc && base.compressedSize == entry.compressedSize
					&& base.method == entry.method && (base.flags & 0x08) == (entry.flags & 0x08)) {
					segment = baseSegment(baseZip, base);

					if (segment == null) {
						return false;
					}

					copiedFromBase++;
				} else {
					segment = fetchSegment(url, entry);
					fetched++;
					fetchedBytes += segment.length;
				}

				if (written + segment.length > 0xFFFFFFFFL) {
					return false;
				}

				newOffsets.put(entry.name, written);
				out.write(segment);
				written += segment.length;
			}

			long cdOffsetNew = written;

			if (cdOffsetNew > 0xFFFFFFFFL || cdOffsetNew + cdSize > 0xFFFFFFFFL) {
				return false;
			}

			byte[] patched = patchCentralDirectory(cd, newEntries, newOffsets);

			if (patched == null) {
				return false;
			}

			out.write(patched);
			out.write(eocdRecord(entryCount, cdSize, cdOffsetNew));
			written = written + cdSize + 22;
		}

		if (written >= total) {
			return false;
		}

		if (!validateZip(temp, newEntries)) {
			ElinotpohueLogger.LOGGER.warn("Delta-reconstructed pack failed validation, falling back to full download");
			return false;
		}

		ElinotpohueLogger.LOGGER.info(
			"Delta pack download: {} entries reused from cache, {} fetched ({} KB instead of {} KB)",
			copiedFromBase, fetched, fetchedBytes / 1024, total / 1024);
		return true;
	}

	/**
	 * Definitive integrity gate for a reconstructed zip: reopens it, checks the
	 * entry count and streams every entry comparing CRC32 against the server's
	 * central directory. Any reconstruction bug therefore results in a fallback
	 * to a full download instead of a silently broken pack.
	 */
	private static boolean validateZip(Path file, List<CdEntry> expected) {
		Map<String, Long> expectedCrc = new LinkedHashMap<>();

		for (CdEntry entry : expected) {
			expectedCrc.put(entry.name, entry.crc);
		}

		try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
			if (zip.size() != expected.size()) {
				ElinotpohueLogger.LOGGER.warn("Zip entry count mismatch: {} vs expected {}", zip.size(), expected.size());
				return false;
			}

			java.util.Enumeration<? extends java.util.zip.ZipEntry> enumeration = zip.entries();
			java.util.zip.CRC32 crc = new java.util.zip.CRC32();
			byte[] buffer = new byte[1 << 16];

			while (enumeration.hasMoreElements()) {
				java.util.zip.ZipEntry entry = enumeration.nextElement();

				if (entry.isDirectory()) {
					continue;
				}

				Long want = expectedCrc.get(entry.getName());

				if (want == null) {
					ElinotpohueLogger.LOGGER.warn("Reconstructed zip has unexpected entry {}", entry.getName());
					return false;
				}

				crc.reset();

				try (InputStream in = zip.getInputStream(entry)) {
					int read;

					while ((read = in.read(buffer)) >= 0) {
						crc.update(buffer, 0, read);
					}
				} catch (IOException e) {
					ElinotpohueLogger.LOGGER.warn("Failed to read entry {} from reconstructed zip", entry.getName(), e);
					return false;
				}

				if (crc.getValue() != want) {
					ElinotpohueLogger.LOGGER.warn("CRC mismatch for {} in reconstructed zip", entry.getName());
					return false;
				}
			}

			return true;
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Reconstructed zip is not readable", e);
			return false;
		}
	}

	private static long probeTotalSize(String url) throws IOException {
		HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
		connection.setInstanceFollowRedirects(true);
		connection.setConnectTimeout(15000);
		connection.setReadTimeout(30000);
		connection.setRequestProperty("User-Agent", "Minecraft/Elinotpohue");
		connection.setRequestProperty("Range", "bytes=0-0");

		try {
			int status = connection.getResponseCode();

			if (status != 206) {
				return -1;
			}

			String contentRange = connection.getHeaderField("Content-Range");

			if (contentRange == null || !contentRange.startsWith("bytes ")) {
				return -1;
			}

			int slash = contentRange.lastIndexOf('/');

			if (slash < 0) {
				return -1;
			}

			try {
				return Long.parseLong(contentRange.substring(slash + 1).trim());
			} catch (NumberFormatException e) {
				return -1;
			}
		} finally {
			connection.disconnect();
		}
	}

	private static byte[] fetchRange(String url, long start, long endInclusive) throws IOException {
		HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
		connection.setInstanceFollowRedirects(true);
		connection.setConnectTimeout(15000);
		connection.setReadTimeout(60000);
		connection.setRequestProperty("User-Agent", "Minecraft/Elinotpohue");
		connection.setRequestProperty("Range", "bytes=" + start + "-" + endInclusive);

		int status = connection.getResponseCode();

		if (status != 206) {
			throw new IOException("Range request returned HTTP " + status + " for " + url);
		}

		try (InputStream input = connection.getInputStream()) {
			ByteArrayOutputStream buffer = new ByteArrayOutputStream(1 << 16);
			byte[] chunk = new byte[1 << 16];
			int read;

			while ((read = input.read(chunk)) >= 0) {
				buffer.write(chunk, 0, read);
			}

			byte[] data = buffer.toByteArray();

			if (data.length != (int) (endInclusive - start + 1)) {
				throw new IOException("Short range read: expected " + (endInclusive - start + 1) + " got " + data.length);
			}

			return data;
		} finally {
			connection.disconnect();
		}
	}

	private static long[] findEocd(byte[] tail, long total) {
		for (int i = tail.length - 22; i >= Math.max(0, tail.length - 66_000 - 22); i--) {
			if (u32(tail, i) == 0x06054b50L && i + 22 <= tail.length) {
				int entryCount = u16(tail, i + 10);
				long cdSize = u32(tail, i + 12);
				long cdOffset = u32(tail, i + 16);
				long eocdFileOffset = total - tail.length + i;
				long expected = eocdFileOffset - cdSize;

				if (cdOffset == expected || cdOffset == 0xFFFFFFFFL) {
					return new long[]{entryCount, cdOffset, cdSize};
				}
			}
		}

		return null;
	}

	private record CdEntry(String name, long crc, long compressedSize, long uncompressedSize, int method,
			int flags, long localHeaderOffset, int cdRecordStart) {
	}

	private static List<CdEntry> parseCentralDirectory(byte[] cd, int entryCount) {
		List<CdEntry> entries = new ArrayList<>(entryCount);
		int pos = 0;

		for (int i = 0; i < entryCount; i++) {
			if (pos + 46 > cd.length || u32(cd, pos) != 0x02014b50L) {
				return null;
			}

			int flags = u16(cd, pos + 8);
			int method = u16(cd, pos + 10);
			long crc = u32(cd, pos + 16);
			long csize = u32(cd, pos + 20);
			long usize = u32(cd, pos + 24);
			int nameLen = u16(cd, pos + 28);
			int extraLen = u16(cd, pos + 30);
			int commentLen = u16(cd, pos + 32);
			long localOffset = u32(cd, pos + 42);

			if (pos + 46 + nameLen > cd.length) {
				return null;
			}

			String name = new String(cd, pos + 46, nameLen, StandardCharsets.UTF_8);
			entries.add(new CdEntry(name, crc, csize, usize, method, flags, localOffset, pos));

			if (csize == 0xFFFFFFFFL || usize == 0xFFFFFFFFL || localOffset == 0xFFFFFFFFL || crc == 0xFFFFFFFFL) {
				return null;
			}

			pos += 46 + nameLen + extraLen + commentLen;
		}

		return entries;
	}

	private static Map<String, CdEntry> readBaseCentralDirectory(Path baseZip) throws IOException {
		Map<String, CdEntry> entries = new LinkedHashMap<>();

		try (RandomAccessFile file = new RandomAccessFile(baseZip.toFile(), "r")) {
			long size = file.length();

			if (size < 22) {
				return entries;
			}

			int tailLen = (int) Math.min(size, 66_000 + 22);
			byte[] tail = new byte[tailLen];
			file.seek(size - tailLen);
			file.readFully(tail);

			long[] eocd = findEocd(tail, size);

			if (eocd == null || eocd[1] == 0xFFFFFFFFL) {
				return entries;
			}

			int entryCount = (int) eocd[0];
			long cdOffset = eocd[1];
			long cdSize = eocd[2];

			if (cdOffset < 0 || cdOffset + cdSize > size || cdSize > 0x4000_0000L) {
				return entries;
			}

			byte[] cd = new byte[(int) cdSize];
			file.seek(cdOffset);
			file.readFully(cd);
			List<CdEntry> parsed = parseCentralDirectory(cd, entryCount);

			if (parsed == null) {
				return entries;
			}

			for (CdEntry entry : parsed) {
				entries.putIfAbsent(entry.name, entry);
			}
		}

		return entries;
	}

	private static byte[] baseSegment(Path baseZip, CdEntry entry) throws IOException {
		try (RandomAccessFile file = new RandomAccessFile(baseZip.toFile(), "r")) {
			long size = file.length();

			if (entry.localHeaderOffset + 30 > size) {
				return null;
			}

			byte[] header = new byte[30];
			file.seek(entry.localHeaderOffset);
			file.readFully(header);

			if (u32(header, 0) != 0x04034b50L) {
				return null;
			}

			int nameLen = u16(header, 26);
			int extraLen = u16(header, 28);
			long dataStart = entry.localHeaderOffset + 30 + nameLen + extraLen;
			long dataEnd = dataStart + entry.compressedSize;

			if (dataEnd > size) {
				return null;
			}

			long segmentEnd = dataEnd;

			if ((entry.flags & 0x08) != 0) {
				byte[] marker = new byte[4];
				int read = dataEnd + 4 <= size ? 4 : 0;

				if (read == 0) {
					return null;
				}

				file.seek(dataEnd);
				file.readFully(marker);
				segmentEnd = dataEnd + (u32(marker, 0) == 0x08074b50L ? 16 : 12);
			}

			byte[] segment = new byte[(int) (segmentEnd - entry.localHeaderOffset)];
			file.seek(entry.localHeaderOffset);
			file.readFully(segment);
			return segment;
		}
	}

	private static byte[] fetchSegment(String url, CdEntry entry) throws IOException {
		long probeEnd = entry.localHeaderOffset + 30L + 4096L;

		if (probeEnd > probeTotalSize(url)) {
			probeEnd = probeTotalSize(url) - 1;
		}

		byte[] head = fetchRange(url, entry.localHeaderOffset, probeEnd);

		if (u32(head, 0) != 0x04034b50L) {
			throw new IOException("Bad local header for " + entry.name);
		}

		int nameLen = u16(head, 26);
		int extraLen = u16(head, 28);
		long dataStart = 30L + nameLen + extraLen;
		long need = dataStart + entry.compressedSize + ((entry.flags & 0x08) != 0 ? 16 : 0);

		if (need > head.length) {
			head = fetchRange(url, entry.localHeaderOffset, entry.localHeaderOffset + need - 1);
		}

		byte[] segment = new byte[(int) need];
		System.arraycopy(head, 0, segment, 0, (int) need);
		return segment;
	}

	private static byte[] patchCentralDirectory(byte[] cd, List<CdEntry> entries, Map<String, Long> offsets) {
		byte[] patched = cd.clone();

		for (CdEntry entry : entries) {
			Long newOffset = offsets.get(entry.name);

			if (newOffset == null || newOffset > 0xFFFFFFFFL) {
				return null;
			}

			patchU32(patched, entry.cdRecordStart + 42, newOffset);
		}

		return patched;
	}

	private static byte[] eocdRecord(int entryCount, long cdSize, long cdOffset) {
		byte[] eocd = new byte[22];
		putU32(eocd, 0, 0x06054b50L);
		putU16(eocd, 4, 0);
		putU16(eocd, 6, 0);
		putU16(eocd, 8, entryCount);
		putU16(eocd, 10, entryCount);
		putU32(eocd, 12, cdSize);
		putU32(eocd, 16, cdOffset);
		putU16(eocd, 20, 0);
		return eocd;
	}

	private static long u32(byte[] data, int pos) {
		return (data[pos] & 0xFFL) | ((data[pos + 1] & 0xFFL) << 8) | ((data[pos + 2] & 0xFFL) << 16)
			| ((data[pos + 3] & 0xFFL) << 24);
	}

	private static int u16(byte[] data, int pos) {
		return (data[pos] & 0xFF) | ((data[pos + 1] & 0xFF) << 8);
	}

	private static void putU32(byte[] data, int pos, long value) {
		data[pos] = (byte) value;
		data[pos + 1] = (byte) (value >> 8);
		data[pos + 2] = (byte) (value >> 16);
		data[pos + 3] = (byte) (value >> 24);
	}

	private static void putU16(byte[] data, int pos, int value) {
		data[pos] = (byte) value;
		data[pos + 1] = (byte) (value >> 8);
	}

	private static void patchU32(byte[] data, int pos, long value) {
		putU32(data, pos, value);
	}
}
