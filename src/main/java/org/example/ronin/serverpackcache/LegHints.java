package org.example.ronin.serverpackcache;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class LegHints {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final List<Entry> entries = new ArrayList<>();

	public static class Entry {
		public String itemId = "";
		public String itemName = "";
		public String leg = "";
		public String chatPattern = "";
		public boolean active = true;
	}

	private LegHints() {
	}

	public static void init() {
		load();
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> onChat(message));
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> onCraftChat(message));
	}

	/**
	 * astrummc announces crafted legs in chat ("Игрок [5] Ник скрафтил Фатаки").
	 * When the local player crafts a leg that is pinned in the HUD, unpin it.
	 */
	private static void onCraftChat(Text message) {
		String plain = message.getString();
		int marker = plain.indexOf("скрафтил");

		if (marker < 0) {
			return;
		}

		String legName = plain.substring(marker + "скрафтил".length()).trim();

		if (legName.isEmpty()) {
			return;
		}

		String crafter = plain.substring(0, marker).trim();
		int lastSpace = crafter.lastIndexOf(' ');

		if (lastSpace >= 0) {
			crafter = crafter.substring(lastSpace + 1).trim();
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client == null || client.player == null) {
			return;
		}

		String self = client.player.getName().getString();

		if (crafter.isEmpty() || !crafter.equalsIgnoreCase(self)) {
			return;
		}

		List<String> pinned = ModConfig.get().pinnedLegs;

		if (pinned == null || pinned.isEmpty()) {
			return;
		}

		String crafted = normalize(legName);
		String toRemove = null;

		for (String name : pinned) {
			if (normalize(name).equals(crafted)) {
				toRemove = name;
				break;
			}
		}

		if (toRemove != null) {
			pinned.remove(toRemove);
			ModConfig.get().save();
			client.player.sendMessage(Text.literal("§7Лега §f" + toRemove + "§7 скрафчлена — убрана из HUD."), false);
		}
	}

	private static String normalize(String name) {
		return name.toLowerCase(java.util.Locale.ROOT).replace('ё', 'е').replaceAll("\\s+", " ").trim();
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir()
			.resolve(ModConfig.CONFIG_DIR_NAME)
			.resolve("leg_hints.json");
	}

	public static synchronized void load() {
		entries.clear();

		try {
			Path file = path();

			if (Files.exists(file)) {
				try (Reader reader = Files.newBufferedReader(file)) {
					Entries parsed = GSON.fromJson(reader, Entries.class);

					if (parsed != null && parsed.entries != null) {
						entries.addAll(parsed.entries);
					}

					return;
				}
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to read leg_hints.json", e);
		}

		save();
	}

	public static synchronized void save() {
		try {
			Path file = path();
			Files.createDirectories(file.getParent());

			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(new Entries(), writer);
			}
		} catch (Exception e) {
			ElinotpohueLogger.LOGGER.warn("Failed to write leg_hints.json", e);
		}
	}

	private static class Entries {
		public List<Entry> entries = new ArrayList<>();
	}

	public static synchronized void appendTooltip(ItemStack stack, List<Text> tooltip) {
		if (entries.isEmpty()) {
			return;
		}

		String id = Registries.ITEM.getId(stack.getItem()).toString();
		String name = stack.getName().getString().toLowerCase(java.util.Locale.ROOT);

		for (Entry entry : entries) {
			if (!entry.active || entry.leg == null || entry.leg.isBlank()) {
				continue;
			}

			boolean matches = (entry.itemId != null && !entry.itemId.isBlank() && id.equals(entry.itemId))
				|| (entry.itemName != null && !entry.itemName.isBlank() && name.contains(entry.itemName.toLowerCase(java.util.Locale.ROOT)));

			if (matches) {
				tooltip.add(Text.literal("§eИспользуется в крафте леги: §f" + entry.leg));
			}
		}
	}

	private static synchronized void onChat(Text message) {
		if (entries.isEmpty()) {
			return;
		}

		String plain = message.getString();

		for (Entry entry : entries) {
			if (!entry.active || entry.chatPattern == null || entry.chatPattern.isBlank()) {
				continue;
			}

			try {
				if (Pattern.compile(entry.chatPattern, Pattern.CASE_INSENSITIVE).matcher(plain).find()) {
					entry.active = false;
					save();

					MinecraftClient client = MinecraftClient.getInstance();

					if (client.player != null) {
						client.player.sendMessage(Text.literal("§7Лега §f" + entry.leg + "§7 уже сделана — подсказка убрана."), false);
					}
				}
			} catch (Exception e) {
				ElinotpohueLogger.LOGGER.warn("Bad chatPattern for leg hint {}", entry.leg, e);
			}
		}
	}

	public static synchronized void resetAll() {
		for (Entry entry : entries) {
			entry.active = true;
		}

		save();
	}
}
