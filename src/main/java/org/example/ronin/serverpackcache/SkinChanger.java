package org.example.ronin.serverpackcache;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Local (client-only) skin override keyed by player UUID. The vanilla skin is
 * replaced at the entity level ({@code AbstractClientPlayerEntity.getSkin}),
 * so nothing goes through the resource pack pipeline and other players who own
 * the original skin are not affected. Files live in
 * {@code config/elinotpohue/skins/<uuid>.png} with an optional
 * {@code <uuid>.json} holding the model override ("wide"/"slim").
 */
public final class SkinChanger {
	public record OverrideEntry(Identifier texture, PlayerSkinType model) {
	}

	private static final Map<UUID, OverrideEntry> OVERRIDES = new HashMap<>();

	private SkinChanger() {
	}

	public static Path skinsDir() {
		return FabricLoader.getInstance().getConfigDir().resolve("elinotpohue").resolve("skins");
	}

	public static void loadAll() {
		OVERRIDES.clear();

		Path dir = skinsDir();

		if (!Files.isDirectory(dir)) {
			return;
		}

		try (var files = Files.list(dir)) {
			for (Path file : files.toList()) {
				String name = file.getFileName().toString();

				if (!name.endsWith(".png")) {
					continue;
				}

				try {
					UUID uuid = UUID.fromString(name.substring(0, name.length() - 4));
					registerTexture(uuid, Files.readAllBytes(file), readModel(dir, uuid));
				} catch (Exception e) {
					ElinotpohueLogger.LOGGER.warn("Failed to load local skin {}", file, e);
				}
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to scan local skins dir", e);
		}
	}

	private static PlayerSkinType readModel(Path dir, UUID uuid) {
		Path modelFile = dir.resolve(uuid + ".json");

		if (!Files.isRegularFile(modelFile)) {
			return null;
		}

		try {
			String raw = Files.readString(modelFile).toLowerCase(Locale.ROOT).trim();

			if (raw.contains("slim")) {
				return PlayerSkinType.SLIM;
			}

			if (raw.contains("wide")) {
				return PlayerSkinType.WIDE;
			}
		} catch (Exception ignored) {
		}

		return null;
	}

	/** Applies a PNG (64x64 or 64x32 skin) for the given player UUID. */
	public static void setSkin(UUID uuid, byte[] png, PlayerSkinType model) throws Exception {
		Path dir = skinsDir();
		Files.createDirectories(dir);
		Path file = dir.resolve(uuid + ".png");
		Files.write(file, png);

		if (model != null) {
			try {
				Files.writeString(dir.resolve(uuid + ".json"),
						"{\"model\":\"" + (model == PlayerSkinType.SLIM ? "slim" : "wide") + "\"}");
			} catch (Exception ignored) {
			}
		}

		registerTexture(uuid, png, model);
	}

	public static void clearSkin(UUID uuid) {
		OVERRIDES.remove(uuid);

		try {
			Files.deleteIfExists(skinsDir().resolve(uuid + ".png"));
			Files.deleteIfExists(skinsDir().resolve(uuid + ".json"));
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to remove local skin for {}", uuid, e);
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client != null) {
			client.execute(() -> {
				try {
					client.getTextureManager().destroyTexture(textureId(uuid));
				} catch (Exception ignored) {
				}
			});
		}
	}

	public static boolean has(UUID uuid) {
		return OVERRIDES.containsKey(uuid);
	}

	/** Replaces the body texture of the vanilla skin for this UUID. */
	public static SkinTextures apply(UUID uuid, SkinTextures vanilla) {
		OverrideEntry entry = OVERRIDES.get(uuid);

		if (entry == null || vanilla == null) {
			return vanilla;
		}

		Identifier texture = entry.texture();
		AssetInfo.TextureAsset body = new AssetInfo.TextureAsset() {
			@Override
			public Identifier id() {
				return texture;
			}

			@Override
			public Identifier texturePath() {
				return texture;
			}
		};

		return new SkinTextures(body, vanilla.cape(), vanilla.elytra(),
				entry.model() != null ? entry.model() : vanilla.model(), false);
	}

	private static void registerTexture(UUID uuid, byte[] png, PlayerSkinType model) throws Exception {
		NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
		Identifier id = textureId(uuid);
		MinecraftClient client = MinecraftClient.getInstance();

		Runnable upload = () -> {
			try {
				try {
					client.getTextureManager().destroyTexture(id);
				} catch (Exception ignored) {
				}

				NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "elinotpohue/skinchanger", image);
				texture.upload();
				client.getTextureManager().registerTexture(id, texture);
				OVERRIDES.put(uuid, new OverrideEntry(id, model));
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Failed to register local skin texture for {}", uuid, e);
			}
		};

		if (client != null && client.getTextureManager() != null) {
			if (client.isOnThread()) {
				upload.run();
			} else {
				client.execute(upload);
			}
		}
	}

	private static Identifier textureId(UUID uuid) {
		return Identifier.of("elinotpohue", "skinchanger/" + uuid);
	}
}
