package org.example.ronin.serverpackcache;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import org.example.ronin.mixin.ClientCommonNetworkHandlerAccessor;

public final class ServerPackCacheState {
	private static volatile String currentServerKey;

	private ServerPackCacheState() {
	}

	public static String currentServerKey() {
		return currentServerKey;
	}

	public static String keyFor(ServerInfo entry) {
		if (entry != null && entry.address != null && !entry.address.isBlank()) {
			return HashUtil.sha1Hex(entry.address);
		}

		return null;
	}

	private static String keyFor(MinecraftClient client) {
		return keyFor(client.getCurrentServerEntry());
	}

	public static void init() {
		ClientConfigurationConnectionEvents.INIT.register((handler, client) -> {
			ServerInfo info = ((ClientCommonNetworkHandlerAccessor) (Object) handler).elinotpohue$getServerInfo();
			currentServerKey = keyFor(info);
			ElinotpohueLogger.LOGGER.info("Configuration phase started, server key = {}", currentServerKey);
		});
		ClientConfigurationConnectionEvents.READY.register((handler, client) -> {
			ServerResourcePackManager manager = CachedPackManager.currentManager();

			if (manager != null) {
				CachedPackManager.configurationFinished(manager);
			}
		});
		ClientConfigurationConnectionEvents.DISCONNECT.register((handler, client) -> {
			CachedPackManager.resetSession();
			currentServerKey = null;
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> currentServerKey = keyFor(client));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			CachedPackManager.resetSession();
			currentServerKey = null;
		});
	}

	public static void setCurrentServerKey(String key) {
		currentServerKey = key;
	}
}
