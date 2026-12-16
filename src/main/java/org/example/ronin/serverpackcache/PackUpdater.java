package org.example.ronin.serverpackcache;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.text.Text;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server may keep the same pack URL and even the same SHA-1 in the
 * ResourcePackSendS2CPacket while the file behind the URL has changed, so the
 * regular packet-level check never sees an update. This re-downloads the file
 * itself, compares SHA-1 against the cached base and force-applies a changed
 * pack through the vanilla pipeline.
 */
public final class PackUpdater {
	private static final long AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;
	private static final long PACKET_CHECK_INTERVAL_MS = 60L * 1000L;
	private static final Map<String, Long> lastAutoCheck = new ConcurrentHashMap<>();

	private PackUpdater() {
	}

	public static void checkAsync(MinecraftClient client, String serverKey, boolean quiet, boolean manual) {
		checkAsync(client, serverKey, quiet, manual, null, null);
	}

	public static void checkAsync(MinecraftClient client, String serverKey, boolean quiet, boolean manual,
			UUID packetId, String packetSha) {
		ServerPackCache.ServerPackMeta meta = new ServerPackCache().readMeta(serverKey).orElse(null);

		if (meta == null || meta.url == null || meta.url.isBlank()) {
			if (!quiet) {
				send(client, "Нет кэшированного пака для этого сервера.");
			}

			return;
		}

		if (!manual && !ModConfig.get().autoAcceptUpdates) {
			return;
		}

		if (!manual) {
			boolean packetDriven = packetId != null;
			long interval = packetDriven ? PACKET_CHECK_INTERVAL_MS : AUTO_CHECK_INTERVAL_MS;
			Long inFlight = lastAutoCheck.putIfAbsent(serverKey, System.currentTimeMillis());

			if (inFlight != null && System.currentTimeMillis() - inFlight < interval) {
				return;
			}

			if (!packetDriven) {
				long last = meta.lastUpdateCheck;

				if (last > 0 && System.currentTimeMillis() - last < AUTO_CHECK_INTERVAL_MS) {
					return;
				}
			}
		}

		if (!quiet) {
			send(client, "Проверяю обновление серверного пака...");
		}

		String url = meta.url;
		String baseSha1 = meta.baseSha1;
		String latestSha1 = meta.latestSha1;

		CompletableFuture.runAsync(() -> {
			Path temp = null;

			try {
				temp = Files.createTempFile("elinotpohue-pack", ".zip");

				boolean delta = false;

				try {
					delta = DeltaDownloader.downloadDelta(url, new ServerPackCache().basePath(serverKey), temp);
				} catch (Exception deltaError) {
					ElinotpohueLogger.LOGGER.info("Delta download unavailable, falling back to full download: {}",
						deltaError.toString());
				}

				if (!delta) {
					download(url, temp);
				}

				String sha = HashUtil.sha1Hex(temp);
				boolean alreadyCached = sha.equalsIgnoreCase(baseSha1)
					|| (latestSha1 != null && sha.equalsIgnoreCase(latestSha1));

				if (alreadyCached) {
					boolean stalePacketSha = packetSha != null && !sha.equalsIgnoreCase(packetSha);

					if (stalePacketSha && packetId != null) {
						Path source = new ServerPackCache().basePath(serverKey);
						seedVanillaCache(packetId, packetSha, source);
					}

					updateCheckTime(serverKey, sha, url, meta.basePackId, stalePacketSha ? packetSha : null);

					if (stalePacketSha) {
						forceReload(client, serverKey, packetId, packetSha, url, sha);
						send(client, "Сервер шлёт устаревший SHA пака — применил актуальный из кэша.");
					} else if (!quiet) {
						send(client, "Серверный пак актуален (" + sha.substring(0, 8) + ").");
					} else {
						ElinotpohueLogger.LOGGER.info("Pack check for {}: content sha={} is current", serverKey, sha);
					}

					Files.deleteIfExists(temp);
					return;
				}

				final Path downloaded = temp;
				final String finalSha = sha;

				MinecraftClient.getInstance().execute(() -> {
					applyUpdated(client, serverKey, downloaded, finalSha, url);

					if (packetId != null) {
						Path base = new ServerPackCache().basePath(serverKey);
						seedVanillaCache(packetId, packetSha != null ? packetSha : finalSha, base);

						if (packetSha == null) {
							updateCheckTime(serverKey, finalSha, url, null, null);
						} else {
							updateCheckTime(serverKey, finalSha, url, null, packetSha);
						}
					}
				});
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Pack update check failed for {}", serverKey, e);

				if (temp != null) {
					try {
						Files.deleteIfExists(temp);
					} catch (Exception ignored) {
					}
				}

				if (!quiet) {
					send(client, "Не удалось проверить обновление пака: " + e.getMessage());
				}
			}
		});
	}

	/**
	 * Vanilla caches packs at downloads/&lt;packId&gt;/&lt;sha1&gt;; seeding the
	 * server's stale packet SHA with the actual current content makes both the
	 * vanilla downloader and our cache-hit path serve the right pack without a
	 * doomed hash-mismatch download.
	 */
	private static void seedVanillaCache(UUID packId, String shaHex, Path source) {
		if (packId == null || shaHex == null || source == null || !Files.isRegularFile(source)) {
			return;
		}

		try {
			Path target = FabricLoader.getInstance().getGameDir()
				.resolve("downloads")
				.resolve(packId.toString())
				.resolve(shaHex.toLowerCase(Locale.ROOT));

			if (Files.isRegularFile(target)) {
				return;
			}

			Files.createDirectories(target.getParent());
			Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
			ElinotpohueLogger.LOGGER.info("Seeded vanilla pack cache {} with current content", target);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to seed vanilla pack cache", e);
		}
	}

	private static void forceReload(MinecraftClient client, String serverKey, UUID packetId, String packetSha,
			String url, String contentSha) {
		MinecraftClient.getInstance().execute(() -> {
			try {
				ServerResourcePackLoader loader = client.getServerResourcePackProvider();

				if (loader == null) {
					return;
				}

				CachedPackManager.removeAllInternal(loader);
				loader.acceptAll();
				loader.addResourcePack(packetId, new URL(url), packetSha.toLowerCase(Locale.ROOT));
				ElinotpohueLogger.LOGGER.info("Re-applied server pack for {} from seeded cache", serverKey);
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.error("Failed to re-apply server pack", e);
			}
		});
	}

	private static void updateCheckTime(String serverKey, String sha, String url, String packId, String packetSha) {
		try {
			ServerPackCache cache = new ServerPackCache();
			ServerPackCache.ServerPackMeta meta = cache.readMeta(serverKey).orElse(null);

			if (meta != null) {
				meta.lastUpdateCheck = System.currentTimeMillis();
				meta.latestSha1 = sha;
				meta.url = url;

				if (packetSha != null) {
					meta.packetSha1 = packetSha;
				}

				if (meta.basePackId == null && packId != null) {
					meta.basePackId = packId;
				}

				cache.writeMeta(serverKey, meta);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to update meta check time", e);
		}
	}

	/**
	 * Applies a freshly downloaded pack whose SHA-1 differs from the cached one:
	 * stores it as a version, promotes it to base, drops the live pack and pushes
	 * the new file through the vanilla pipeline (which picks our cached copy up
	 * by SHA-1 without re-downloading).
	 */
	private static void applyUpdated(MinecraftClient client, String serverKey, Path file, String sha, String url) {
		try {
			ServerPackCache cache = new ServerPackCache();
			ServerPackCache.ServerPackMeta meta = cache.readMeta(serverKey).orElse(null);
			String packId = meta != null && meta.basePackId != null ? meta.basePackId : UUID.randomUUID().toString();

			cache.storeVersion(serverKey, sha, url, packId, file);

			if (meta != null) {
				meta.lastUpdateCheck = System.currentTimeMillis();
			}

			Files.deleteIfExists(file);

			ServerResourcePackLoader loader = client.getServerResourcePackProvider();

			if (loader == null) {
				send(client, "Пак обновлён в кэше, но применить можно только на сервере.");
				return;
			}

			CachedPackManager.removeAllInternal(loader);
			cache.promoteVersionToBase(serverKey, packId, sha);
			cache.clearOverlay(serverKey);

			if (meta != null) {
				cache.writeMeta(serverKey, meta);
			}

			loader.acceptAll();
			loader.addResourcePack(UUID.nameUUIDFromBytes(packId.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
				new URL(url), sha.toLowerCase(Locale.ROOT));

			ElinotpohueLogger.LOGGER.info("Force-applied updated server pack for {}: sha={}", serverKey, sha);
			send(client, "Серверный пак обновлён и применяется (" + sha.substring(0, 8) + ").");
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply updated server pack", e);
			send(client, "Не удалось применить обновление пака: " + e.getMessage());
		}
	}

	private static void download(String url, Path target) throws Exception {
		HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
		connection.setInstanceFollowRedirects(true);
		connection.setConnectTimeout(15000);
		connection.setReadTimeout(60000);
		connection.setRequestProperty("User-Agent", "Minecraft/Elinotpohue");

		int status = connection.getResponseCode();

		if (status < 200 || status >= 300) {
			throw new java.io.IOException("HTTP " + status + " for " + url);
		}

		try (InputStream input = connection.getInputStream()) {
			Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			connection.disconnect();
		}
	}

	private static void send(MinecraftClient client, String message) {
		MinecraftClient mc = client != null ? client : MinecraftClient.getInstance();

		if (mc != null && mc.player != null) {
			mc.player.sendMessage(Text.literal(message), false);
		}
	}
}
