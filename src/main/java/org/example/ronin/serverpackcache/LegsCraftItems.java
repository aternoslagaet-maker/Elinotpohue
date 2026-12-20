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
 * Per-leg craft recipes as 3x3 item-id grids, rendered as icons in the legs
 * hub (like the crafting table screenshot). Vanilla item ids only — custom
 * server items are approximated with the closest vanilla item. The user can
 * fix any cell in config/elinotpohue/leg_items.json (empty string = empty
 * slot).
 */
public final class LegsCraftItems {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<String, String[]> recipes = new LinkedHashMap<>();

	private static final Map<String, String[]> DEFAULTS = new LinkedHashMap<>();

	static {
		DEFAULTS.put("Чакрам", new String[]{
			"iron_ingot", "copper_block", "iron_ingot",
			"emerald_block", "diamond", "emerald_block",
			"feather", "copper_block", "feather"
		});
		DEFAULTS.put("Зеркало иллюзора", new String[]{
			"diamond", "coal_block", "diamond",
			"lapis_block", "", "lapis_block",
			"diamond", "gold_ingot", "diamond"
		});
		DEFAULTS.put("Книга заклинателя", new String[]{
			"amethyst_shard", "book", "amethyst_shard",
			"iron_sword", "totem_of_undying", "iron_sword",
			"rotten_flesh", "emerald_block", "rotten_flesh"
		});
		DEFAULTS.put("Посох стража", new String[]{
			"diamond", "baked_potato", "diamond",
			"bamboo", "arrow", "bamboo",
			"diamond", "quartz", "diamond"
		});
		DEFAULTS.put("Копьё наутилуса", new String[]{
			"cod", "snowball", "ender_eye",
			"diamond", "blaze_rod", "snowball",
			"bone", "diamond", "cod"
		});
		DEFAULTS.put("Эскалибур", new String[]{
			"blaze_powder", "golden_apple", "blaze_powder",
			"iron_block", "diamond_sword", "iron_block",
			"blaze_powder", "gold_ingot", "blaze_powder"
		});
		DEFAULTS.put("Мьёлнир", new String[]{
			"diamond", "chiseled_stone_bricks", "diamond",
			"iron_block", "iron_pickaxe", "iron_block",
			"diamond", "apple", "diamond"
		});
		DEFAULTS.put("Клинок бури", new String[]{
			"iron_ingot", "stick", "iron_ingot",
			"diamond", "diamond_sword", "diamond",
			"iron_ingot", "gold_block", "iron_ingot"
		});
	}

	private LegsCraftItems() {
	}

	public static void init() {
		load();
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir()
			.resolve(ModConfig.CONFIG_DIR_NAME)
			.resolve("leg_items.json");
	}

	public static synchronized void load() {
		recipes.clear();
		boolean seeded = false;

		try {
			Path file = path();

			if (Files.exists(file)) {
				try (Reader reader = Files.newBufferedReader(file)) {
					Map<String, String[]> parsed = GSON.fromJson(reader,
						new TypeToken<LinkedHashMap<String, String[]>>() {
						}.getType());

					if (parsed != null) {
						recipes.putAll(parsed);
					}
				}
			} else {
				seeded = true;
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read leg_items.json", e);
		}

		for (Map.Entry<String, String[]> entry : DEFAULTS.entrySet()) {
			if (!recipes.containsKey(entry.getKey())) {
				recipes.put(entry.getKey(), entry.getValue());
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
				GSON.toJson(recipes, writer);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to write leg_items.json", e);
		}
	}

	public static synchronized String[] cellsFor(String legName) {
		String[] cells = recipes.get(legName);
		return cells != null && cells.length == 9 ? cells : null;
	}
}
