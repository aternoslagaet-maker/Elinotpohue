package org.example.ronin.serverpackcache;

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
import org.example.ronin.mixin.ServerResourcePackManagerAccessor;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.HashMap;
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
			ElinotpohueLogger.LOGGER.info("Server pack {} blocked by setting (declined)", packet.id());

			if (connection.isOpen()) {
				connection.send(new net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket(
					packet.id(), net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket.Status.DECLINED));
			}

			return true;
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

		String sha = HashUtil.normalizeSha1(packet.hash());

		if (sha == null) {
			return false;
		}

		ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);

		if (meta == null || meta.baseSha1 == null || !Files.isRegularFile(CACHE.basePath(serverKey))) {
			return false;
		}

		boolean known = sha.equalsIgnoreCase(meta.baseSha1)
			|| (meta.latestSha1 != null && sha.equalsIgnoreCase(meta.latestSha1));

		if (known) {
			return false;
		}

		ElinotpohueLogger.LOGGER.info("New server pack version for {}: sha={} (base={}, latest={})", serverKey, sha, meta.baseSha1, meta.latestSha1);

		if (ModConfig.get().autoAcceptUpdates) {
			ElinotpohueLogger.LOGGER.info("Auto-accept is on, letting vanilla download the update");
			return false;
		}

		MinecraftClient.getInstance().execute(() -> showUpdateDialog(client, serverKey, packet.id(), sha, url));
		return true;
	}

	private static void showUpdateDialog(MinecraftClient client, String serverKey, UUID packId, String sha, String url) {
		ConfirmScreen screen = new ConfirmScreen(
			confirmed -> {
				client.setScreen(null);

				if (confirmed) {
					startUpdateDownload(client, serverKey, packId, sha, url);
				} else {
					keepOldVersion(client, serverKey, packId);

					if (client.player != null) {
						client.player.sendMessage(Text.literal("Остались на старой версии серверного пака."), false);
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

	public static void startUpdateDownload(MinecraftClient client, String serverKey, UUID packId, String sha, String url) {
		if (client.player != null) {
			client.player.sendMessage(Text.literal("Скачивание обновления серверного пака..."), false);
		}

		CompletableFuture.runAsync(() -> {
			Path temp = null;

			try {
				temp = Files.createTempFile("elinotpohue-download-", ".zip");
				PackDownloader.download(url, sha, minecraftHeaders(client), temp);

				Path cachedCopy = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()
					.resolve("downloads")
					.resolve(packId.toString())
					.resolve(sha.toLowerCase(Locale.ROOT));
				Files.createDirectories(cachedCopy.getParent());
				Files.copy(temp, cachedCopy, StandardCopyOption.REPLACE_EXISTING);

				CACHE.storeVersion(serverKey, sha, url, packId.toString(), temp);
				Files.deleteIfExists(temp);
				temp = null;

				String finalSha = sha;
				boolean previewAfterDownload = ModConfig.get().showPreviewBeforeApply;

				MinecraftClient.getInstance().execute(() -> {
					applyLocalPack(client, serverKey, packId, cachedCopy);

					if (client.player != null) {
						client.player.sendMessage(Text.literal("Серверный пак обновлён (SHA-1 " + finalSha.substring(0, 8) + "…)"), false);
					}

					if (previewAfterDownload) {
						client.setScreen(new org.example.ronin.serverpackcache.gui.DiffScreen(null, client, serverKey, packId));
					}
				});
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.error("Failed to download server pack update", e);

				if (temp != null) {
					try {
						Files.deleteIfExists(temp);
					} catch (IOException ignored) {
					}
				}

				MinecraftClient.getInstance().execute(() -> {
					ServerResourcePackManager manager = CachedPackManager.currentManager();

					if (manager != null) {
						ServerResourcePackManagerAccessor.elinotpohue$reportDownloadFailed(manager, packId);
					}

					if (client.player != null) {
						client.player.sendMessage(Text.literal("Не удалось скачать серверный пак: " + e.getMessage()), false);
					}
				});
			}
		});
	}

	private static void keepOldVersion(MinecraftClient client, String serverKey, UUID packId) {
		try {
			ServerResourcePackLoader loader = client.getServerResourcePackProvider();

			if (loader == null) {
				return;
			}

			ServerResourcePackManager manager = ((ServerResourcePackLoaderAccessor) loader).elinotpohue$getManager();
			loader.acceptAll();
			ServerResourcePackManagerAccessor.elinotpohue$reportAccepted(manager, packId);
			ServerResourcePackManagerAccessor.elinotpohue$reportDownloaded(manager, packId);
			manager.addResourcePack(packId, CACHE.basePath(serverKey));
			ensureOverlays(manager);
			((ServerResourcePackManagerAccessor) manager).elinotpohue$onPackChanged();
			ElinotpohueLogger.LOGGER.info("Applied cached pack {} for {} after user declined update", packId, serverKey);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply cached server pack", e);
		}
	}

	/**
	 * Pushes a specific local file as the live pack (used after our own update
	 * download), then re-applies overlays.
	 */
	private static void applyLocalPack(MinecraftClient client, String serverKey, UUID packId, Path file) {
		try {
			ServerResourcePackLoader loader = client.getServerResourcePackProvider();

			if (loader == null) {
				return;
			}

			ServerResourcePackManager manager = ((ServerResourcePackLoaderAccessor) loader).elinotpohue$getManager();
			loader.acceptAll();
			ServerResourcePackManagerAccessor.elinotpohue$reportAccepted(manager, packId);
			ServerResourcePackManagerAccessor.elinotpohue$reportDownloaded(manager, packId);
			manager.addResourcePack(packId, file);
			CachedPackManager.markPushed(packId);
			ensureOverlays(manager);
			((ServerResourcePackManagerAccessor) manager).elinotpohue$onPackChanged();
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply downloaded server pack", e);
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

			if (overlay != null) {
				manager.addResourcePack(overlayId, overlay);
				CachedPackManager.markPushed(overlayId);
			} else if (ServerResourcePackManagerAccessor.elinotpohue$hasLivePack(manager, overlayId)) {
				manager.remove(overlayId);
			}

			if (editorOverlay != null) {
				manager.addResourcePack(editorOverlayId, editorOverlay);
				CachedPackManager.markPushed(editorOverlayId);
			} else if (ServerResourcePackManagerAccessor.elinotpohue$hasLivePack(manager, editorOverlayId)) {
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
				((ServerResourcePackManagerAccessor) manager).elinotpohue$onPackChanged();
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

			CACHE.findEditorOverlay(serverKey).ifPresent(overlay -> {
				manager.addResourcePack(editorOverlayId(serverKey), overlay);
				CachedPackManager.markPushed(editorOverlayId(serverKey));
			});
			((ServerResourcePackManagerAccessor) manager).elinotpohue$onPackChanged();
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
			loader.acceptAll();

			Path base = CACHE.basePath(serverKey);

			if (Files.isRegularFile(base) && !ServerResourcePackManagerAccessor.elinotpohue$hasLivePack(manager, packId)) {
				manager.addResourcePack(packId, base);
			}

			CachedPackManager.markPushed(packId);
			ensureOverlays(manager);
			((ServerResourcePackManagerAccessor) manager).elinotpohue$onPackChanged();
			ElinotpohueLogger.LOGGER.info("Re-applied cached server pack for {}", serverKey);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply cached server pack", e);
		}
	}

	private static Map<String, String> minecraftHeaders(MinecraftClient client) {
		Map<String, String> headers = new HashMap<>();

		try {
			headers.put("X-Minecraft-Version", net.minecraft.SharedConstants.getGameVersion().name());

			if (client.getSession() != null) {
				headers.put("X-Minecraft-Username", client.getSession().getUsername());
				headers.put("X-Minecraft-UUID", client.getSession().getUuidOrNull().toString().replace("-", ""));
			}
		} catch (Throwable ignored) {
		}

		return headers;
	}

	private static boolean isHttpUrl(String url) {
		String lower = url.toLowerCase(Locale.ROOT);
		return lower.startsWith("http://") || lower.startsWith("https://");
	}
}
