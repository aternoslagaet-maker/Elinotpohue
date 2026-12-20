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

	/**
	 * Built-in recipes from the astrummc.net crafting tables (rows top/middle/
	 * bottom, cells left to right; "—" means an empty middle slot). The user can
	 * override any of them in config/elinotpohue/leg_crafts.json.
	 */
	private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();

	static {
		DEFAULTS.put("Чакрам",
			"жел. слиток · медный блок · жел. слиток / изумр. блок · чакрам · изумр. блок / перо · медный блок · перо");
		DEFAULTS.put("Зеркало иллюзора",
			"алмаз · угольный блок · алмаз / лазурит. блок · — · лазурит. блок / алмаз · зол. слиток · алмаз");
		DEFAULTS.put("Книга заклинателя",
			"аметист · книга · аметист / жел. меч · тотем · жел. меч / тёмный предмет · изумр. блок · тёмный предмет");
		DEFAULTS.put("Посох стража",
			"алмаз · картофель · алмаз / стручки · стрела · стручки / алмаз · кварц · алмаз");
		DEFAULTS.put("Копьё наутилуса",
			"треска · снежки · око Эндера / алмаз · незер. копьё · снежки / кость · алмаз · треска");
		DEFAULTS.put("Эскалибур",
			"огн. порошок · зол. яблоко · огн. порошок / жел. блок · алмаз. меч · жел. блок / огн. порошок · зол. слиток · огн. порошок");
		DEFAULTS.put("Мьёлнир",
			"алмаз · резной кам. кирпич · алмаз / жел. блок · жел. кирка · жел. блок / алмаз · яблоко · алмаз");
		DEFAULTS.put("Клинок бури",
			"жел. слиток · палка · жел. слиток / алмаз · алмаз. меч · алмаз / жел. слиток · зол. блок · жел. слиток");
	}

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
		boolean seeded = false;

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
				seeded = true;
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read leg_crafts.json", e);
		}

		for (Map.Entry<String, String> entry : DEFAULTS.entrySet()) {
			if (!crafts.containsKey(entry.getKey())) {
				crafts.put(entry.getKey(), entry.getValue());
				seeded = true;
			}
		}

		if (seeded) {
			save();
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
