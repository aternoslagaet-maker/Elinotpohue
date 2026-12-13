package org.example.ronin.serverpackcache;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public class ModConfig {
	public static final String CONFIG_DIR_NAME = "elinotpohue";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ModConfig instance;

	public boolean autoAcceptUpdates = false;
	public boolean overlayEnabled = true;
	public boolean showPreviewBeforeApply = false;
	public boolean forceCustomItemParticles = true;
	public boolean blockServerPacks = false;
	public boolean particlesOff = false;
	public int particleDensityPercent = 100;
	public int keepVersions = 3;

	public static ModConfig get() {
		if (instance == null) {
			instance = load();
		}

		return instance;
	}

	public static ModConfig load() {
		Path path = configPath();

		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					ModConfig config = GSON.fromJson(reader, ModConfig.class);
					return config != null ? config : new ModConfig();
				}
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read config, using defaults", e);
		}

		return new ModConfig();
	}

	public void save() {
		Path path = configPath();

		try {
			Files.createDirectories(path.getParent());

			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to save config", e);
		}
	}

	private static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve(CONFIG_DIR_NAME + ".json");
	}
}
