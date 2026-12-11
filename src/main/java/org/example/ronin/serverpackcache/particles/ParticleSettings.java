package org.example.ronin.serverpackcache.particles;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import org.example.ronin.serverpackcache.ElinotpohueLogger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class ParticleSettings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private boolean filterEnabled = false;
	private final Map<String, ItemEntry> items = new LinkedHashMap<>();

	public static class ItemEntry {
		public String displayName;
		public boolean disabled = false;
	}

	public static ParticleSettings load(String serverKey) {
		ParticleSettings settings = new ParticleSettings();
		Path path = file(serverKey);

		if (!Files.isRegularFile(path)) {
			return settings;
		}

		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			JsonObject json = GSON.fromJson(reader, JsonObject.class);

			if (json != null) {
				settings.filterEnabled = json.has("filterEnabled") && json.get("filterEnabled").getAsBoolean();

				if (json.has("items") && json.get("items").isJsonObject()) {
					for (var element : json.getAsJsonObject("items").entrySet()) {
						JsonObject entry = element.getValue().getAsJsonObject();
						ItemEntry item = new ItemEntry();
						item.displayName = entry.has("displayName") ? entry.get("displayName").getAsString() : element.getKey();
						item.disabled = entry.has("disabled") && entry.get("disabled").getAsBoolean();
						settings.items.put(element.getKey(), item);
					}
				}
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read particle settings for {}", serverKey, e);
		}

		return settings;
	}

	public void save(String serverKey) {
		Path path = file(serverKey);

		try {
			Files.createDirectories(path.getParent());
			JsonObject json = new JsonObject();
			json.addProperty("filterEnabled", filterEnabled);
			JsonObject itemsJson = new JsonObject();

			for (Map.Entry<String, ItemEntry> entry : items.entrySet()) {
				JsonObject item = new JsonObject();
				item.addProperty("displayName", entry.getValue().displayName);
				item.addProperty("disabled", entry.getValue().disabled);
				itemsJson.add(entry.getKey(), item);
			}

			json.add("items", itemsJson);

			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(json, writer);
			}
		} catch (IOException e) {
			ElinotpohueLogger.LOGGER.warn("Failed to save particle settings for {}", serverKey, e);
		}
	}

	private static Path file(String serverKey) {
		return FabricLoader.getInstance().getConfigDir()
			.resolve("elinotpohue")
			.resolve("particles")
			.resolve(serverKey + ".json");
	}

	public boolean isFilterEnabled() {
		return filterEnabled;
	}

	public void setFilterEnabled(boolean value) {
		filterEnabled = value;
	}

	public Map<String, ItemEntry> getItems() {
		return items;
	}

	public boolean isDisabled(String itemKey) {
		ItemEntry entry = items.get(itemKey);
		return entry != null && entry.disabled;
	}

	public ItemEntry observe(String itemKey, String displayName) {
		ItemEntry entry = items.get(itemKey);

		if (entry == null) {
			entry = new ItemEntry();
			entry.displayName = displayName;
			items.put(itemKey, entry);
		} else if (displayName != null && !displayName.isBlank()) {
			entry.displayName = displayName;
		}

		return entry;
	}

	public void clearItems() {
		items.clear();
	}
}
