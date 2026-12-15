package org.example.ronin.serverpackcache;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hand-written craft compositions for legs, shown in the HUD next to the
 * pinned leg name. The client no longer receives full recipes from the server
 * in 1.21.11, so the data lives in config/elinotpohue/leg_crafts.json.
 */
public final class LegsCrafts {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<String, String> crafts = new LinkedHashMap<>();

	private LegsCrafts() {
	}

	public static void init() {
		load();
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir()
			.resolve(ModConfig.CONFIG_DIR_NAME)
			.resolve("leg_crafts.json");
	}

	public static synchronized void load() {
		crafts.clear();

		try {
			Path file = path();

			if (Files.exists(file)) {
				try (Reader reader = Files.newBufferedReader(file)) {
					Map<String, String> parsed = GSON.fromJson(reader, new TypeToken<LinkedHashMap<String, String>>() {
					}.getType());

					if (parsed != null) {
						crafts.putAll(parsed);
					}
				}
			} else {
				save();
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read leg_crafts.json", e);
		}
	}

	public static synchronized void save() {
		try {
			Path file = path();
			Files.createDirectories(file.getParent());

			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(crafts, writer);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to write leg_crafts.json", e);
		}
	}

	public static synchronized String craftFor(String legName) {
		String craft = crafts.get(legName);
		return craft == null ? "" : craft;
	}
}
