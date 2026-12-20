package org.example.ronin.serverpackcache;

import com.google.common.hash.HashCode;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.server.ReloadScheduler;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import org.example.ronin.mixin.PackEntryAccessor;
import org.example.ronin.mixin.ServerResourcePackLoaderAccessor;
import org.example.ronin.mixin.ServerResourcePackLoaderInvoker;
import org.example.ronin.mixin.ServerResourcePackManagerAccessor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Port of the ResourcePackCached (Furq) caching core, adapted to yarn 1.21.11
 * and extended with per-server metadata for the overlay/diff/editor features.
 *
 * Live server packs are kept loaded across sessions (removeAll is cancelled),
 * vanilla keeps the downloaded zip in downloads/<packId>/<sha1>, and the
 * snapshot file records which pack files belong to which server so they can be
 * re-pushed at startup with the startup reload suppressed.
 */
public final class CachedPackManager {
	private static final Set<UUID> incomingIds = new HashSet<>();
	private static volatile boolean pushed;
	private static volatile boolean batchPending;
	private static volatile boolean startup;
	private static volatile boolean internalRemove;
	private static Path snapshotFile;

	/**
	 * SHA-1 of every server pack file present in the currently loaded resources,
	 * keyed by file path, recorded after a real resource reload completes. When a
	 * scheduled pack reload would load exactly this content again, the reload is
	 * a no-op and is suppressed — on weak hardware it otherwise costs tens of
	 * seconds at every join, which makes the server kick the player before their
	 * bot check becomes clickable.
	 */
	private static volatile Map<String, String> loadedPackShas;
	private static final Map<String, CachedSha> shaCache = new ConcurrentHashMap<>();

	private record CachedSha(long size, long mtime, String sha1) {
	}

	private CachedPackManager() {
	}

	public static void bootstrap() {
		snapshotFile = FabricLoader.getInstance().getConfigDir().resolve(ModConfig.CONFIG_DIR_NAME).resolve("rpc-data.json");

		try {
			Files.createDirectories(snapshotFile.getParent());
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to create cache snapshot directory", e);
		}

		resetSession();
		setStartup(false);
	}

	public static void resetSession() {
		synchronized (incomingIds) {
			incomingIds.clear();
		}

		pushed = false;
		batchPending = false;
	}

	public static boolean isStartup() {
		return startup;
	}

	public static void setStartup(boolean value) {
		startup = value;
	}

	public static boolean isInternalRemove() {
		return internalRemove;
	}

	/**
	 * True when the resource reload the loader is about to run would load exactly
	 * the content already loaded (or only a subset of it — removals without a
	 * reload just leave the old textures in place). Also suppressed during boot
	 * staging and our own internal removals, which vanilla would otherwise turn
	 * into full reloads on the disconnect screen.
	 */
	public static boolean shouldSuppressServerPackReload() {
		if (startup || internalRemove) {
			return true;
		}

		Map<String, String> loaded = loadedPackShas;

		if (loaded == null) {
			ElinotpohueLogger.LOGGER.info("Loaded server pack content unknown; running full server pack reload");

			return false;
		}

		Map<String, String> current;

		try {
			current = currentPackShas();
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Could not compare live server packs with loaded content; reloading", e);

			return false;
		}

		Set<String> loadedShas = new HashSet<>(loaded.values());
		Set<String> currentShas = new HashSet<>(current.values());
		boolean suppress = loadedShas.containsAll(currentShas);

		if (suppress) {
			ElinotpohueLogger.LOGGER.info("Server pack reload suppressed: live packs already match loaded content ({} sha(s))", currentShas.size());
		}

		return suppress;
	}

	/**
	 * Called at the start of a resource reload: the manager already contains
	 * exactly the pack files the reload will load, so this remembers the
	 * content that is about to be live. Used by the reload-suppression check.
	 */
	public static void recordLoadedPacks() {
		try {
			loadedPackShas = currentPackShas();
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to record loaded server packs", e);
		}
	}

	/**
	 * Loaded content is no longer known (a reload happened outside the server
	 * pack loader, e.g. entering a singleplayer world or F3+T), so the next pack
	 * reload must run for real.
	 */
	public static void invalidateLoadedPacks() {
		loadedPackShas = null;
	}

	private static Map<String, String> currentPackShas() throws IOException {
		Map<String, String> map = new HashMap<>();
		ServerResourcePackManager manager = currentManager();

		if (manager == null) {
			return map;
		}

		for (Object entryObj : ((ServerResourcePackManagerAccessor) manager).elinotpohue$getPacks()) {
			PackEntryAccessor entry = (PackEntryAccessor) entryObj;
			Path path = entry.elinotpohue$getPath();

			if (entry.elinotpohue$isDiscarded() || path == null || !Files.isRegularFile(path)) {
				continue;
			}

			map.put(path.toString(), shaOf(path));
		}

		return map;
	}

	private static String shaOf(Path path) throws IOException {
		long size = Files.size(path);
		long mtime = Files.getLastModifiedTime(path).toMillis();
		CachedSha cached = shaCache.get(path.toString());

		if (cached != null && cached.size() == size && cached.mtime() == mtime) {
			return cached.sha1();
		}

		String sha = HashUtil.sha1Hex(path);
		shaCache.put(path.toString(), new CachedSha(size, mtime, sha));

		return sha;
	}

	public static void markBatchPending() {
		batchPending = true;
	}

	public static void onIncomingPush(UUID id) {
		synchronized (incomingIds) {
			if (!pushed) {
				incomingIds.clear();
			}

			incomingIds.add(id);
			pushed = true;
		}
	}

	public static void markPushed(UUID id) {
		synchronized (incomingIds) {
			incomingIds.add(id);
			pushed = true;
		}
	}

	public static void sweepIncomingPacks(ServerResourcePackManager manager) {
		if (!pushed) {
			return;
		}

		pushed = false;
		popUnpushedPacks(manager);
	}

	public static void configurationFinished(ServerResourcePackManager manager) {
		String serverKey = ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			return;
		}

		boolean pushless;

		synchronized (incomingIds) {
			pushless = incomingIds.isEmpty();
		}

		if (!pushless || !serverKey.equals(snapshotHost())) {
			popUnpushedPacks(manager);
		}

		resetSession();

		if (batchPending) {
			ElinotpohueLogger.LOGGER.info("Configuration finished for {} while download batch is in flight; snapshot deferred", serverKey);
			return;
		}

		writeSnapshot(serverKey, livePacks(manager));
		ElinotpohueLogger.LOGGER.info("Configuration finished for {}: {} pack file(s) live", serverKey, livePacks(manager).size());
	}

	public static void afterBatch(boolean failed, ServerResourcePackManager manager, Collection<?> packs) {
		batchPending = false;
		String serverKey = ServerPackCacheState.currentServerKey();

		if (failed) {
			ElinotpohueLogger.LOGGER.warn("Download batch failed for {}; previous snapshot kept", serverKey);
			return;
		}

		if (serverKey != null) {
			ServerPackInterceptor.processVanillaDownload(manager, packs);
		}

		ServerPackInterceptor.ensureOverlays(manager);
		writeSnapshot(serverKey, livePacks(manager));
	}

	public static void snapshotOnReload() {
		if (startup) {
			return;
		}

		String serverKey = ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			return;
		}

		ServerResourcePackManager manager = currentManager();

		if (manager != null) {
			writeSnapshot(serverKey, livePacks(manager));
		}
	}

	public static void removeAllInternal(ServerResourcePackLoader loader) {
		internalRemove = true;

		try {
			loader.removeAll();
		} finally {
			internalRemove = false;
		}
	}

	/**
	 * Called when a connection fully closes. Discards every manager entry with
	 * SERVER_REMOVED (which carries no finish state and therefore sends no
	 * packet), so no leftover entry can report its status to the next server.
	 */
	public static void disconnectCleanup() {
		ServerResourcePackLoader loader = MinecraftClient.getInstance().getServerResourcePackProvider();

		if (loader != null) {
			removeAllInternal(loader);
		}
	}

	public static void popUnpushedPacks(ServerResourcePackManager manager) {
		if (manager == null) {
			return;
		}

		String serverKey = ServerPackCacheState.currentServerKey();
		UUID overlayId = serverKey != null ? ServerPackInterceptor.overlayId(serverKey) : null;
		UUID editorOverlayId = serverKey != null ? ServerPackInterceptor.editorOverlayId(serverKey) : null;
		List<UUID> toRemove = new ArrayList<>();

		for (Object entryObj : ((ServerResourcePackManagerAccessor) manager).elinotpohue$getPacks()) {
			PackEntryAccessor entry = (PackEntryAccessor) entryObj;

			if (entry.elinotpohue$isDiscarded() || entry.elinotpohue$getPath() == null) {
				continue;
			}

			UUID id = entry.elinotpohue$getId();

			if (incomingIds.contains(id) || id.equals(overlayId) || id.equals(editorOverlayId)) {
				continue;
			}

			toRemove.add(id);
		}

		for (UUID id : toRemove) {
			ElinotpohueLogger.LOGGER.info("Removing stale pack {} (not pushed by current server)", id);
			manager.remove(id);
		}
	}

	public static Map<UUID, Path> livePacks(ServerResourcePackManager manager) {
		Map<UUID, Path> packs = new HashMap<>();

		if (manager != null) {
			for (Object entryObj : ((ServerResourcePackManagerAccessor) manager).elinotpohue$getPacks()) {
				PackEntryAccessor entry = (PackEntryAccessor) entryObj;

				if (!entry.elinotpohue$isDiscarded() && entry.elinotpohue$getPath() != null) {
					packs.put(entry.elinotpohue$getId(), entry.elinotpohue$getPath());
				}
			}
		}

		return packs;
	}

	public static Path vanillaCachedFile(UUID id, HashCode hash) {
		Path file = downloadsDir().resolve(id.toString()).resolve(hash.toString());
		return Files.isRegularFile(file) ? file : null;
	}

	/**
	 * Deletes vanilla's own download cache for a pack id. We seed that cache
	 * ourselves, so when our base turns out to be corrupt the seeded copies
	 * keep serving broken textures even after a full re-download — purge them.
	 */
	public static void purgeVanillaDownloadCache(String packId) {
		if (packId == null || packId.isBlank()) {
			return;
		}

		Path dir = downloadsDir().resolve(packId);

		if (!Files.isDirectory(dir)) {
			return;
		}

		try (java.util.stream.Stream<Path> files = Files.walk(dir)) {
			files.sorted(java.util.Comparator.reverseOrder()).forEach(file -> {
				try {
					Files.deleteIfExists(file);
				} catch (Exception e) {
					ElinotpohueLogger.LOGGER.warn("Failed to delete vanilla cached pack file {}", file, e);
				}
			});

			ElinotpohueLogger.LOGGER.info("Purged vanilla download cache for pack {}", packId);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to purge vanilla download cache for pack {}", packId, e);
		}
	}

	private static Path downloadsDir() {
		return FabricLoader.getInstance().getGameDir().resolve("downloads");
	}

	/** Called when the user re-enables packs in settings mid-session. */
	public static void resetDeclinedNow() {
		ServerResourcePackManager manager = currentManager();

		if (manager != null) {
			ServerPackStates.resetDeclined(manager);
		}

		stageCachedPacks(MinecraftClient.getInstance());

		fetchMissedPackAfterEnable(MinecraftClient.getInstance());
	}

	/**
	 * If packs were blocked when this server first sent its pack, nothing was
	 * cached and there is no snapshot to stage — the pack stays dead until
	 * relog. The blocked packet's URL was recorded in the server meta, so fetch
	 * and apply the pack from there instead.
	 */
	private static void fetchMissedPackAfterEnable(MinecraftClient client) {
		try {
			String serverKey = ServerPackCacheState.currentServerKey();

			if (serverKey == null) {
				return;
			}

			ServerResourcePackLoader loader = client.getServerResourcePackProvider();

			if (loader == null) {
				return;
			}

			ServerResourcePackManager manager = ((ServerResourcePackLoaderAccessor) loader).elinotpohue$getManager();

			if (!livePacks(manager).isEmpty()) {
				return;
			}

			PackUpdater.checkAsync(client, serverKey, false, true);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to fetch missed server pack after enabling packs", e);
		}
	}

	/**
	 * Re-pushes the cached pack snapshot into the live manager. boot() skips
	 * staging while packs are blocked, so this must run again when the user
	 * turns the packs back on, otherwise the cache stays dead until relog.
	 */
	public static void stageCachedPacks(MinecraftClient client) {
		ServerResourcePackLoader loader = client.getServerResourcePackProvider();

		if (loader == null) {
			return;
		}

		Map<UUID, Path> cached = readSnapshotPacks();

		if (cached.isEmpty()) {
			return;
		}

		try {
			setStartup(true);

			for (Map.Entry<UUID, Path> entry : cached.entrySet()) {
				loader.addResourcePack(entry.getKey(), entry.getValue());
			}

			ServerResourcePackManager manager = ((ServerResourcePackLoaderAccessor) loader).elinotpohue$getManager();
			List<ReloadScheduler.PackInfo> packInfos = new ArrayList<>();

			for (Object entryObj : ((ServerResourcePackManagerAccessor) manager).elinotpohue$getPacks()) {
				PackEntryAccessor entry = (PackEntryAccessor) entryObj;

				if (!entry.elinotpohue$isDiscarded() && entry.elinotpohue$getPath() != null) {
					packInfos.add(new ReloadScheduler.PackInfo(entry.elinotpohue$getId(), entry.elinotpohue$getPath()));
				}
			}

			((ServerResourcePackLoaderInvoker) loader).elinotpohue$invokeReload(new ReloadScheduler.ReloadContext() {
				@Override
				public void onSuccess() {
					ElinotpohueLogger.LOGGER.info("Cached server packs re-staged from settings ({} pack(s))", packInfos.size());
				}

				@Override
				public void onFailure(boolean force) {
					ElinotpohueLogger.LOGGER.warn("Failed to re-stage cached resource packs");
				}

				@Override
				public List<ReloadScheduler.PackInfo> getPacks() {
					return packInfos;
				}
			});
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to re-stage cached resource packs", e);
		} finally {
			setStartup(false);
		}
	}

	public static ServerResourcePackManager currentManager() {
		ServerResourcePackLoader loader = MinecraftClient.getInstance().getServerResourcePackProvider();
		return loader != null ? ((ServerResourcePackLoaderAccessor) loader).elinotpohue$getManager() : null;
	}

	public static void boot(MinecraftClient client) {
		bootstrap();

		if (ModConfig.get().blockServerPacks) {
			ElinotpohueLogger.LOGGER.info("Server packs are blocked by setting; skipping cached pack staging");
			return;
		}

		ServerResourcePackLoader loader = client.getServerResourcePackProvider();

		if (loader == null) {
			ElinotpohueLogger.LOGGER.warn("Server resource pack loader not available at boot; cached packs will be re-applied on join");
			return;
		}

		Map<UUID, Path> cached = readSnapshotPacks();

		if (cached.isEmpty()) {
			return;
		}

		try {
			setStartup(true);

			for (Map.Entry<UUID, Path> entry : cached.entrySet()) {
				loader.addResourcePack(entry.getKey(), entry.getValue());
			}

			ServerResourcePackManager manager = ((ServerResourcePackLoaderAccessor) loader).elinotpohue$getManager();
			List<ReloadScheduler.PackInfo> packInfos = new ArrayList<>();

			for (Object entryObj : ((ServerResourcePackManagerAccessor) manager).elinotpohue$getPacks()) {
				PackEntryAccessor entry = (PackEntryAccessor) entryObj;

				if (!entry.elinotpohue$isDiscarded() && entry.elinotpohue$getPath() != null) {
					packInfos.add(new ReloadScheduler.PackInfo(entry.elinotpohue$getId(), entry.elinotpohue$getPath()));
				}
			}

			((ServerResourcePackLoaderInvoker) loader).elinotpohue$invokeReload(new ReloadScheduler.ReloadContext() {
				@Override
				public void onSuccess() {
					ElinotpohueLogger.LOGGER.info("Cached server packs staged for startup ({} pack(s))", packInfos.size());
				}

				@Override
				public void onFailure(boolean force) {
					ElinotpohueLogger.LOGGER.warn("Failed to stage cached resource packs; servers will re-send them on join");
				}

				@Override
				public List<ReloadScheduler.PackInfo> getPacks() {
					return packInfos;
				}
			});

			ElinotpohueLogger.LOGGER.info("Pushed {} cached server pack(s) at startup", packInfos.size());
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to stage cached resource packs at startup", e);
		} finally {
			setStartup(false);
		}
	}

	public static void verifySnapshotAsync() {
		Thread verifier = new Thread(() -> {
			try {
				Map<UUID, Path> packs = readSnapshotPacks();
				boolean changed = false;

				for (Map.Entry<UUID, Path> entry : new ArrayList<>(packs.entrySet())) {
					String expected = entry.getValue().getFileName().toString();
					boolean valid;

					try {
						valid = HashCode.fromString(expected).toString().equals(HashUtil.sha1Hex(entry.getValue()));
					} catch (RuntimeException | IOException e) {
						valid = false;
					}

					if (!valid) {
						ElinotpohueLogger.LOGGER.warn("Cached pack file {} failed verification, removing from snapshot", entry.getValue());

						try {
							Files.deleteIfExists(entry.getValue());
						} catch (IOException e) {
							ElinotpohueLogger.LOGGER.warn("Failed to delete invalid cached pack file {}", entry.getValue(), e);
						}

						packs.remove(entry.getKey());
						changed = true;
					}
				}

				if (changed) {
					writeSnapshot(snapshotHost(), packs);
				}
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Snapshot verification failed", e);
			}
		}, "Elinotpohue-SnapshotVerify");
		verifier.setDaemon(true);
		verifier.start();
	}

	public static Map<UUID, Path> readSnapshotPacks() {
		Map<UUID, Path> packs = new HashMap<>();
		JsonObject root = readJson();

		if (root == null) {
			return packs;
		}

		JsonArray packsArray = root.getAsJsonArray("packs");

		if (packsArray != null) {
			for (int i = 0; i < packsArray.size(); i++) {
				try {
					JsonObject packObj = packsArray.get(i).getAsJsonObject();
					UUID uuid = UUID.fromString(packObj.get("uuid").getAsString());
					Path path = Path.of(packObj.get("path").getAsString());

					if (Files.isRegularFile(path)) {
						packs.put(uuid, path);
					}
				} catch (RuntimeException e) {
					ElinotpohueLogger.LOGGER.warn("Skipping malformed snapshot entry #{}", i, e);
				}
			}
		}

		return packs;
	}

	private static String snapshotHost() {
		JsonObject root = readJson();
		return root != null && root.has("serverKey") && root.get("serverKey").isJsonPrimitive()
			? root.get("serverKey").getAsString()
			: null;
	}

	private static void writeSnapshot(String serverKey, Map<UUID, Path> packs) {
		if (snapshotFile == null) {
			return;
		}

		Map<UUID, Path> valid = new HashMap<>();

		for (Map.Entry<UUID, Path> entry : packs.entrySet()) {
			if (Files.isRegularFile(entry.getValue())) {
				valid.put(entry.getKey(), entry.getValue());
			}
		}

		JsonObject root = new JsonObject();

		if (serverKey != null) {
			root.addProperty("serverKey", serverKey);
		}

		JsonArray packsArray = new JsonArray();

		for (Map.Entry<UUID, Path> entry : valid.entrySet()) {
			JsonObject packObj = new JsonObject();
			packObj.addProperty("uuid", entry.getKey().toString());
			packObj.addProperty("path", entry.getValue().toString());
			packsArray.add(packObj);
		}

		root.add("packs", packsArray);

		try {
			Path temp = snapshotFile.resolveSibling(snapshotFile.getFileName() + ".tmp");
			Files.writeString(temp, root.toString(), StandardCharsets.UTF_8);

			try {
				Files.move(temp, snapshotFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, snapshotFile, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.error("Failed to write cache snapshot", e);
		}
	}

	private static JsonObject readJson() {
		if (snapshotFile == null || !Files.exists(snapshotFile)) {
			return null;
		}

		try {
			String content = Files.readString(snapshotFile, StandardCharsets.UTF_8);

			if (content.isEmpty()) {
				return null;
			}

			return JsonParser.parseString(content).getAsJsonObject();
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to read cache snapshot, treating it as empty", e);
			return null;
		}
	}
}
