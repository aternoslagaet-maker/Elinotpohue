package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;
import net.minecraft.text.Text;
import org.example.ronin.mixin.PackEntryAccessor;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.minecraft.util.Downloader;

import com.google.common.hash.HashCode;

public final class ServerPackInterceptor {
	private static final ServerPackCache CACHE = new ServerPackCache();

	private ServerPackInterceptor() {
	}

	public static ServerPackCache cache() {
		return CACHE;
	}

	public static boolean intercept(MinecraftClient client, ServerInfo serverInfo, ClientConnection connection, ResourcePackSendS2CPacket packet) {
		String url = packet.url();

		if (!isHttpUrl(url)) {
			ElinotpohueLogger.LOGGER.info("Pack URL is not http(s), skipping cache: {}", url);
			return false;
		}

		if (serverInfo == null || serverInfo.getResourcePackPolicy() == ServerInfo.ResourcePackPolicy.DISABLED) {
			ElinotpohueLogger.LOGGER.info("No server info or pack policy DISABLED, skipping cache");
			return false;
		}

		String serverKey = keyFor(serverInfo) != null ? keyFor(serverInfo) : ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			ElinotpohueLogger.LOGGER.info("No server key available, skipping cache");
			return false;
		}

		String sha = HashUtil.normalizeSha1(packet.hash());
		UUID packId = packet.id();
		ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);
		ElinotpohueLogger.LOGGER.info("Pack send: serverKey={}, sha={}, url={}, cachedBase={}, cachedLatest={}",
			serverKey, sha, url, meta != null ? meta.baseSha1 : null, meta != null ? meta.latestSha1 : null);

		if (meta == null || meta.baseSha1 == null || !Files.isRegularFile(CACHE.basePath(serverKey))) {
			ElinotpohueLogger.LOGGER.info("No cached base pack, using vanilla download (it will be cached)");
			return false;
		}

		String knownSha = meta.latestSha1 != null ? meta.latestSha1 : meta.baseSha1;
		boolean knownContent = (sha != null && (sha.equals(knownSha) || sha.equals(meta.baseSha1)))
			|| (sha == null && meta.url != null && meta.url.equals(url));

		if (!packId.equals(meta.basePackId) && !knownContent) {
			ElinotpohueLogger.LOGGER.info("Unknown pack id {} and no content match, using vanilla download", packId);
			return false;
		}

		if (knownContent) {
			try {
				CACHE.updateBasePackId(serverKey, packId.toString());
			} catch (IOException e) {
				ElinotpohueLogger.LOGGER.warn("Failed to update base pack id", e);
			}

			if (sha != null) {
				seedVanillaCache(serverKey, sha, packId);
				ElinotpohueLogger.LOGGER.info("CACHE HIT: seeded vanilla cache, letting vanilla apply pack {} without downloading", serverKey);
				return false;
			}

			ElinotpohueLogger.LOGGER.info("CACHE HIT: applying local pack {} without downloading (server sent no SHA-1)", serverKey);
			MinecraftClient.getInstance().execute(() -> applyCached(client, serverKey, packId));
			return true;
		}

		ElinotpohueLogger.LOGGER.info("New pack version detected (sha={} vs latest={})", sha, knownSha);

		if (ModConfig.get().autoAcceptUpdates) {
			startUpdateDownload(client, serverKey, packId, sha, url, connection);
		} else {
			MinecraftClient.getInstance().execute(() -> showUpdateDialog(client, serverKey, packId, sha, url, connection));
		}

		return true;
	}

	private static final java.util.Set<String> APPLIED_OVERLAY_SIGNATURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

	public static void seedVanillaCache(String serverKey, String sha, UUID packId) {
		try {
			ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);

			if (meta == null) {
				return;
			}

			Path source;
			Path versionsFile = CACHE.versionsDir(serverKey).resolve(sha + ".zip");

			if (sha.equals(meta.baseSha1) || !Files.isRegularFile(versionsFile)) {
				source = CACHE.basePath(serverKey);
			} else {
				source = versionsFile;
			}

			if (!Files.isRegularFile(source)) {
				return;
			}

			Path downloads = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("downloads");
			Path target = downloads.resolve(packId.toString()).resolve(sha);

			if (Files.isRegularFile(target) && Files.size(target) == Files.size(source)) {
				return;
			}

			Files.createDirectories(target.getParent());
			Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			ElinotpohueLogger.LOGGER.info("Seeded vanilla pack cache {} with {}", target, source.getFileName());
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to seed vanilla pack cache, vanilla will download from URL", e);
		}
	}

	public static void applyOverlaysIfNeeded(MinecraftClient client, String serverKey) {
		try {
			String overlaySha = CACHE.overlaySha1(serverKey);
			String editorSha = CACHE.editorOverlaySha1(serverKey);
			String signature = serverKey + "/" + overlaySha + "/" + editorSha;

			if (!APPLIED_OVERLAY_SIGNATURES.add(signature)) {
				return;
			}

			ServerResourcePackLoader loader = client.getServerResourcePackProvider();

			if (ModConfig.get().overlayEnabled) {
				CACHE.findOverlay(serverKey).ifPresent(overlay ->
					loader.addResourcePack(overlayId(serverKey), overlay)
				);
			}

			CACHE.findEditorOverlay(serverKey).ifPresent(editorOverlay ->
				loader.addResourcePack(editorOverlayId(serverKey), editorOverlay)
			);

			ElinotpohueLogger.LOGGER.info("Applied overlays for {}", serverKey);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply overlays", e);
		}
	}

	public static void applyCached(MinecraftClient client, String serverKey, UUID packId) {
		try {
			ServerResourcePackLoader loader = client.getServerResourcePackProvider();
			loader.acceptAll();
			loader.addResourcePack(packId, CACHE.basePath(serverKey));

			if (ModConfig.get().overlayEnabled) {
				CACHE.findOverlay(serverKey).ifPresent(overlay ->
					loader.addResourcePack(overlayId(serverKey), overlay)
				);
			}

			CACHE.findEditorOverlay(serverKey).ifPresent(editorOverlay ->
				loader.addResourcePack(editorOverlayId(serverKey), editorOverlay)
			);

			ElinotpohueLogger.LOGGER.info("Applied cached server pack for {} without downloading", serverKey);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply cached server pack", e);
		}
	}

	public static UUID overlayId(String serverKey) {
		String overlaySha = CACHE.overlaySha1(serverKey);
		String seed = "elinotpohue/overlay/" + serverKey + "/" + (overlaySha != null ? overlaySha : "none");
		return UUID.nameUUIDFromBytes(seed.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	public static UUID editorOverlayId(String serverKey) {
		String editorSha = CACHE.editorOverlaySha1(serverKey);
		String seed = "elinotpohue/editor/" + serverKey + "/" + (editorSha != null ? editorSha : "none");
		return UUID.nameUUIDFromBytes(seed.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	public static void removeEditorOverlay(MinecraftClient client, String serverKey) {
		try {
			client.getServerResourcePackProvider().remove(editorOverlayId(serverKey));
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to remove editor overlay pack", e);
		}
	}

	public static void applyEditorOverlay(MinecraftClient client, String serverKey) {
		try {
			ServerResourcePackLoader loader = client.getServerResourcePackProvider();
			CACHE.findEditorOverlay(serverKey).ifPresent(overlay ->
				loader.addResourcePack(editorOverlayId(serverKey), overlay)
			);
			ElinotpohueLogger.LOGGER.info("Re-applied editor overlay for {}", serverKey);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply editor overlay", e);
		}
	}

	private static void showUpdateDialog(MinecraftClient client, String serverKey, UUID packId, String sha, String url, ClientConnection connection) {
		ConfirmScreen screen = new ConfirmScreen(
			confirmed -> {
				client.setScreen(null);

				if (confirmed) {
					startUpdateDownload(client, serverKey, packId, sha, url, connection);
				} else {
					applyCached(client, serverKey, packId);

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

	public static void startUpdateDownload(MinecraftClient client, String serverKey, UUID packId, String sha, String url, ClientConnection connection) {
		if (client.player != null) {
			client.player.sendMessage(Text.literal("Скачивание обновления серверного пака..."), false);
		}

		java.util.concurrent.CompletableFuture.runAsync(() -> {
			Path temp = null;

			try {
				temp = Files.createTempFile("elinotpohue-download-", ".zip");
				PackDownloader.download(url, sha, minecraftHeaders(client), temp);

				ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);
				boolean hadBase = meta != null && meta.baseSha1 != null && Files.isRegularFile(CACHE.basePath(serverKey));
				String effectiveSha = sha != null ? sha : HashUtil.sha1Hex(temp);

				if (hadBase && effectiveSha.equals(meta.baseSha1)) {
					Files.deleteIfExists(temp);
					MinecraftClient.getInstance().execute(() -> {
						applyCached(client, serverKey, packId);

						if (client.player != null) {
							client.player.sendMessage(Text.literal("Серверный пак не изменился."), false);
						}
					});
					return;
				}

				CACHE.storeVersion(serverKey, effectiveSha, url, packId.toString(), temp);
				Files.deleteIfExists(temp);
				temp = null;

				String note;
				boolean previewAfterDownload = ModConfig.get().showPreviewBeforeApply;

				if (!hadBase) {
					CACHE.promoteVersionToBase(serverKey, packId.toString(), effectiveSha);
					CACHE.clearOverlay(serverKey);
					note = "";
				} else if (previewAfterDownload) {
					DiffManifest manifest = ensureDiffManifest(serverKey, effectiveSha);
					int changedFiles = manifest != null ? manifest.entries().size() : 0;
					note = " (" + changedFiles + " изменённых файл(ов))";
				} else {
					CACHE.promoteVersionToBase(serverKey, packId.toString(), effectiveSha);
					CACHE.clearOverlay(serverKey);
					note = "";
					previewAfterDownload = false;
				}

				final boolean openPreview = previewAfterDownload;
				String finalNote = note;

				MinecraftClient.getInstance().execute(() -> {
					if (openPreview) {
						CACHE.clearOverlay(serverKey);
						applyCached(client, serverKey, packId);

						if (client.player != null) {
							client.player.sendMessage(Text.literal("Серверный пак обновлён" + finalNote + " — открываю предпросмотр"), false);
						}

						client.setScreen(new org.example.ronin.serverpackcache.gui.DiffScreen(null, client, serverKey, packId));
						return;
					}

					applyCached(client, serverKey, packId);

					if (client.player != null) {
						client.player.sendMessage(Text.literal("Серверный пак обновлён" + finalNote), false);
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
					if (connection != null && connection.isOpen()) {
						connection.send(new ResourcePackStatusC2SPacket(packId, ResourcePackStatusC2SPacket.Status.FAILED_DOWNLOAD));
					}

					if (client.player != null) {
						client.player.sendMessage(Text.literal("Не удалось скачать серверный пак: " + e.getMessage()), false);
					}
				});
			}
		});
	}

	private static DiffManifest ensureDiffManifest(String serverKey, String effectiveSha) throws IOException {
		DiffManifest manifest = DiffManifest.load(CACHE.diffManifestPath(serverKey));
		String currentBase = CACHE.readMeta(serverKey).map(meta -> meta.baseSha1).orElse(null);

		if (manifest != null && effectiveSha.equals(manifest.latestSha1()) && currentBase != null && currentBase.equals(manifest.baseSha1())) {
			return manifest;
		}

		OverlayBuilder.DiffReport report = OverlayBuilder.diff(CACHE.basePath(serverKey), CACHE.versionsDir(serverKey).resolve(effectiveSha + ".zip"));
		manifest = new DiffManifest(currentBase, effectiveSha, report.entries());
		CACHE.saveDiffManifest(serverKey, manifest);
		return manifest;
	}

	public static void cacheVanillaDownload(Collection<Object> packs, Downloader.DownloadResult result) {
		for (Object entryObj : packs) {
			PackEntryAccessor entry = (PackEntryAccessor) entryObj;
			Path path = result.downloaded().get(entry.elinotpohue$getId());

			if (path == null) {
				continue;
			}

			HashCode hash = entry.elinotpohue$getHash();
			String shaFromServer = hash != null ? hash.toString() : null;
			URL url = entry.elinotpohue$getUrl();
			cacheVanillaDownload(entry.elinotpohue$getId(), url, shaFromServer, path);
		}
	}

	public static void cacheVanillaDownload(UUID packId, URL url, String shaFromServer, Path downloadedFile) {
		String serverKey = ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			ElinotpohueLogger.LOGGER.warn("Vanilla pack download finished but no server key is known, not caching");
			return;
		}

		try {
			String effectiveSha = shaFromServer != null ? shaFromServer : HashUtil.sha1Hex(downloadedFile);
			ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);
			ElinotpohueLogger.LOGGER.info("Vanilla download finished for {}: sha={}", serverKey, effectiveSha);

			if (meta != null && effectiveSha.equals(meta.baseSha1)) {
				CACHE.updateBasePackId(serverKey, packId.toString());
			} else if (meta == null || meta.baseSha1 == null) {
				CACHE.storeBase(serverKey, effectiveSha, url.toString(), packId.toString(), downloadedFile);
				ElinotpohueLogger.LOGGER.info("Cached first server pack for {}", serverKey);
			} else {
				CACHE.storeVersion(serverKey, effectiveSha, url.toString(), packId.toString(), downloadedFile);
				ElinotpohueLogger.LOGGER.info("Cached new server pack version {} for {}", effectiveSha, serverKey);
			}

			applyOverlaysIfNeeded(MinecraftClient.getInstance(), serverKey);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to cache downloaded server pack", e);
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

	private static String keyFor(ServerInfo info) {
		return ServerPackCacheState.keyFor(info);
	}

	private static boolean isHttpUrl(String url) {
		String lower = url.toLowerCase(Locale.ROOT);
		return lower.startsWith("http://") || lower.startsWith("https://");
	}

	private static String humanBytes(long bytes) {
		if (bytes < 1024) {
			return bytes + " Б";
		}

		if (bytes < 1024 * 1024) {
			return String.format(Locale.ROOT, "%.1f КБ", bytes / 1024.0);
		}

		return String.format(Locale.ROOT, "%.1f МБ", bytes / 1048576.0);
	}
}
