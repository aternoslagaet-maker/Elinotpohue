package org.example.ronin.serverpackcache;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Client-side waypoints ("свои метки"): stored per client, listed in the HUD
 * with live distance, managed in a screen. Nothing is sent to the server.
 */
public final class Markers {
	private Markers() {
	}

	public static List<ModConfig.MarkerEntry> list() {
		return ModConfig.get().markers;
	}

	public static void addHere(MinecraftClient client, String text) {
		if (client.player == null || client.world == null) {
			return;
		}

		ModConfig.MarkerEntry marker = new ModConfig.MarkerEntry();
		marker.text = text == null || text.isBlank() ? "Метка " + (list().size() + 1) : text.trim();
		marker.dimension = client.world.getRegistryKey().getValue().toString();
		marker.x = client.player.getX();
		marker.y = client.player.getY();
		marker.z = client.player.getZ();

		list().add(marker);
		ModConfig.get().save();
		client.player.sendMessage(Text.literal("§aМетка §f" + marker.text + " §aдобавлена."), true);
	}

	public static boolean remove(int index) {
		List<ModConfig.MarkerEntry> markers = list();

		if (index < 0 || index >= markers.size()) {
			return false;
		}

		markers.remove(index);
		ModConfig.get().save();
		return true;
	}

	public static List<String> hudLines() {
		MinecraftClient client = MinecraftClient.getInstance();
		List<String> lines = new ArrayList<>();

		if (client.player == null || client.world == null) {
			return lines;
		}

		String dimension = client.world.getRegistryKey().getValue().toString();
		List<ModConfig.MarkerEntry> markers = list();
		Iterator<ModConfig.MarkerEntry> iterator = markers.iterator();

		while (iterator.hasNext()) {
			ModConfig.MarkerEntry marker = iterator.next();

			if (markers.size() > 64) {
				iterator.remove();
				continue;
			}

			if (!marker.dimension.equals(dimension)) {
				continue;
			}

			double distance = Math.sqrt(client.player.squaredDistanceTo(marker.x, marker.y, marker.z));
			lines.add(String.format("§6◆ §f%s §7— %s (%.0fм)", marker.text,
				BlockPos.ofFloored(marker.x, marker.y, marker.z).toShortString(), distance));
		}

		return lines;
	}

	public static void renderHud(DrawContext context, int screenHeight) {
		List<String> lines = hudLines();

		if (lines.isEmpty()) {
			return;
		}

		var textRenderer = MinecraftClient.getInstance().textRenderer;
		int y = Math.max(30, screenHeight / 2 - lines.size() * 10);

		for (String line : lines) {
			context.drawTextWithShadow(textRenderer, line, 6, y, 0xFFFFFFFF);
			y += 10;
		}
	}
}
