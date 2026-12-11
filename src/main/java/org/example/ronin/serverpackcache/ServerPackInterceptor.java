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
			return false;
		}

		if (serverInfo == null || serverInfo.getResourcePackPolicy() == ServerInfo.ResourcePackPolicy.DISABLED) {
			return false;
		}

		String serverKey = ServerPackCacheState.currentServerKey();

		if (serverKey == null) {
			return false;
		}

		String sha = HashUtil.normalizeSha1(packet.hash());
		UUID packId = packet.id();
		ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);

		if (meta == null || meta.baseSha1 == null || !Files.isRegularFile(CACHE.basePath(serverKey))) {
			return false;
		}

		String knownSha = meta.latestSha1 != null ? meta.latestSha1 : meta.baseSha1;
		boolean knownContent = (sha != null && (sha.equals(knownSha) || sha.equals(meta.baseSha1)))
			|| (sha == null && meta.url != null && meta.url.equals(url));

		if (!packId.equals(meta.basePackId) && !knownContent) {
			return false;
		}

		if (knownContent) {
			try {
				CACHE.updateBasePackId(serverKey, packId.toString());
			} catch (IOException e) {
				ElinotpohueLogger.LOGGER.warn("Failed to update base pack id", e);
			}

			MinecraftClient.getInstance().execute(() -> applyCached(client, serverKey, packId));
			return true;
		}

		if (ModConfig.get().autoAcceptUpdates) {
			startUpdateDownload(client, serverKey, packId, sha, url, connection);
		} else {
			MinecraftClient.getInstance().execute(() -> showUpdateDialog(client, serverKey, packId, sha, url, connection));
		}

		return true;
	}

	public static void applyCached(MinecraftClient client, String serverKey, UUID packId) {
		try {
			ServerResourcePackLoader loader = client.getServerResourcePackProvider();
			loader.acceptAll();
			loader.addResourcePack(packId, CACHE.basePath(serverKey));

			CACHE.findOverlay(serverKey).ifPresent(overlay ->
				loader.addResourcePack(overlayId(serverKey), overlay)
			);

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
				} else if (ModConfig.get().overlayEnabled && buildOverlay(serverKey, effectiveSha)) {
					ServerPackCache.ServerPackMeta updatedMeta = CACHE.readMeta(serverKey).orElse(null);
					int overlayFiles = updatedMeta != null ? updatedMeta.overlayFileCount : 0;
					long overlayBytes = updatedMeta != null ? updatedMeta.overlayBytes : 0L;
					note = " (оверлей: " + overlayFiles + " файл(ов), " + humanBytes(overlayBytes) + ")";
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

	private static boolean buildOverlay(String serverKey, String effectiveSha) {
		try {
			CACHE.rebuildOverlay(serverKey, null);
			DiffManifest manifest = DiffManifest.load(CACHE.diffManifestPath(serverKey));

			if (manifest == null || !effectiveSha.equals(manifest.latestSha1())) {
				OverlayBuilder.DiffReport report = OverlayBuilder.diff(CACHE.basePath(serverKey), CACHE.versionsDir(serverKey).resolve(effectiveSha + ".zip"));
				CACHE.saveDiffManifest(serverKey, new DiffManifest(CACHE.readMeta(serverKey).map(meta -> meta.baseSha1).orElse(null), effectiveSha, report.entries()));
			}

			return true;
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to build overlay, falling back to full pack", e);
			return false;
		}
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
			return;
		}

		try {
			String effectiveSha = shaFromServer != null ? shaFromServer : HashUtil.sha1Hex(downloadedFile);
			ServerPackCache.ServerPackMeta meta = CACHE.readMeta(serverKey).orElse(null);

			if (meta != null && effectiveSha.equals(meta.baseSha1)) {
				CACHE.updateBasePackId(serverKey, packId.toString());
				return;
			}

			if (meta == null || meta.baseSha1 == null) {
				CACHE.storeBase(serverKey, effectiveSha, url.toString(), packId.toString(), downloadedFile);
				ElinotpohueLogger.LOGGER.info("Cached first server pack for {}", serverKey);
			} else {
				CACHE.storeVersion(serverKey, effectiveSha, url.toString(), packId.toString(), downloadedFile);
				ElinotpohueLogger.LOGGER.info("Cached new server pack version {} for {}", effectiveSha, serverKey);
			}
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
