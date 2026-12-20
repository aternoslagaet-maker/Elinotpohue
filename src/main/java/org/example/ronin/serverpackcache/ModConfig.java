package org.example.ronin.serverpackcache;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class ModConfig {
	public static final String CONFIG_DIR_NAME = "elinotpohue";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ModConfig instance;

	public boolean autoAcceptUpdates = false;
	public boolean overlayEnabled = true;
	public boolean showPreviewBeforeApply = false;
	public boolean forceCustomItemParticles = true;
	public boolean blockServerPacks = false;
	public boolean stealthMode = false;
	public boolean particlesOff = false;
	public int particleDensityPercent = 100;
	public int keepVersions = 3;

	public boolean tntTimerEnabled = true;
	public boolean tntPlacementNotify = true;
	public java.util.List<String> notifyBlocks = new java.util.ArrayList<>();
	public float tntAlertVolume = 100.0F;
	public int tntAlertSound = 1;
	public int enemyGlowMode = 0;
	public int enemyGlowColor = 0xFFFF5555;
	public int enemyGlowDistance = 48;
	public boolean droppedGlowEnabled = true;
	public int droppedGlowColor = 0xFF55FFFF;
	public int droppedGlowDistance = 32;
	public boolean droppedGlowAll = false;
	public java.util.List<String> droppedGlowSignatures = new java.util.ArrayList<>();

	public boolean relayShareInventory = true;
	public boolean relayShareEnderChest = false;
	public int relayPort = 25900;
	public boolean relayAutoHost = false;
	public String relayAutoConnect = "";
	public String relayLastAddress = "";

	public java.util.List<String> friends = new java.util.ArrayList<>();
	public boolean armorPreviewEnabled = true;
	public java.util.List<MarkerEntry> markers = new java.util.ArrayList<>();
	public java.util.Map<String, String> keyBinds = new java.util.LinkedHashMap<>();

	public static final class MarkerEntry {
		public String text = "Метка";
		public String dimension = "";
		public double x;
		public double y;
		public double z;
	}
	public int trajectoryMode = 0;

	public boolean serverPackBottom = true;
	public double heldScaleItems = 1.0;
	public double heldScaleWeapons = 1.0;
	public double heldScaleBlocks = 1.0;
	public double heldThirdPersonScale = 1.0;
	public double heldOtherScale = 1.0;
	public double droppedScaleBlocks = 1.0;
	public double droppedScaleWeapons = 1.0;
	public double droppedScaleItems = 1.0;
	public Map<String, Double> heldItemScales = new LinkedHashMap<>();
	public Map<String, Double> droppedItemScales = new LinkedHashMap<>();
	public Map<String, java.util.List<Double>> heldItemOffsets = new LinkedHashMap<>();

	public String[] commandBinds = new String[6];
	public String[] markerBinds = new String[4];
	public java.util.List<String> pinnedLegs = new java.util.ArrayList<>();
	public String pvpStartPattern = "";

	public boolean autoFishing = false;
	public boolean hideFishingBobber = false;
	public int hubX = 4;
	public int hubY = 70;
	public double hubScale = 1.0;
	public double hubBgAlpha = 0.55;
	public double hubCellAlpha = 0.55;

	public boolean friendsInvHub = true;
	public double friendsInvOpacity = 0.6;
	public double friendsInvScale = 1.0;
	public boolean friendsInvStats = false;
	public int friendsInvX = -1;
	public int friendsInvY = -1;

	public boolean itemSpoof = false;
	public String spoofSampleSnbt = "";
	public java.util.List<String> spoofTargetSnbt = new java.util.ArrayList<>();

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
