package org.example.ronin.serverpackcache;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public class ServerPackCache {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String META_FILE = "meta.json";
	private static final String BASE_FILE = "pack.zip";
	private static final String OVERLAY_FILE = "overlay.zip";
	private static final String EDITOR_OVERLAY_FILE = "editor_overlay.zip";
	private static final String DIFF_FILE = "last_diff.json";
	private static final String VERSIONS_DIR = "versions";

	private final Path root;

	public ServerPackCache() {
		this.root = net.fabricmc.loader.api.FabricLoader.getInstance()
			.getConfigDir()
			.resolve(ModConfig.CONFIG_DIR_NAME)
			.resolve("server_packs");
	}

	public Path serverDir(String serverKey) {
		return root.resolve(serverKey);
	}

	public Path basePath(String serverKey) {
		return serverDir(serverKey).resolve(BASE_FILE);
	}

	public Path overlayPath(String serverKey) {
		return serverDir(serverKey).resolve(OVERLAY_FILE);
	}

	public Path versionsDir(String serverKey) {
		return serverDir(serverKey).resolve(VERSIONS_DIR);
	}

	public Path editorOverlayPath(String serverKey) {
		return serverDir(serverKey).resolve(EDITOR_OVERLAY_FILE);
	}

	public Path diffManifestPath(String serverKey) {
		return serverDir(serverKey).resolve(DIFF_FILE);
	}

	public record DiffEntry(String path, String status) {
	}

	public record CachedServer(String serverKey, String url, String baseSha1, String latestSha1, long bytes, long timestamp) {
	}

	public List<CachedServer> listServers() {
		List<CachedServer> servers = new ArrayList<>();

		if (!Files.isDirectory(root)) {
			return servers;
		}

		List<Path> dirs = new ArrayList<>();

		try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
			stream.forEach(dirs::add);
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to list cache servers", e);
			return servers;
		}

		for (Path dir : dirs) {
			if (!Files.isDirectory(dir)) {
				continue;
			}

			String serverKey = dir.getFileName().toString();
			ServerPackMeta meta = readMeta(serverKey).orElse(null);

			if (meta == null) {
				continue;
			}

			long bytes = 0;

			for (Path file : List.of(basePath(serverKey), overlayPath(serverKey), editorOverlayPath(serverKey))) {
				try {
					if (Files.isRegularFile(file)) {
						bytes += Files.size(file);
					}
				} catch (IOException ignored) {
				}
			}

			Path versions = versionsDir(serverKey);

			try (DirectoryStream<Path> stream = Files.newDirectoryStream(versions, "*.zip")) {
				for (Path file : stream) {
					try {
						bytes += Files.size(file);
					} catch (IOException ignored) {
					}
				}
			} catch (IOException ignored) {
			}

			servers.add(new CachedServer(serverKey, meta.url, meta.baseSha1, meta.latestSha1, bytes, meta.timestamp));
		}

		servers.sort((a, b) -> Long.compare(b.timestamp(), a.timestamp()));
		return servers;
	}

	public void deleteServerCache(String serverKey) throws IOException {
		Path dir = serverDir(serverKey);

		if (!Files.isDirectory(dir)) {
			return;
		}

		try (var walk = Files.walk(dir)) {
			walk.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
				try {
					Files.deleteIfExists(path);
				} catch (IOException e) {
					ElinotpohueLogger.LOGGER.warn("Failed to delete {}", path, e);
				}
			});
		}
	}

	public Optional<Path> latestVersionPath(String serverKey) {
		return readMeta(serverKey)
			.map(meta -> meta.latestSha1)
			.map(sha -> versionsDir(serverKey).resolve(sha + ".zip"))
			.filter(Files::isRegularFile);
	}

	public void saveDiffManifest(String serverKey, DiffManifest manifest) {
		try {
			manifest.save(diffManifestPath(serverKey));
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to save diff manifest for {}", serverKey, e);
		}
	}

	public Optional<DiffManifest> loadDiffManifest(String serverKey) {
		return Optional.ofNullable(DiffManifest.load(diffManifestPath(serverKey)));
	}

	public OverlayBuilder.Result rebuildOverlay(String serverKey, java.util.Set<String> selected) throws IOException {
		Path base = basePath(serverKey);
		Path latest = latestVersionPath(serverKey).orElseThrow(() -> new IOException("No cached version to build overlay from"));
		OverlayBuilder.Result result = OverlayBuilder.build(base, latest, overlayPath(serverKey), selected);
		String overlaySha = HashUtil.sha1Hex(result.overlayPath());
		ServerPackMeta meta = readMeta(serverKey).orElseGet(ServerPackMeta::new);
		meta.overlaySha1 = overlaySha;
		meta.overlayFileCount = result.fileCount();
		meta.overlayBytes = result.bytes();
		meta.appliedPaths = selected == null ? null : new ArrayList<>(selected);
		writeMeta(serverKey, meta);
		return result;
	}

	public void clearOverlay(String serverKey) {
		try {
			Files.deleteIfExists(overlayPath(serverKey));
			saveOverlayMeta(serverKey, null, 0, 0L);
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to clear overlay for {}", serverKey, e);
		}
	}

	public void clearEditorOverlay(String serverKey) {
		try {
			Files.deleteIfExists(editorOverlayPath(serverKey));
			ServerPackMeta meta = readMeta(serverKey).orElse(null);

			if (meta != null && meta.editorOverlaySha1 != null) {
				meta.editorOverlaySha1 = null;
				writeMeta(serverKey, meta);
			}
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to clear editor overlay for {}", serverKey, e);
		}
	}

	public void saveOverlayMeta(String serverKey, String overlaySha, int fileCount, long bytes) throws IOException {
		ServerPackMeta meta = readMeta(serverKey).orElseGet(ServerPackMeta::new);
		meta.overlaySha1 = overlaySha;
		meta.overlayFileCount = fileCount;
		meta.overlayBytes = bytes;
		writeMeta(serverKey, meta);
	}

	public Optional<ServerPackMeta> readMeta(String serverKey) {
		Path metaPath = serverDir(serverKey).resolve(META_FILE);

		if (!Files.isRegularFile(metaPath)) {
			return Optional.empty();
		}

		try (Reader reader = Files.newBufferedReader(metaPath, StandardCharsets.UTF_8)) {
			JsonObject json = GSON.fromJson(reader, JsonObject.class);
			return Optional.ofNullable(ServerPackMeta.fromJson(json));
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read pack meta for {}", serverKey, e);
			return Optional.empty();
		}
	}

	public void writeMeta(String serverKey, ServerPackMeta meta) throws IOException {
		Path metaPath = serverDir(serverKey).resolve(META_FILE);
		Files.createDirectories(metaPath.getParent());

		try (Writer writer = Files.newBufferedWriter(metaPath, StandardCharsets.UTF_8)) {
			GSON.toJson(meta.toJson(), writer);
		}
	}

	public boolean hasBaseWithSha(String serverKey, String sha) {
		return readMeta(serverKey)
			.filter(meta -> meta.baseSha1 != null && meta.baseSha1.equals(sha))
			.filter(meta -> Files.isRegularFile(basePath(serverKey)))
			.isPresent();
	}

	public void storeBase(String serverKey, String sha, String url, String packId, Path downloadedFile) throws IOException {
		Path base = basePath(serverKey);
		Files.createDirectories(base.getParent());
		Files.copy(downloadedFile, base, StandardCopyOption.REPLACE_EXISTING);

		ServerPackMeta meta = new ServerPackMeta();
		meta.baseSha1 = sha != null ? sha : HashUtil.sha1Hex(base);
		meta.basePackId = packId;
		meta.latestSha1 = meta.baseSha1;
		meta.url = url;
		meta.timestamp = System.currentTimeMillis();
		writeMeta(serverKey, meta);
	}

	public void storeVersion(String serverKey, String sha, String url, String packId, Path downloadedFile) throws IOException {
		Path version = versionsDir(serverKey).resolve(sha + ".zip");
		Files.createDirectories(version.getParent());
		Files.copy(downloadedFile, version, StandardCopyOption.REPLACE_EXISTING);

		ServerPackMeta meta = readMeta(serverKey).orElseGet(ServerPackMeta::new);
		meta.latestSha1 = sha;
		meta.url = url;
		meta.timestamp = System.currentTimeMillis();
		writeMeta(serverKey, meta);
		pruneVersions(serverKey, meta);
	}

	public void promoteVersionToBase(String serverKey, String packId, String sha) throws IOException {
		Path version = versionsDir(serverKey).resolve(sha + ".zip");

		if (!Files.isRegularFile(version)) {
			return;
		}

		Files.copy(version, basePath(serverKey), StandardCopyOption.REPLACE_EXISTING);
		ServerPackMeta meta = readMeta(serverKey).orElseGet(ServerPackMeta::new);
		meta.baseSha1 = sha;
		meta.basePackId = packId;
		writeMeta(serverKey, meta);
	}

	public Optional<Path> findOverlay(String serverKey) {
		Path overlay = overlayPath(serverKey);
		return Files.isRegularFile(overlay) ? Optional.of(overlay) : Optional.empty();
	}

	public Optional<Path> findEditorOverlay(String serverKey) {
		Path editorOverlay = editorOverlayPath(serverKey);
		return Files.isRegularFile(editorOverlay) ? Optional.of(editorOverlay) : Optional.empty();
	}

	public String editorOverlaySha1(String serverKey) {
		return readMeta(serverKey).map(meta -> meta.editorOverlaySha1).orElse(null);
	}

	public void writeEditorOverlay(String serverKey, Map<String, byte[]> entries) throws IOException {
		Path target = editorOverlayPath(serverKey);
		Path temp = target.resolveSibling(target.getFileName() + ".tmp");
		long bytes = 0;

		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(temp), java.nio.charset.StandardCharsets.UTF_8)) {
			for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
				out.putNextEntry(new ZipEntry(entry.getKey()));
				out.write(entry.getValue());
				bytes += entry.getValue().length;
				out.closeEntry();
			}
		}

		Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
		String sha = HashUtil.sha1Hex(target);
		ServerPackMeta meta = readMeta(serverKey).orElseGet(ServerPackMeta::new);
		meta.editorOverlaySha1 = sha;
		writeMeta(serverKey, meta);
	}

	public java.util.LinkedHashMap<String, Path> mergedEntries(String serverKey) {
		java.util.LinkedHashMap<String, Path> map = new java.util.LinkedHashMap<>();
		Optional<Path> latest = latestVersionPath(serverKey);
		List<Path> zips = new ArrayList<>();
		zips.add(basePath(serverKey));
		latest.ifPresent(zips::add);
		zips.add(overlayPath(serverKey));
		zips.add(editorOverlayPath(serverKey));

		for (Path zip : zips) {
			if (!Files.isRegularFile(zip)) {
				continue;
			}

			try (ZipFile file = new ZipFile(zip.toFile())) {
				Enumeration<? extends ZipEntry> entries = file.entries();

				while (entries.hasMoreElements()) {
					ZipEntry entry = entries.nextElement();

					if (!entry.isDirectory()) {
						map.put(entry.getName(), zip);
					}
				}
			} catch (IOException e) {
				ElinotpohueLogger.LOGGER.warn("Failed to read entries from {}", zip, e);
			}
		}

		return map;
	}

	public Optional<byte[]> readMergedEntry(String serverKey, String path) {
		Path zip = mergedEntries(serverKey).get(path);

		if (zip == null) {
			return Optional.empty();
		}

		try (ZipFile file = new ZipFile(zip.toFile())) {
			ZipEntry entry = file.getEntry(path);

			if (entry == null) {
				return Optional.empty();
			}

			return Optional.of(file.getInputStream(entry).readAllBytes());
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read entry {} from {}", path, zip, e);
			return Optional.empty();
		}
	}

	public String overlaySha1(String serverKey) {
		return readMeta(serverKey).map(meta -> meta.overlaySha1).orElse(null);
	}

	public void updateBasePackId(String serverKey, String packId) throws IOException {
		ServerPackMeta meta = readMeta(serverKey).orElse(null);

		if (meta != null && !packId.equals(meta.basePackId)) {
			meta.basePackId = packId;
			writeMeta(serverKey, meta);
		}
	}

	public void pruneVersions(String serverKey, ServerPackMeta meta) {
		Path versions = versionsDir(serverKey);

		if (!Files.isDirectory(versions)) {
			return;
		}

		List<Path> files = new ArrayList<>();

		try (DirectoryStream<Path> stream = Files.newDirectoryStream(versions, "*.zip")) {
			stream.forEach(files::add);
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to list versions for {}", serverKey, e);
			return;
		}

		int keep = Math.max(1, ModConfig.get().keepVersions);
		files.sort(Comparator.comparingLong((Path p) -> {
			try {
				return Files.getLastModifiedTime(p).toMillis();
			} catch (IOException e) {
				return 0L;
			}
		}).reversed());

		for (int i = keep; i < files.size(); i++) {
			String name = files.get(i).getFileName().toString();
			boolean isBase = name.equals(meta.baseSha1 + ".zip");

			if (!isBase) {
				try {
					Files.deleteIfExists(files.get(i));
				} catch (IOException e) {
					ElinotpohueLogger.LOGGER.warn("Failed to delete old version {}", files.get(i), e);
				}
			}
		}
	}

	public void validateAll() {
		if (!Files.isDirectory(root)) {
			return;
		}

		List<Path> serverDirs = new ArrayList<>();

		try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
			stream.forEach(serverDirs::add);
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to scan pack cache", e);
			return;
		}

		for (Path dir : serverDirs) {
			if (!Files.isDirectory(dir)) {
				continue;
			}

			String serverKey = dir.getFileName().toString();
			validateZip(dir.resolve(BASE_FILE));
			validateZip(dir.resolve(OVERLAY_FILE));

			try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir.resolve(VERSIONS_DIR), "*.zip")) {
				stream.forEach(this::validateZip);
			} catch (IOException ignored) {
			}

			readMeta(serverKey).ifPresent(meta -> {
				if (meta.baseSha1 != null && !Files.isRegularFile(basePath(serverKey))) {
					meta.baseSha1 = null;
					meta.overlaySha1 = null;

					try {
						writeMeta(serverKey, meta);
					} catch (IOException e) {
						ElinotpohueLogger.LOGGER.warn("Failed to fix meta for {}", serverKey, e);
					}
				}
			});
		}
	}

	private void validateZip(Path path) {
		if (!Files.isRegularFile(path)) {
			return;
		}

		try (ZipFile zip = new ZipFile(path.toFile())) {
			ZipEntry entry = zip.getEntry("pack.mcmeta");

			if (entry == null) {
				throw new IOException("pack.mcmeta missing");
			}
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Cached pack {} is corrupted, removing", path, e);

			try {
				Files.deleteIfExists(path);
			} catch (IOException e2) {
				ElinotpohueLogger.LOGGER.warn("Failed to delete corrupted pack {}", path, e2);
			}
		}
	}

	public static class ServerPackMeta {
		public String baseSha1;
		public String latestSha1;
		public String overlaySha1;
		public String editorOverlaySha1;
		public String basePackId;
		public String url;
		public long timestamp;
		public int overlayFileCount;
		public long overlayBytes;
		public List<String> appliedPaths;
		public String version;
		public long lastUpdateCheck;
		public String packetSha1;
		public boolean knownBadContent;

		public JsonObject toJson() {
			JsonObject json = new JsonObject();
			json.addProperty("baseSha1", baseSha1);
			json.addProperty("latestSha1", latestSha1);
			json.addProperty("overlaySha1", overlaySha1);
			json.addProperty("editorOverlaySha1", editorOverlaySha1);
			json.addProperty("basePackId", basePackId);
			json.addProperty("url", url);
			json.addProperty("timestamp", timestamp);
			json.addProperty("overlayFileCount", overlayFileCount);
			json.addProperty("overlayBytes", overlayBytes);
			json.addProperty("version", version);
			json.addProperty("lastUpdateCheck", lastUpdateCheck);
			json.addProperty("packetSha1", packetSha1);
			json.addProperty("knownBadContent", knownBadContent);

			if (appliedPaths != null) {
				JsonArray paths = new JsonArray();
				appliedPaths.forEach(paths::add);
				json.add("appliedPaths", paths);
			}

			return json;
		}

		public static ServerPackMeta fromJson(JsonObject json) {
			if (json == null) {
				return null;
			}

			ServerPackMeta meta = new ServerPackMeta();
			meta.baseSha1 = stringOrNull(json, "baseSha1");
			meta.latestSha1 = stringOrNull(json, "latestSha1");
			meta.overlaySha1 = stringOrNull(json, "overlaySha1");
			meta.editorOverlaySha1 = stringOrNull(json, "editorOverlaySha1");
			meta.basePackId = stringOrNull(json, "basePackId");
			meta.url = stringOrNull(json, "url");
			meta.timestamp = json.has("timestamp") ? json.get("timestamp").getAsLong() : 0L;
			meta.overlayFileCount = json.has("overlayFileCount") ? json.get("overlayFileCount").getAsInt() : 0;
			meta.overlayBytes = json.has("overlayBytes") ? json.get("overlayBytes").getAsLong() : 0L;
			meta.version = stringOrNull(json, "version");
			meta.lastUpdateCheck = json.has("lastUpdateCheck") ? json.get("lastUpdateCheck").getAsLong() : 0L;
			meta.packetSha1 = stringOrNull(json, "packetSha1");
			meta.knownBadContent = json.has("knownBadContent") && json.get("knownBadContent").getAsBoolean();

			if (json.has("appliedPaths") && json.get("appliedPaths").isJsonArray()) {
				meta.appliedPaths = new ArrayList<>();

				for (var element : json.getAsJsonArray("appliedPaths")) {
					meta.appliedPaths.add(element.getAsString());
				}
			}

			return meta;
		}

		private static String stringOrNull(JsonObject json, String key) {
			return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : null;
		}
	}
}
