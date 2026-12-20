package org.example.ronin.serverpackcache;

import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Client-side friends list: friends are never enemy-glowed, their arrows are
 * drawn in a friendly color, and they are marked in the relay list.
 */
public final class Friends {
	private Friends() {
	}

	public static boolean isFriend(String name) {
		if (name == null || name.isEmpty()) {
			return false;
		}

		String lower = name.toLowerCase(Locale.ROOT);
		return ModConfig.get().friends.stream().anyMatch(f -> f.toLowerCase(Locale.ROOT).equals(lower));
	}

	public static boolean isFriend(PlayerEntity player) {
		return player != null && isFriend(player.getName().getString());
	}

	public static boolean add(String name) {
		String trimmed = name.trim();

		if (trimmed.isEmpty() || isFriend(trimmed)) {
			return false;
		}

		ModConfig.get().friends.add(trimmed);
		ModConfig.get().save();
		return true;
	}

	public static boolean remove(String name) {
		String lower = name.trim().toLowerCase(Locale.ROOT);
		boolean removed = ModConfig.get().friends.removeIf(f -> f.toLowerCase(Locale.ROOT).equals(lower));

		if (removed) {
			ModConfig.get().save();
		}

		return removed;
	}

	public static List<String> list() {
		return new ArrayList<>(ModConfig.get().friends);
	}
}
