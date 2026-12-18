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
		ServerPackCache cache = new ServerPackCache();
		ServerPackCache.ServerPackMeta meta = cache.readMeta(serverKey).orElse(null);
		Path baseFile = cache.basePath(serverKey);

		if (meta != null && (!meta.knownBadContent || manual) && Files.isRegularFile(baseFile) && !DeltaDownloader.fullyValid(baseFile)) {
			ElinotpohueLogger.LOGGER.warn("Cached pack for {} is corrupt; wiping cache and re-downloading", serverKey);

			if (!quiet) {
				send(client, "Кэш пака повреждён — скачаю пак заново.");
			}

			String savedUrl = meta.url;

			org.example.ronin.serverpackcache.CachedPackManager.purgeVanillaDownloadCache(meta.basePackId);

			try {
				cache.deleteServerCache(serverKey);
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Failed to wipe corrupt pack cache", e);
			}

			meta = new ServerPackCache.ServerPackMeta();
			meta.url = savedUrl;
		}

		if (meta == null || meta.url == null || meta.url.isBlank()) {
			if (!quiet) {
				send(client, "Кэша пака для этого сервера нет. Зайди на сервер — мод запомнит адрес пака, после этого «Проверить обновление» скачает его.");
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

			if (ModConfig.get().blockServerPacks) {
				send(client, "⚠ Серверные паки заблокированы в настройках Elinotpohue — пак не применится, пока не включишь их обратно.");
			}
		}

		String url = meta.url;
		String baseSha1 = meta.baseSha1;
		String latestSha1 = meta.latestSha1;
		final ServerPackCache.ServerPackMeta fmeta = meta;

		final String fetchUrl = manual ? cacheBust(url) : url;

		CompletableFuture.runAsync(() -> {
			Path temp = null;

			try {
				temp = Files.createTempFile("elinotpohue-pack", ".zip");

				boolean delta = false;

				try {
					delta = DeltaDownloader.downloadDelta(fetchUrl, new ServerPackCache().basePath(serverKey), temp);
				} catch (Exception deltaError) {
					ElinotpohueLogger.LOGGER.info("Delta download unavailable, falling back to full download: {}",
						deltaError.toString());
				}

				if (!delta) {
					download(fetchUrl, temp);
				}

				String sha = HashUtil.sha1Hex(temp);
				boolean freshValid = DeltaDownloader.fullyValid(temp);
				boolean alreadyCached = sha.equalsIgnoreCase(baseSha1)
					|| (latestSha1 != null && sha.equalsIgnoreCase(latestSha1));

				if (!freshValid) {
					ElinotpohueLogger.LOGGER.warn("Freshly downloaded pack for {} is still invalid (broken PNG/zip on the server side)", serverKey);

					try {
						ServerPackCache markCache = new ServerPackCache();
						ServerPackCache.ServerPackMeta markMeta = markCache.readMeta(serverKey).orElse(null);

						if (markMeta != null) {
							markMeta.knownBadContent = true;
							markCache.writeMeta(serverKey, markMeta);
						}
					} catch (Exception ignored) {
					}

					if (!quiet) {
						send(client, "Скачанный пак тоже битый (битые PNG на стороне сервера) — применил как есть, перекачка не поможет.");
					}
				} else {
					try {
						ServerPackCache markCache = new ServerPackCache();
						ServerPackCache.ServerPackMeta markMeta = markCache.readMeta(serverKey).orElse(null);

						if (markMeta != null && markMeta.knownBadContent) {
							markMeta.knownBadContent = false;
							markCache.writeMeta(serverKey, markMeta);
						}
					} catch (Exception ignored) {
					}
				}

				if (alreadyCached) {
					if (freshValid && !DeltaDownloader.fullyValid(baseFile)) {
						try {
							Files.createDirectories(baseFile.getParent());
							Files.copy(temp, baseFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

							ServerPackCache repairCache = new ServerPackCache();
							ServerPackCache.ServerPackMeta repairMeta = repairCache.readMeta(serverKey).orElse(null);

							if (repairMeta != null && repairMeta.knownBadContent) {
								repairMeta.knownBadContent = false;
								repairCache.writeMeta(serverKey, repairMeta);
							}

							if (!quiet) {
								send(client, "Заменил битый кэш пака заново скачанной копией.");
							}
						} catch (Exception e) {
							ElinotpohueLogger.LOGGER.warn("Failed to replace corrupt cached pack for {}", serverKey, e);
						}
					}

					boolean stalePacketSha = packetSha != null && !sha.equalsIgnoreCase(packetSha);

					if (stalePacketSha && packetId != null) {
						Path source = new ServerPackCache().basePath(serverKey);
						seedVanillaCache(packetId, packetSha, source);
					}

					updateCheckTime(serverKey, sha, url, fmeta.basePackId, stalePacketSha ? packetSha : null);

					if (stalePacketSha) {
						forceReload(client, serverKey, packetId, packetSha, url, sha);
						send(client, "Сервер шлёт устаревший SHA пака — применил актуальный из кэша.");
					} else if (!quiet) {
						send(client, "Серверный пак актуален (sha=" + sha.substring(0, 8) + "). Если сервер точно менял пак — перезайди, чтобы получить новый адрес пака.");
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
			Files.deleteIfExists(file);

			applyStoredVersion(client, serverKey, sha, url);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.error("Failed to apply updated server pack", e);
			send(client, "Не удалось применить обновление пака: " + e.getMessage());
		}
	}

	/**
	 * Pushes an already stored version (prefetched earlier) through the vanilla
	 * pipeline: promotes it to base, drops live packs and re-adds the pack, which
	 * is then served from our cache instead of being downloaded.
	 */
	private static void applyStoredVersion(MinecraftClient client, String serverKey, String sha, String url) {
		try {
			ServerPackCache cache = new ServerPackCache();
			ServerPackCache.ServerPackMeta meta = cache.readMeta(serverKey).orElse(null);
			String packId = meta != null && meta.basePackId != null ? meta.basePackId : UUID.randomUUID().toString();

			if (meta != null) {
				meta.lastUpdateCheck = System.currentTimeMillis();
			}

			ServerResourcePackLoader loader = client.getServerResourcePackProvider();

			if (loader == null) {
				send(client, "Пак обновлён в кэше, но применить можно только на сервере.");
				return;
			}

			CachedPackManager.removeAllInternal(loader);
			org.example.ronin.serverpackcache.CachedPackManager.purgeVanillaDownloadCache(packId);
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

	/**
	 * Downloads the newest pack in the background (delta when possible) and only
	 * stores it as a cached version, without touching the live pack. Used while
	 * the player is still going through server-side login checks.
	 */
	public static void prefetchAsync(MinecraftClient client, String serverKey, String url, String packetSha) {
		CompletableFuture.runAsync(() -> {
			Path temp = null;

			try {
				ServerPackCache cache = new ServerPackCache();
				Path versionFile = packetSha != null ? cache.versionsDir(serverKey).resolve(packetSha + ".zip") : null;

				if (versionFile != null && Files.isRegularFile(versionFile)) {
					return;
				}

				temp = Files.createTempFile("elinotpohue-pack", ".zip");

				boolean delta = false;

				try {
					delta = DeltaDownloader.downloadDelta(url, cache.basePath(serverKey), temp);
				} catch (Exception deltaError) {
					ElinotpohueLogger.LOGGER.info("Delta prefetch unavailable, falling back to full download: {}",
						deltaError.toString());
				}

				if (!delta) {
					download(url, temp);
				}

				String sha = HashUtil.sha1Hex(temp);
				String storedLatest = cache.readMeta(serverKey).map(meta -> meta.latestSha1).orElse(null);
				Path stored = cache.versionsDir(serverKey).resolve(sha + ".zip");

				if (Files.isRegularFile(stored) && sha.equalsIgnoreCase(storedLatest)) {
					return;
				}

				String packId = cache.readMeta(serverKey).map(meta -> meta.basePackId).orElse(null);
				cache.storeVersion(serverKey, sha, url, packId, temp);
				ElinotpohueLogger.LOGGER.info("Prefetched server pack update for {}: sha={}", serverKey, sha);
				send(client, "Обновление сервер-пака скачано в кэш (применю после входа).");
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Prefetch of server pack update failed", e);
			} finally {
				if (temp != null) {
					try {
						Files.deleteIfExists(temp);
					} catch (Exception ignored) {
					}
				}
			}
		});
	}

	/**
	 * Applies the version prepared by {@link #prefetchAsync} (or the freshest
	 * stored one). Called some time after joining, once the login checks are
	 * done, so the reload never interrupts the authentication stages.
	 */
	public static void applyDeferred(MinecraftClient client, String serverKey, UUID packetId, String packetSha, String url) {
		try {
			ServerPackCache cache = new ServerPackCache();
			Path latest = cache.latestVersionPath(serverKey).orElse(null);
			String baseSha = cache.readMeta(serverKey).map(meta -> meta.baseSha1).orElse(null);

			if (latest == null || (baseSha != null && latest.getFileName().toString().equalsIgnoreCase(baseSha + ".zip"))) {
				checkAsync(client, serverKey, false, true, packetId, packetSha);
				return;
			}

			String name = latest.getFileName().toString();
			String sha = name.substring(0, name.length() - 4);

			MinecraftClient.getInstance().execute(() -> {
				if (client.player == null || client.world == null) {
					return;
				}

				applyStoredVersion(client, serverKey, sha, url);

				if (packetId != null) {
					seedVanillaCache(packetId, packetSha != null ? packetSha : sha, cache.basePath(serverKey));
				}
			});
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Deferred pack apply failed for {}", serverKey, e);
		}
	}

	/**
	 * Manual one-click apply of a prefetched pack update, triggered from chat or
	 * the settings button. Never runs during login — the user invokes it.
	 */
	public static void applyDeferredNow(MinecraftClient client, String serverKey) {
		try {
			ServerPackCache cache = new ServerPackCache();
			ServerPackCache.ServerPackMeta meta = cache.readMeta(serverKey).orElse(null);

			if (meta == null || meta.url == null || meta.url.isBlank()) {
				send(client, "Кэша пака нет — пробую скачать пак по адресу от сервера...");
				checkAsync(client, serverKey, false, true);
				return;
			}

			applyDeferred(client, serverKey, null, meta.packetSha1, meta.url);
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Manual pack apply failed for {}", serverKey, e);
		}
	}

	private static void download(String url, Path target) throws Exception {
		HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
		connection.setInstanceFollowRedirects(true);
		connection.setConnectTimeout(15000);
		connection.setReadTimeout(60000);
		connection.setRequestProperty("User-Agent", "Minecraft/Elinotpohue");
		connection.setRequestProperty("Cache-Control", "no-cache");
		connection.setRequestProperty("Pragma", "no-cache");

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

	/**
	 * Manual update checks must never see a cached CDN/proxy copy: append a
	 * one-shot query parameter so intermediate caches re-fetch from the origin.
	 */
	private static String cacheBust(String url) {
		if (url == null) {
			return null;
		}

		long stamp = System.currentTimeMillis();
		String separator = url.contains("?") ? "&" : "?";

		return url + separator + "elinotpohue_cb=" + stamp;
	}

	static void send(MinecraftClient client, String message) {
		MinecraftClient mc = client != null ? client : MinecraftClient.getInstance();

		if (mc == null || mc.player == null) {
			return;
		}

		if (mc.isOnThread()) {
			mc.player.sendMessage(Text.literal(message), false);
		} else {
			mc.execute(() -> {
				if (mc.player != null) {
					mc.player.sendMessage(Text.literal(message), false);
				}
			});
		}
	}
}
