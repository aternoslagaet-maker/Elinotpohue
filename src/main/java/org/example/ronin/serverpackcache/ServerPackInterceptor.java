package org.example.ronin.serverpackcache;

import com.google.common.hash.HashCode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;
import net.minecraft.text.Text;
import org.example.ronin.mixin.PackEntryAccessor;
import org.example.ronin.mixin.ServerResourcePackLoaderAccessor;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class ServerPackInterceptor {
	private static final ServerPackCache CACHE = new ServerPackCache();

	private ServerPackInterceptor() {
	}

	public static ServerPackCache cache() {
		return CACHE;
	}

	public static void onIncomingPush(UUID id) {
		CachedPackManager.onIncomingPush(id);
	}

	/**
	 * Returns the local file to serve for a pack the server pushes with the given
	 * SHA-1, or null if vanilla should download it. Vanilla's own download cache
	 * (downloads/<packId>/<sha1>) is checked first, then our per-server copies.
	 */
	@Nullable
	public static Path cachedPackFile(UUID packId, String shaHex) {
		Path vanilla = CachedPackManager.vanillaCachedFile(packId, com.google.common.hash.HashCode.fromString(shaHex.toLowerCase(Locale.ROOT)));

		if (vanilla != null) {
			return vanilla;
		}

		String serverKey = ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			return null;
		}

		Path local = localFileForSha(serverKey, shaHex);

		if (local != null) {
			seedVanillaCacheAsync(packId, shaHex, local);
		}

		return local;
	}

	@Nullable
	private static Path localFileForSha(String serverKey, String shaHex) {
		ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);

		if (meta == null) {
			return null;
		}

		if (shaHex.equalsIgnoreCase(meta.baseSha1) && Files.isRegularFile(CACHE.basePath(serverKey))) {
			return CACHE.basePath(serverKey);
		}

		if (shaHex.equalsIgnoreCase(meta.latestSha1)) {
			Path version = CACHE.versionsDir(serverKey).resolve(shaHex + ".zip");

			if (Files.isRegularFile(version)) {
				return version;
			}
		}

		return null;
	}

	private static void seedVanillaCacheAsync(UUID packId, String shaHex, Path source) {
		CompletableFuture.runAsync(() -> {
			try {
				Path target = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()
					.resolve("downloads")
					.resolve(packId.toString())
					.resolve(shaHex.toLowerCase(Locale.ROOT));

				if (Files.isRegularFile(target)) {
					return;
				}

				Files.createDirectories(target.getParent());
				Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
				ElinotpohueLogger.LOGGER.info("Seeded vanilla pack cache {} from {}", target, source.getFileName());
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Failed to seed vanilla pack cache", e);
			}
		});
	}

	/**
	 * Network-level interception, only for a genuinely new pack version when we
	 * already have a cached base. Everything else (cache hits, first downloads,
	 * packs without SHA-1) is handled by the ServerResourcePackManager mixin.
	 */
	public static boolean intercept(MinecraftClient client, ServerInfo serverInfo, ClientConnection connection, ResourcePackSendS2CPacket packet) {
		if (ModConfig.get().blockServerPacks) {
			recordMetaWhileBlocked(serverInfo, packet);
			ElinotpohueLogger.LOGGER.info("Server pack {} blocked by setting; manager will decline it", packet.id());
			return false;
		}

		String url = packet.url();

		if (!isHttpUrl(url)) {
			return false;
		}

		String serverKey = serverInfo != null ? ServerPackCacheState.keyFor(serverInfo) : ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			return false;
		}

		if (serverInfo != null && serverInfo.getResourcePackPolicy() == ServerInfo.ResourcePackPolicy.DISABLED) {
			return false;
		}

		ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);

		if (meta == null || meta.baseSha1 == null || !Files.isRegularFile(CACHE.basePath(serverKey))) {
			recordBootstrapMeta(serverKey, url, HashUtil.normalizeSha1(packet.hash()));
			return false;
		}

		String sha = HashUtil.normalizeSha1(packet.hash());

		if (sha == null) {
			PackUpdater.checkAsync(client, serverKey, true, false, packet.id(), null);
			return false;
		}

		boolean known = sha.equalsIgnoreCase(meta.baseSha1)
			|| (meta.latestSha1 != null && sha.equalsIgnoreCase(meta.latestSha1))
			|| (meta.packetSha1 != null && sha.equalsIgnoreCase(meta.packetSha1));

		if (known) {
			if (ServerPackCacheState.isConfigurationActive()
				&& applyCachedPackForLogin(serverKey, packet.id(), meta)) {
				PackUpdater.checkAsync(client, serverKey, true, false);
				return true;
			}

			PackUpdater.checkAsync(client, serverKey, true, false);
			return false;
		}

		ElinotpohueLogger.LOGGER.info("New server pack version for {}: sha={} (base={}, latest={})", serverKey, sha, meta.baseSha1, meta.latestSha1);

		if (ServerPackCacheState.isConfigurationActive()
			&& applyCachedPackForLogin(serverKey, packet.id(), meta)) {
			scheduleDeferredUpdate(serverKey, packet.id(), sha, url);
			return true;
		}

		if (ServerPackCacheState.isConfigurationActive()) {
			return false;
		}

		if (ModConfig.get().autoAcceptUpdates) {
			ElinotpohueLogger.LOGGER.info("Auto-accept is on; downloading the update with the fast delta downloader");
			PackUpdater.checkAsync(client, serverKey, false, true, packet.id(), sha);
			return true;
		}

		CachedPackManager.onIncomingPush(packet.id());
		MinecraftClient.getInstance().execute(() -> showUpdateDialog(client, serverKey, packet.id(), sha, url));
		return true;
	}

	/**
	 * While the server still runs its login checks (cheat check, bot check,
	 * password), a new pack version must neither be downloaded by vanilla nor
	 * block the configuration phase: the server waits for the APPLIED status
	 * before letting the player in. Serve the cached pack under the new packet
	 * id and report it as applied immediately — the real update is prefetched
	 * in the background and applied after joining.
	 */
	private static boolean applyCachedPackForLogin(String serverKey, UUID packetId, ServerPackCache.ServerPackMeta meta) {
		try {
			ServerResourcePackManager manager = CachedPackManager.currentManager();
			Path local = localFileForSha(serverKey, meta.latestSha1 != null ? meta.latestSha1 : meta.baseSha1);

			if (local == null) {
				local = localFileForSha(serverKey, meta.baseSha1);
			}

			if (manager == null || local == null) {
				PackUpdater.send(MinecraftClient.getInstance(), "Не удалось применить пак из кэша (файл не найден) — пробую скачать от сервера.");
				ElinotpohueLogger.LOGGER.warn("Login-phase cached apply failed for {}: manager={}, local={}", serverKey, manager, local);

				return false;
			}

			if (isSamePackAlreadyLive(manager, packetId, local)) {
				ServerPackStates.reportAccepted(manager, packetId);
				ServerPackStates.reportApplied(manager, packetId);
				ElinotpohueLogger.LOGGER.info("Identical server pack {} is already live for {}; skipping re-add and resource reload", local.getFileName(), serverKey);

				return true;
			}

			CachedPackManager.onIncomingPush(packetId);
			addLocalPack(manager, packetId, local);
			ServerPackStates.firePackChanged(manager);
			ServerPackStates.reportAccepted(manager, packetId);
			ServerPackStates.reportApplied(manager, packetId);
			PackUpdater.send(MinecraftClient.getInstance(), "Применяю серверный пак из кэша (" + local.getFileName() + ").");
			ElinotpohueLogger.LOGGER.info("Login-phase pack update postponed: cached pack {} reported as applied", local.getFileName());

			return true;
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to postpone pack update during login", e);

			return false;
		}
	}

	/**
	 * True when a non-discarded, accepted pack with the given id is already live
	 * and its file content matches the cached file we would serve. Re-adding it
	 * would only trigger a full resource reload (tens of seconds on weak
	 * hardware), which makes the server kick the player before their bot check
	 * becomes clickable — so the pack set is left untouched instead.
	 */
	private static boolean isSamePackAlreadyLive(ServerResourcePackManager manager, UUID packetId, Path local) {
		PackEntryAccessor live = ServerPackStates.findEntry(manager, packetId);

		if (live == null || !live.elinotpohue$isAccepted()) {
			return false;
		}

		Path livePath = live.elinotpohue$getPath();

		if (livePath == null || !Files.isRegularFile(livePath)) {
			return false;
		}

		try {
			return HashUtil.sha1Hex(livePath).equalsIgnoreCase(HashUtil.sha1Hex(local));
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Could not hash live pack {} to compare with cached copy", livePath, e);

			return false;
		}
	}

	private record DeferredUpdate(String serverKey, UUID packetId, String packetSha, String url) {
	}

	private static volatile DeferredUpdate deferredUpdate;

	private static void scheduleDeferredUpdate(String serverKey, UUID packetId, String sha, String url) {
		deferredUpdate = new DeferredUpdate(serverKey, packetId, sha, url);

		try {
			ServerPackCache cache = new ServerPackCache();
			ServerPackCache.ServerPackMeta meta = cache.readMeta(serverKey).orElse(null);

			if (meta != null) {
				meta.packetSha1 = sha;
				meta.url = url;
				cache.writeMeta(serverKey, meta);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to record packet sha for deferred update", e);
		}

		PackUpdater.prefetchAsync(MinecraftClient.getInstance(), serverKey, url, sha);
	}

	/**
	 * Called when the PLAY phase starts: the prefetched pack update is NOT
	 * applied automatically (an automatic reload can interrupt the server's
	 * login checks and get the player kicked). Instead the player gets a
	 * clickable chat button and applies it whenever they are ready.
	 */
	public static void onPlayJoin(MinecraftClient client) {
		DeferredUpdate pending = deferredUpdate;
		deferredUpdate = null;

		if (pending == null || !pending.serverKey().equals(ServerPackCacheState.currentServerKey())) {
			return;
		}

		if (client.player != null) {
			client.player.sendMessage(Text.literal("Новый сервер-пак скачан в кэш. "), false);
			client.player.sendMessage(Text.literal("")
				.append(Text.literal("[Применить пак]").styled(style -> style
					.withColor(net.minecraft.util.Formatting.GREEN)
					.withBold(true)
					.withClickEvent(new net.minecraft.text.ClickEvent.RunCommand("/erp packapply"))
					.withHoverEvent(new net.minecraft.text.HoverEvent.ShowText(
						Text.literal("Применить обновление серверного пака (когда пройдёшь проверки)")))))
				.append(Text.literal("  ← нажми, когда пройдёшь проверки на сервере")), false);
		}
	}

	private static void showUpdateDialog(MinecraftClient client, String serverKey, UUID packId, String sha, String url) {
		ConfirmScreen screen = new ConfirmScreen(
			confirmed -> {
				client.setScreen(null);

				if (confirmed) {
					ElinotpohueLogger.LOGGER.info("User accepted server pack update {} for {}", sha.substring(0, 8), serverKey);

					if (client.player != null) {
						client.player.sendMessage(Text.literal("Скачивание обновления серверного пака..."), false);
					}

					PackUpdater.checkAsync(client, serverKey, false, true, packId, sha);
				} else {
					ElinotpohueLogger.LOGGER.info("User declined server pack update {} for {}", sha.substring(0, 8), serverKey);
					declinePack(client, packId);

					if (client.player != null) {
						client.player.sendMessage(Text.literal("Обновление серверного пака отклонено."), false);
					}
				}
			},
			Text.literal("Elinotpohue"),
			Text.literal("Доступно обновление серверного пака. Скачать?"),
			Text.literal("Скачать"),
			Text.literal("Не сейчас")
		);
		client.setScreen(screen);
	}

	private static void declinePack(MinecraftClient client, UUID packId) {
		try {
			ServerResourcePackManager manager = CachedPackManager.currentManager();

			if (manager != null) {
				ServerPackStates.reportDeclined(manager, packId);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to decline server pack update", e);
		}
	}

	/**
	 * Post-processing after vanilla downloads a pack: updates our per-server
	 * metadata, promotes/diffs versions, and re-applies overlays.
	 */
	public static void processVanillaDownload(ServerResourcePackManager manager, Collection<?> packs) {
		String serverKey = ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			ElinotpohueLogger.LOGGER.warn("Vanilla pack download finished but no server key is known, not caching");
			return;
		}

		for (Object entryObj : packs) {
			PackEntryAccessor entry = (PackEntryAccessor) entryObj;
			Path path = entry.elinotpohue$getPath();

			if (path == null || entry.elinotpohue$isDiscarded()) {
				continue;
			}

			try {
				String sha = entry.elinotpohue$getHash() != null ? entry.elinotpohue$getHash().toString() : HashUtil.sha1Hex(path);
				String url = entry.elinotpohue$getUrl() != null ? entry.elinotpohue$getUrl().toString() : null;
				UUID packId = entry.elinotpohue$getId();
				ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);
				ElinotpohueLogger.LOGGER.info("Vanilla download finished for {}: sha={}", serverKey, sha);

				if (meta != null && meta.baseSha1 != null && sha.equalsIgnoreCase(meta.baseSha1)) {
					CACHE.updateBasePackId(serverKey, packId.toString());
					continue;
				}

				if (meta == null || meta.baseSha1 == null) {
					CACHE.storeBase(serverKey, sha, url, packId.toString(), path);
					ElinotpohueLogger.LOGGER.info("Cached first server pack for {}", serverKey);
					continue;
				}

				boolean alreadyStored = Files.isRegularFile(CACHE.versionsDir(serverKey).resolve(sha + ".zip"));

				if (!alreadyStored) {
					CACHE.storeVersion(serverKey, sha, url, packId.toString(), path);
					ElinotpohueLogger.LOGGER.info("Cached new server pack version {} for {}", sha, serverKey);
				}

				if (ModConfig.get().showPreviewBeforeApply) {
					ensureDiffManifest(serverKey, sha);

					MinecraftClient.getInstance().execute(() -> {
						if (MinecraftClient.getInstance().player != null) {
							MinecraftClient.getInstance().player.sendMessage(Text.literal("Серверный пак обновлён — открыт предпросмотр изменений"), false);
						}

						MinecraftClient.getInstance().setScreen(new org.example.ronin.serverpackcache.gui.DiffScreen(null, MinecraftClient.getInstance(), serverKey, packId));
					});
				} else {
					CACHE.promoteVersionToBase(serverKey, packId.toString(), sha);
					CACHE.clearOverlay(serverKey);
				}
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Failed to cache downloaded server pack", e);
			}
		}
	}

	/**
	 * With an empty cache there is no meta yet, so "check update" and "apply
	 * pack" would have no URL to work with. Remember the URL/SHA the server just
	 * pushed so those actions can download the pack even before vanilla ever
	 * finishes a download we could learn from.
	 */
	private static void recordBootstrapMeta(String serverKey, String url, String sha) {
		try {
			ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElseGet(() -> {
				ServerPackCache.ServerPackMeta fresh = new ServerPackCache.ServerPackMeta();
				fresh.timestamp = System.currentTimeMillis();
				return fresh;
			});

			boolean changed = false;

			if (meta.url == null || !meta.url.equals(url)) {
				meta.url = url;
				changed = true;
			}

			if (sha != null && !sha.equalsIgnoreCase(meta.packetSha1)) {
				meta.packetSha1 = sha;
				changed = true;
			}

			if (changed) {
				CACHE.writeMeta(serverKey, meta);
				ElinotpohueLogger.LOGGER.info("Recorded pack URL for {} (cache was empty) so check/apply can fetch it", serverKey);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to record bootstrap pack meta", e);
		}
	}

	private static void recordMetaWhileBlocked(ServerInfo serverInfo, ResourcePackSendS2CPacket packet) {		try {
			String serverKey = serverInfo != null ? ServerPackCacheState.keyFor(serverInfo) : ServerPackCacheState.currentServerKey();

			if (serverKey == null || !isHttpUrl(packet.url())) {
				return;
			}

			ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);

			if (meta == null) {
				meta = new ServerPackCache.ServerPackMeta();
				meta.url = packet.url();
				meta.packetSha1 = HashUtil.normalizeSha1(packet.hash());
				meta.timestamp = System.currentTimeMillis();
				CACHE.writeMeta(serverKey, meta);
				ElinotpohueLogger.LOGGER.info("Recorded blocked pack URL for {} so it can be fetched after enabling packs", serverKey);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to record blocked pack meta", e);
		}
	}

	private static void ensureDiffManifest(String serverKey, String effectiveSha) throws IOException {
		DiffManifest manifest = DiffManifest.load(CACHE.diffManifestPath(serverKey));
		String currentBase = CACHE.readMeta(serverKey).map(meta -> meta.baseSha1).orElse(null);

		if (manifest != null && effectiveSha.equals(manifest.latestSha1()) && currentBase != null && currentBase.equals(manifest.baseSha1())) {
			return;
		}

		OverlayBuilder.DiffReport report = OverlayBuilder.diff(CACHE.basePath(serverKey), CACHE.versionsDir(serverKey).resolve(effectiveSha + ".zip"));
		manifest = new DiffManifest(currentBase, effectiveSha, report.entries());
		CACHE.saveDiffManifest(serverKey, manifest);
	}

	/**
	 * Makes sure the overlay and editor-overlay packs are live (or removed when
	 * their files are gone). Overlay ids are deterministic per server, so
	 * re-pushing replaces the previous entry instead of stacking.
	 */
	/**
	 * Adds a client-local pack (overlay/editor overlay/local base copy). Entries
	 * added while acceptance is PENDING are never accepted by vanilla, so they
	 * would silently never be activated (no reload, no APPLIED packet); accept
	 * the entry explicitly instead.
	 */
	public static void addLocalPack(ServerResourcePackManager manager, UUID id, Path file) {
		manager.addResourcePack(id, file);
		PackEntryAccessor entry = ServerPackStates.findEntry(manager, id);

		if (entry != null && !entry.elinotpohue$isAccepted()) {
			entry.elinotpohue$setAccepted(true);
		}
	}

	public static void ensureOverlays(ServerResourcePackManager manager) {
		if (manager == null) {
			return;
		}

		String serverKey = ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			return;
		}

		try {
			UUID overlayId = overlayId(serverKey);
			UUID editorOverlayId = editorOverlayId(serverKey);

			Path overlay = ModConfig.get().overlayEnabled ? CACHE.findOverlay(serverKey).orElse(null) : null;
			Path editorOverlay = CACHE.findEditorOverlay(serverKey).orElse(null);

			if (overlay != null && !org.example.ronin.serverpackcache.DeltaDownloader.fullyValid(overlay)) {
				ElinotpohueLogger.LOGGER.warn("Delta overlay for {} has broken entries; dropping it", serverKey);
				CACHE.clearOverlay(serverKey);
				overlay = null;
			}

			if (editorOverlay != null && !org.example.ronin.serverpackcache.DeltaDownloader.fullyValid(editorOverlay)) {
				ElinotpohueLogger.LOGGER.warn("Editor overlay for {} has broken entries; dropping it", serverKey);
				CACHE.clearEditorOverlay(serverKey);
				editorOverlay = null;
			}

			if (overlay != null) {
				addLocalPack(manager, overlayId, overlay);
				CachedPackManager.markPushed(overlayId);
			} else if (ServerPackStates.hasLivePack(manager, overlayId)) {
				manager.remove(overlayId);
			}

			if (editorOverlay != null) {
				addLocalPack(manager, editorOverlayId, editorOverlay);
				CachedPackManager.markPushed(editorOverlayId);
			} else if (ServerPackStates.hasLivePack(manager, editorOverlayId)) {
				manager.remove(editorOverlayId);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply overlays", e);
		}
	}

	public static UUID overlayId(String serverKey) {
		return UUID.nameUUIDFromBytes(("elinotpohue/overlay/" + serverKey).getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	public static UUID editorOverlayId(String serverKey) {
		return UUID.nameUUIDFromBytes(("elinotpohue/editor/" + serverKey).getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	public static void removeEditorOverlay(MinecraftClient client, String serverKey) {
		try {
			ServerResourcePackManager manager = CachedPackManager.currentManager();

			if (manager != null) {
				manager.remove(editorOverlayId(serverKey));
				ServerPackStates.firePackChanged(manager);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to remove editor overlay pack", e);
		}
	}

	public static void applyEditorOverlay(MinecraftClient client, String serverKey) {
		try {
			ServerResourcePackManager manager = CachedPackManager.currentManager();

			if (manager == null) {
				return;
			}

			if (CACHE.findEditorOverlay(serverKey)
					.filter(overlay -> org.example.ronin.serverpackcache.DeltaDownloader.fullyValid(overlay))
					.isPresent()) {
				CACHE.findEditorOverlay(serverKey).ifPresent(overlay -> {
					addLocalPack(manager, editorOverlayId(serverKey), overlay);
					CachedPackManager.markPushed(editorOverlayId(serverKey));
				});
			} else if (CACHE.findEditorOverlay(serverKey).isPresent()) {
				ElinotpohueLogger.LOGGER.warn("Editor overlay for {} is corrupt; dropping it", serverKey);
				CACHE.clearEditorOverlay(serverKey);
			}
			ServerPackStates.firePackChanged(manager);
			ElinotpohueLogger.LOGGER.info("Applied editor overlay for {}", serverKey);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply editor overlay", e);
		}
	}

	/**
	 * Re-applies base + overlays from the manager (used by the diff screen after
	 * the overlay or base changed on disk).
	 */
	public static void applyCached(MinecraftClient client, String serverKey, UUID packId) {
		try {
			ServerResourcePackLoader loader = client.getServerResourcePackProvider();

			if (loader == null) {
				return;
			}

			ServerResourcePackManager manager = ((ServerResourcePackLoaderAccessor) loader).elinotpohue$getManager();

			Path base = CACHE.basePath(serverKey);

			if (Files.isRegularFile(base) && !ServerPackStates.hasLivePack(manager, packId)) {
				addLocalPack(manager, packId, base);
			}

			CachedPackManager.markPushed(packId);
			ensureOverlays(manager);
			ServerPackStates.firePackChanged(manager);
			ElinotpohueLogger.LOGGER.info("Re-applied cached server pack for {}", serverKey);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply cached server pack", e);
		}
	}

	private static boolean isHttpUrl(String url) {
		String lower = url.toLowerCase(Locale.ROOT);
		return lower.startsWith("http://") || lower.startsWith("https://");
	}
}
