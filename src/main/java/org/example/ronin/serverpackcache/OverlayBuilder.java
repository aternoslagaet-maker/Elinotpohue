package org.example.ronin.serverpackcache;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class OverlayBuilder {
	private static final String PACK_META = "pack.mcmeta";

	private OverlayBuilder() {
	}

	public record DiffReport(List<ServerPackCache.DiffEntry> entries, long changedBytes) {
	}

	public record Result(Path overlayPath, int fileCount, long bytes) {
	}

	public static Map<String, String> entryHashes(Path zip) throws IOException {
		Map<String, String> hashes = new java.util.HashMap<>();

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

	public static DiffReport diff(Path baseZip, Path newZip) throws IOException {
		Map<String, String> base = entryHashes(baseZip);
		Map<String, String> next = entryHashes(newZip);
		List<ServerPackCache.DiffEntry> entries = new ArrayList<>();
		long bytes = 0;

		try (ZipFile source = new ZipFile(newZip.toFile())) {
			for (Map.Entry<String, String> entry : next.entrySet()) {
				if (entry.getValue().equals(base.get(entry.getKey()))) {
					continue;
				}

				String status = base.containsKey(entry.getKey()) ? "changed" : "added";
				entries.add(new ServerPackCache.DiffEntry(entry.getKey(), status));

				ZipEntry zipEntry = source.getEntry(entry.getKey());

				if (zipEntry != null) {
					bytes += zipEntry.getSize();
				}
			}
		}

		for (String path : base.keySet()) {
			if (!next.containsKey(path)) {
				entries.add(new ServerPackCache.DiffEntry(path, "removed"));
			}
		}

		entries.sort(java.util.Comparator.comparing(ServerPackCache.DiffEntry::path));
		return new DiffReport(entries, bytes);
	}

	public static Set<String> changedPaths(Path baseZip, Path newZip) throws IOException {
		Set<String> changed = new LinkedHashSet<>();

		for (ServerPackCache.DiffEntry entry : diff(baseZip, newZip).entries()) {
			changed.add(entry.path());
		}

		return changed;
	}

	public static Result build(Path baseZip, Path newZip, Path target, Set<String> selected) throws IOException {
		Set<String> changed = new LinkedHashSet<>();

		for (ServerPackCache.DiffEntry entry : diff(baseZip, newZip).entries()) {
			if (entry.status().equals("removed")) {
				continue;
			}

			if (selected == null || selected.contains(entry.path())) {
				changed.add(entry.path());
			}
		}

		changed.add(PACK_META);
		long bytes = writeEntries(newZip, target, changed);
		return new Result(target, Math.max(0, changed.size() - 1), bytes);
	}

	public static long writeEntries(Path sourceZip, Path target, Set<String> names) throws IOException {
		Path temp = target.resolveSibling(target.getFileName() + ".tmp");
		long bytes = 0;

		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(temp), java.nio.charset.StandardCharsets.UTF_8);
			ZipFile source = new ZipFile(sourceZip.toFile())
		) {
			for (String name : names) {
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
		return bytes;
	}
}
