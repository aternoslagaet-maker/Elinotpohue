package org.example.ronin.serverpackcache;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public record DiffManifest(String baseSha1, String latestSha1, List<ServerPackCache.DiffEntry> entries) {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public JsonObject toJson() {
		JsonObject json = new JsonObject();
		json.addProperty("baseSha1", baseSha1);
		json.addProperty("latestSha1", latestSha1);
		JsonArray array = new JsonArray();

		for (ServerPackCache.DiffEntry entry : entries) {
			JsonObject element = new JsonObject();
			element.addProperty("path", entry.path());
			element.addProperty("status", entry.status());
			array.add(element);
		}

		json.add("entries", array);
		return json;
	}

	public static DiffManifest fromJson(JsonObject json) {
		if (json == null) {
			return null;
		}

		List<ServerPackCache.DiffEntry> entries = new ArrayList<>();

		if (json.has("entries")) {
			for (var element : json.getAsJsonArray("entries")) {
				JsonObject entry = element.getAsJsonObject();
				entries.add(new ServerPackCache.DiffEntry(
					entry.has("path") ? entry.get("path").getAsString() : "",
					entry.has("status") ? entry.get("status").getAsString() : "changed"
				));
			}
		}

		String baseSha1 = json.has("baseSha1") && !json.get("baseSha1").isJsonNull() ? json.get("baseSha1").getAsString() : null;
		String latestSha1 = json.has("latestSha1") && !json.get("latestSha1").isJsonNull() ? json.get("latestSha1").getAsString() : null;
		return new DiffManifest(baseSha1, latestSha1, entries);
	}

	public void save(Path file) throws IOException {
		Files.createDirectories(file.getParent());

		try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			GSON.toJson(toJson(), writer);
		}
	}

	public static DiffManifest load(Path file) {
		if (!Files.isRegularFile(file)) {
			return null;
		}

		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return fromJson(GSON.fromJson(reader, JsonObject.class));
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read diff manifest {}", file, e);
			return null;
		}
	}
}
