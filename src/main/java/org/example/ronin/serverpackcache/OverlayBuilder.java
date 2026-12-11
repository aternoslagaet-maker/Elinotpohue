package org.example.ronin.serverpackcache;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class OverlayBuilder {
	private static final String PACK_META = "pack.mcmeta";

	private OverlayBuilder() {
	}

	public record DiffStats(int changedFiles, long changedBytes, int totalFiles) {
	}

	public record Result(Path overlayPath, DiffStats stats) {
	}
	public static Map<String, String> entryHashes(Path zip) throws IOException {
		Map<String, String> hashes = new HashMap<>();

		try (ZipFile file = new ZipFile(zip.toFile())) {
			Enumeration<? extends ZipEntry> entries = file.entries();

			while (entries.hasMoreElements()) {
				ZipEntry entry = entries.nextElement();

				if (entry.isDirectory()) {
					continue;
				}

				MessageDigest digest = HashUtil.newDigest();

				try (InputStream in = file.getInputStream(entry)) {
					byte[] buffer = new byte[65536];
					int read;

					while ((read = in.read(buffer)) != -1) {
						digest.update(buffer, 0, read);
					}
				}

				hashes.put(entry.getName(), HashUtil.toHex(digest.digest()));
			}
		}

		return hashes;
	}

	public static Set<String> changedEntries(Path baseZip, Path newZip) throws IOException {
		Map<String, String> base = entryHashes(baseZip);
		Map<String, String> next = entryHashes(newZip);
		Set<String> changed = new HashSet<>();

		for (Map.Entry<String, String> entry : next.entrySet()) {
			if (!entry.getValue().equals(base.get(entry.getKey()))) {
				changed.add(entry.getKey());
			}
		}

		return changed;
	}

	public static Result build(Path baseZip, Path newZip, Path target) throws IOException {
		Set<String> changed = changedEntries(baseZip, newZip);
		changed.add(PACK_META);

		Path temp = target.resolveSibling(target.getFileName() + ".tmp");
		long bytes = 0;

		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(temp), StandardCharsets.UTF_8);
			ZipFile source = new ZipFile(newZip.toFile())
		) {
			for (String name : changed) {
				ZipEntry entry = source.getEntry(name);

				if (entry == null) {
					continue;
				}

				out.putNextEntry(new ZipEntry(name));

				try (InputStream in = source.getInputStream(entry)) {
					byte[] buffer = new byte[65536];
					int read;

					while ((read = in.read(buffer)) != -1) {
						out.write(buffer, 0, read);
						bytes += read;
					}
				}

				out.closeEntry();
			}
		}

		Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
		int fileCount = Math.max(0, changed.size() - 1);
		return new Result(target, new DiffStats(fileCount, bytes, fileCount));
	}
}
