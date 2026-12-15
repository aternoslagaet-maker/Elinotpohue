package org.example.ronin.serverpackcache.relay;

import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared state of every player currently reachable through the relay:
 * status (dimension, position, health) plus inventory and ender chest
 * snapshots. Filled by RelayManager from incoming frames, read by the GUI.
 */
public final class RelayState {
	private static final Map<String, PlayerInfo> PLAYERS = new ConcurrentHashMap<>();
	private static final long STALE_MS = 15000;

	public static final class PlayerInfo {
		public String name = "?";
		public String uuid = "";
		public String dimension = "";
		public double x;
		public double y;
		public double z;
		public float health = 20.0F;
		public int food = 20;
		public int xpLevel;
		public String gamemode = "?";
		public ItemStack[] inv = new ItemStack[41];
		public ItemStack[] echest = new ItemStack[27];
		public boolean echestShared;
		public volatile long lastSeen;
	}

	private RelayState() {
	}

	public static Map<String, PlayerInfo> players() {
		return PLAYERS;
	}

	public static List<PlayerInfo> sorted() {
		List<PlayerInfo> list = new ArrayList<>(PLAYERS.values());
		list.sort(Comparator.comparing(p -> p.name.toLowerCase()));
		return list;
	}

	public static PlayerInfo get(String uuid) {
		return PLAYERS.get(uuid);
	}

	public static void apply(PlayerInfo info) {
		info.lastSeen = System.currentTimeMillis();
		PLAYERS.put(info.uuid == null || info.uuid.isEmpty() ? info.name : info.uuid, info);
	}

	public static void prune() {
		long now = System.currentTimeMillis();
		PLAYERS.values().removeIf(p -> now - p.lastSeen > STALE_MS);
	}

	public static void clear() {
		PLAYERS.clear();
	}

	public static String coordinates(PlayerInfo info) {
		return String.format("%.0f / %.0f / %.0f", info.x, info.y, info.z);
	}
}
