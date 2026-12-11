package org.example.ronin.serverpackcache;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

public final class ServerPackCacheState {
	private static volatile String currentServerKey;

	private ServerPackCacheState() {
	}

	public static String currentServerKey() {
		return currentServerKey;
	}

	private static String keyFor(MinecraftClient client) {
		ServerInfo entry = client.getCurrentServerEntry();

		if (entry != null && entry.address != null && !entry.address.isBlank()) {
			return HashUtil.sha1Hex(entry.address);
		}

		return null;
	}

	public static void init() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> currentServerKey = keyFor(client));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> currentServerKey = null);
	}

	public static void setCurrentServerKey(String key) {
		currentServerKey = key;
	}
}
